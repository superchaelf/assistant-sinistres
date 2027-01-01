"""API HTTP de l'agent. Même format d'événements (SSE) que le backend Java."""

import json
import logging
from collections.abc import AsyncIterator
from typing import Annotated

import httpx
from fastapi import FastAPI, Path
from fastapi.responses import StreamingResponse

from agent import outils
from agent.analyse import analyser
from agent.modele import choisir_modele

log = logging.getLogger("uvicorn.error")

app = FastAPI(title="Agent d'analyse de sinistres")


@app.post("/agent/analyses/{numero}")
async def lancer(numero: Annotated[str, Path(pattern=r"^SIN-\d{1,10}$")]) -> StreamingResponse:
    return StreamingResponse(_evenements(numero), media_type="text/event-stream")


async def _evenements(numero: str) -> AsyncIterator[str]:
    try:
        async with httpx.AsyncClient(base_url=outils.BACKEND_URL, timeout=30) as http:
            en_attente = await outils.taches_en_attente(http, numero)
            tous = await outils.outils_mcp() + outils.outils_backend(http, numero)
            async for type_, texte in analyser(choisir_modele(), tous, numero, en_attente):
                yield _sse(type_, texte)
        yield _sse("fin", "")
    except Exception:  # le détail va dans le journal, jamais dans la réponse
        log.exception("Échec de l'analyse")
        yield _sse("erreur", "L'analyse a échoué. Vérifiez que le backend et le serveur MCP sont démarrés.")


def _sse(type_: str, texte: str) -> str:
    return f"event:{type_}\ndata:{json.dumps({'texte': texte}, ensure_ascii=False)}\n\n"
