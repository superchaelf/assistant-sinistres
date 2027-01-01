import asyncio
import json
import threading
from http.server import BaseHTTPRequestHandler
from socketserver import TCPServer
from types import SimpleNamespace

import httpx
import pytest
from fastapi.testclient import TestClient
from langchain.agents.middleware.model_call_limit import ModelCallLimitExceededError
from langchain_anthropic import ChatAnthropic
from langchain_core.messages import AIMessage
from langchain_core.tools import tool

from agent import api, outils
from agent.analyse import MAX_APPELS_MODELE, analyser
from agent.modele import ModeleDemo

DOSSIER = {
    "numero": "SIN-2001",
    "assure": "Camille Martin",
    "nature": "Dégât des eaux",
    "montantEstime": 2400.0,
    "statut": "EN_ATTENTE_PIECES",
    "description": "Factures non reçues.",
}


@tool
def consulterSinistre(numero: str) -> str:
    """Donne le détail d'un sinistre."""
    return json.dumps(DOSSIER)


class BackendSimule:
    def __init__(self, existantes=()):
        self.propositions = [
            {"numeroSinistre": n, "titre": t, "statut": "EN_ATTENTE"} for n, t in existantes
        ]
        self.recues = []
        self.http = httpx.AsyncClient(base_url="http://backend", transport=httpx.MockTransport(self.repondre))

    def repondre(self, requete: httpx.Request) -> httpx.Response:
        if requete.url.path == "/api/recherche":
            return httpx.Response(200, json=[{"titre": "Contrat Habitation", "section": "Franchise", "extrait": "150 €"}])
        if requete.method == "GET":
            return httpx.Response(200, json=self.propositions)
        assert requete.url.path == "/api/propositions"  # jamais /approuver
        self.recues.append(json.loads(requete.content))
        return httpx.Response(201, json={})

    def outils(self, numero="SIN-2001"):
        return [consulterSinistre, *outils.outils_backend(self.http, numero)]


def executer(modele, liste, numero="SIN-2001", en_attente=()):
    async def lire():
        return [e async for e in analyser(modele, liste, numero, list(en_attente))]

    return asyncio.run(lire())


def test_l_agent_lit_cherche_propose_puis_redige():
    backend = BackendSimule()
    evenements = executer(ModeleDemo(), backend.outils())

    assert [type_ for type_, _ in evenements] == ["etape", "etape", "etape", "texte"]
    assert "150 €" in evenements[-1][1]
    assert [r["numeroSinistre"] for r in backend.recues] == ["SIN-2001"]


def test_ne_propose_pas_deux_fois_la_meme_tache():
    backend = BackendSimule([("SIN-2001", ModeleDemo().TACHES["EN_ATTENTE_PIECES"])])

    assert "déjà proposée" in executer(ModeleDemo(), backend.outils())[-1][1]
    assert backend.recues == []


def test_l_outil_mcp_qui_ecrit_est_ecarte(monkeypatch):
    class ClientSimule:
        def __init__(self, connexions):
            pass

        async def get_tools(self):
            return [SimpleNamespace(name=n) for n in ("consulterSinistre", "creerTache", "nouvelOutil")]

    monkeypatch.setattr(outils, "MultiServerMCPClient", ClientSimule)
    assert [o.name for o in asyncio.run(outils.outils_mcp())] == ["consulterSinistre"]


def test_le_modele_ne_peut_pas_choisir_un_autre_dossier():
    proposer = BackendSimule().outils()[-1]
    assert set(proposer.args) == {"titre", "echeance", "motif"}


def test_un_agent_qui_tourne_en_rond_est_arrete():
    class ModeleEnBoucle(ModeleDemo):
        appels: int = 0

        def _repondre(self, messages):
            self.appels += 1
            return AIMessage("", tool_calls=[{"name": "consulterSinistre", "args": {"numero": "x"}, "id": str(self.appels)}])

    modele = ModeleEnBoucle()
    with pytest.raises(ModelCallLimitExceededError):
        executer(modele, BackendSimule().outils())
    assert modele.appels == MAX_APPELS_MODELE


def test_dialogue_avec_l_api_claude():
    """Vrai client Anthropic, faux serveur : vérifie ce qui est envoyé à Claude."""
    requetes = []
    reflexion = {"type": "thinking", "thinking": "", "signature": "signature-test"}
    appel = {
        "type": "tool_use",
        "id": "toolu_1",
        "name": "proposer_tache",
        "input": {"titre": "Relancer", "echeance": "2099-01-15", "motif": "Pièces"},
    }

    class Serveur(BaseHTTPRequestHandler):
        def do_POST(self):
            requetes.append(json.loads(self.rfile.read(int(self.headers["Content-Length"]))))
            premier = len(requetes) == 1
            corps = json.dumps({
                "id": "msg", "type": "message", "role": "assistant", "model": "claude-opus-5-6",
                "content": [reflexion, appel] if premier else [{"type": "text", "text": "Analyse prête."}],
                "stop_reason": "tool_use" if premier else "end_turn", "stop_sequence": None,
                "usage": {"input_tokens": 1, "output_tokens": 1},
            }).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(corps)))
            self.end_headers()
            self.wfile.write(corps)

        def log_message(self, *args):
            pass

    # TCPServer et non HTTPServer, qui fait une recherche DNS très lente sur certains Mac.
    serveur = TCPServer(("127.0.0.1", 0), Serveur)
    threading.Thread(target=serveur.serve_forever, daemon=True).start()
    try:
        backend = BackendSimule()
        modele = ChatAnthropic(
            model="claude-opus-5-6", max_tokens=16000, api_key="cle-de-test",
            base_url=f"http://127.0.0.1:{serveur.server_address[1]}",
        )
        evenements = executer(modele, backend.outils(), en_attente=["Appeler l'expert"])
    finally:
        serveur.shutdown()

    assert evenements == [("etape", "Proposition d'une tâche"), ("texte", "Analyse prête.")]
    assert backend.recues[0]["echeance"] == "2099-01-15"
    assert {t["name"] for t in requetes[0]["tools"]} == {"consulterSinistre", "chercher_regles", "proposer_tache"}
    assert "Appeler l'expert" in json.dumps(requetes[0]["messages"], ensure_ascii=False)
    # Paramètres que ce modèle refuse.
    assert not {"temperature", "top_p", "top_k", "tool_choice"} & requetes[0].keys()
    # Le bloc de réflexion est renvoyé tel quel, avec le résultat de l'outil.
    suite = json.dumps(requetes[1]["messages"], ensure_ascii=False)
    assert "signature-test" in suite and "en attente d'approbation" in suite


def test_l_api_masque_le_detail_des_erreurs(monkeypatch):
    async def panne(*_):
        raise RuntimeError("mot de passe secret")

    monkeypatch.setattr(outils, "taches_en_attente", panne)
    reponse = TestClient(api.app).post("/agent/analyses/SIN-2001")

    assert "event:erreur" in reponse.text and "secret" not in reponse.text


def test_l_api_refuse_un_numero_invalide():
    assert TestClient(api.app).post("/agent/analyses/bonjour").status_code == 422
