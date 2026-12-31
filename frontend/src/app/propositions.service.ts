import { computed, Injectable, signal } from '@angular/core';

export interface Proposition {
  id: string;
  numeroSinistre: string;
  titre: string;
  echeance: string;
  motif: string;
  question: string;
  statut: 'EN_ATTENTE' | 'EN_COURS' | 'APPROUVEE' | 'REFUSEE';
  creeeLe: string;
  decideeLe: string | null;
}

@Injectable({ providedIn: 'root' })
export class PropositionsService {
  readonly liste = signal<Proposition[]>([]);
  readonly aTraiter = computed(() =>
    this.liste().filter((p) => p.statut === 'EN_ATTENTE' || p.statut === 'EN_COURS'),
  );
  readonly decidees = computed(() =>
    this.liste().filter((p) => p.statut === 'APPROUVEE' || p.statut === 'REFUSEE'),
  );

  async charger(): Promise<void> {
    this.liste.set(await this.appeler<Proposition[]>('/api/propositions'));
  }

  /** Recharge toujours la liste ensuite : le serveur seul connaît le vrai statut. */
  async decider(id: string, decision: 'approuver' | 'refuser'): Promise<void> {
    try {
      await this.appeler(`/api/propositions/${id}/${decision}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: '{}',
      });
    } finally {
      await this.charger().catch(() => undefined);
    }
  }

  private async appeler<T>(url: string, options?: RequestInit): Promise<T> {
    const reponse = await fetch(url, options);
    if (!reponse.ok) {
      const erreur = await reponse.json().catch(() => null);
      throw new Error(erreur?.detail ?? 'Le serveur ne répond pas. Réessayez.');
    }
    return reponse.json();
  }
}
