"""Les outils donnés à l'agent. Aucun ne modifie les données de gestion."""

import os
from datetime import date

import httpx
from langchain_core.tools import BaseTool, tool
from langchain_mcp_adapters.client import MultiServerMCPClient

MCP_URL = os.getenv("MCP_URL", "http://127.0.0.1:8090") + "/mcp"
BACKEND_URL = os.getenv("BACKEND_URL", "http://127.0.0.1:8080")

# Liste blanche : creerTache est annoncé par le serveur MCP, mais l'agent ne le reçoit jamais.
OUTILS_MCP_AUTORISES = {"rechercherContrat", "consulterSinistre"}


async def outils_mcp() -> list[BaseTool]:
    """Découvre les outils du serveur Java et garde seulement ceux qui lisent des données."""
    client = MultiServerMCPClient({"gestion": {"transport": "streamable_http", "url": MCP_URL}})
    return [outil for outil in await client.get_tools() if outil.name in OUTILS_MCP_AUTORISES]


async def taches_en_attente(http: httpx.AsyncClient, numero: str) -> list[str]:
    reponse = await http.get("/api/propositions")
    reponse.raise_for_status()
    return [
        p["titre"]
        for p in reponse.json()
        if p["numeroSinistre"] == numero and p["statut"] in ("EN_ATTENTE", "EN_COURS")
    ]


def outils_backend(http: httpx.AsyncClient, numero: str) -> list[BaseTool]:
    """Le numéro est fixé ici, pas choisi par le modèle : il ne peut agir que sur ce dossier."""

    @tool
    async def chercher_regles(question: str) -> str:
        """Cherche dans les contrats et procédures : garanties, exclusions, franchises, délais,
        pièces à demander. Poser une question précise, par exemple « franchise dégât des eaux »."""
        reponse = await http.post("/api/recherche", json={"texte": question[:1000]})
        reponse.raise_for_status()
        passages = [f"[{s['titre']}, {s['section']}]\n{s['extrait']}" for s in reponse.json()]
        return "\n\n".join(passages) or "Aucun document ne répond à cette question."

    @tool
    async def proposer_tache(titre: str, echeance: date, motif: str) -> str:
        """Propose une tâche sur le sinistre analysé. Elle n'est PAS créée : un gestionnaire doit
        l'approuver. titre : action à faire, 120 caractères au maximum. echeance : date limite.
        motif : pourquoi cette tâche est utile, en une phrase."""
        if titre in await taches_en_attente(http, numero):
            return "Cette tâche est déjà proposée et attend une décision."
        reponse = await http.post(
            "/api/propositions",
            json={
                "numeroSinistre": numero,
                "titre": titre,
                "echeance": echeance.isoformat(),
                "motif": motif,
                "question": f"Analyse du dossier {numero} par l'agent",
            },
        )
        if reponse.is_client_error:  # le modèle peut corriger sa demande
            return f"Proposition refusée : {reponse.json().get('detail', 'données invalides')}"
        reponse.raise_for_status()
        return "Proposition enregistrée, en attente d'approbation. La tâche n'est pas encore créée."

    return [chercher_regles, proposer_tache]
