"""Le modèle : Claude si une clé API est définie, sinon un scénario fixe et gratuit."""

import json
import os
from datetime import date, timedelta
from typing import Any

from langchain_anthropic import ChatAnthropic
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import AIMessage, BaseMessage, ToolMessage
from langchain_core.outputs import ChatGeneration, ChatResult


def choisir_modele() -> BaseChatModel:
    if os.getenv("ANTHROPIC_API_KEY"):
        return ChatAnthropic(model=os.getenv("CLAUDE_MODEL", "claude-opus-5-6"), max_tokens=16000)
    return ModeleDemo()


class ModeleDemo(BaseChatModel):
    """Joue le rôle du modèle sans IA. La boucle, les outils et les données restent réels."""

    TACHES: dict[str, str] = {
        "EN_ATTENTE_PIECES": "Relancer l'assuré pour les pièces manquantes",
        "EXPERTISE": "Missionner un expert",
        "EN_COURS": "Vérifier les conditions de garantie",
    }

    @property
    def _llm_type(self) -> str:
        return "demo"

    def bind_tools(self, tools: Any, **kwargs: Any) -> "ModeleDemo":
        return self

    def _generate(self, messages: list[BaseMessage], *args: Any, **kwargs: Any) -> ChatResult:
        return ChatResult(generations=[ChatGeneration(message=self._repondre(messages))])

    def _repondre(self, messages: list[BaseMessage]) -> AIMessage:
        resultats = [m for m in messages if isinstance(m, ToolMessage)]
        if not resultats:
            numero = messages[-1].text.split("<sinistre>")[1].split("</sinistre>")[0]
            return _appel("consulterSinistre", {"numero": numero})
        if resultats[0].status == "error":
            return AIMessage("Je n'ai pas trouvé ce sinistre.")

        dossier = json.loads(resultats[0].text)
        tache = self.TACHES.get(dossier["statut"], "Faire le point sur le dossier")
        if len(resultats) == 1:
            return _appel("chercher_regles", {"question": f"{dossier['nature']} : {dossier['description']}"})
        if len(resultats) == 2:
            return _appel(
                "proposer_tache",
                {
                    "titre": tache,
                    "echeance": (date.today() + timedelta(days=7)).isoformat(),
                    "motif": dossier["description"],
                },
            )
        return AIMessage(
            "Mode démo (sans IA générative).\n\n"
            f"Situation : {dossier['nature']} de {dossier['assure']}, estimé à "
            f"{dossier['montantEstime']:.0f} €. {dossier['description']}\n\n"
            f"Règle la plus proche :\n{resultats[1].text.split(chr(10) * 2)[0]}\n\n"
            f"Tâche suggérée : {tache}. {resultats[2].text}"
        )


def _appel(outil: str, arguments: dict[str, Any]) -> AIMessage:
    return AIMessage("", tool_calls=[{"name": outil, "args": arguments, "id": f"appel_{outil}"}])
