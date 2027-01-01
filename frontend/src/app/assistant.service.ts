import { Injectable } from '@angular/core';

export interface Source {
  numero: number;
  titre: string;
  section: string;
  extrait: string;
  score: number;
}

export type Evenement =
  | { type: 'sources'; donnees: Source[] }
  | { type: 'etape' | 'texte' | 'fin' | 'erreur'; donnees: { texte: string } };

/** Lit un flux SSE. Un événement peut arriver coupé en deux : on garde le reste pour la suite. */
export async function* lireEvenements(flux: ReadableStream<Uint8Array>): AsyncGenerator<Evenement> {
  const lecteur = flux.getReader();
  const decodeur = new TextDecoder();
  let tampon = '';
  try {
    while (true) {
      const { done, value } = await lecteur.read();
      if (done) return;
      tampon += decodeur.decode(value, { stream: true });
      const blocs = tampon.split('\n\n');
      tampon = blocs.pop()!;
      for (const bloc of blocs) {
        const lignes = bloc.split('\n');
        const type = lignes.find((l) => l.startsWith('event:'))?.slice(6).trim();
        const donnees = lignes.find((l) => l.startsWith('data:'))?.slice(5);
        if (type && donnees) yield { type, donnees: JSON.parse(donnees) } as Evenement;
      }
    }
  } finally {
    await lecteur.cancel();
  }
}

@Injectable({ providedIn: 'root' })
export class AssistantService {
  // fetch plutôt qu'EventSource : EventSource ne sait pas envoyer de requête POST.
  async *poser(texte: string, signal: AbortSignal): AsyncGenerator<Evenement> {
    const reponse = await fetch('/api/questions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ texte }),
      signal,
    });
    if (!reponse.ok || !reponse.body) throw new Error(`Erreur HTTP ${reponse.status}`);
    yield* lireEvenements(reponse.body);
  }
}
