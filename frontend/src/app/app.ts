import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Analyse } from './analyse';
import { AssistantService, Source } from './assistant.service';
import { PropositionsService } from './propositions.service';
import { Validations } from './validations';

interface Echange {
  id: number;
  question: string;
  reponse: string;
  sources: Source[];
  etat: 'en-cours' | 'terminee' | 'erreur';
}

@Component({
  selector: 'app-root',
  imports: [FormsModule, Analyse, Validations],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  private readonly assistant = inject(AssistantService);
  private readonly fin = viewChild<ElementRef<HTMLElement>>('fin');
  protected readonly propositions = inject(PropositionsService);
  protected readonly vue = signal<'assistant' | 'analyse' | 'validations'>('assistant');
  private annulation?: AbortController;

  protected readonly exemples = [
    'Les clés étaient sur le contact et la voiture a été volée. Est-ce couvert ?',
    "Quelle est la franchise pour une fuite d'eau ?",
    'Puis-je valider seul un paiement de 8 000 € ?',
    'Où en est le sinistre SIN-2001 ?',
    'Ajoute une relance pour SIN-2001 : les factures manquent.',
  ];
  protected readonly echanges = signal<Echange[]>([]);
  protected readonly enCours = signal(false);
  protected saisie = '';

  constructor() {
    this.compterPropositions();
  }

  /** Met à jour le nombre affiché dans l'onglet. Une erreur ici ne doit pas gêner le chat. */
  private compterPropositions(): void {
    this.propositions.charger().catch(() => undefined);
  }

  protected async envoyer(question = this.saisie): Promise<void> {
    question = question.trim();
    if (!question || this.enCours()) return;

    const id = this.echanges().length;
    this.saisie = '';
    this.enCours.set(true);
    this.echanges.update((liste) => [
      ...liste,
      { id, question, reponse: '', sources: [], etat: 'en-cours' },
    ]);
    this.annulation = new AbortController();
    setTimeout(() => this.fin()?.nativeElement.scrollIntoView?.({ behavior: 'smooth' }));

    try {
      for await (const evenement of this.assistant.poser(question, this.annulation.signal)) {
        switch (evenement.type) {
          case 'sources':
            this.modifier(id, () => ({ sources: evenement.donnees }));
            break;
          case 'texte':
            this.modifier(id, (e) => ({ reponse: e.reponse + evenement.donnees.texte }));
            break;
          case 'erreur':
            this.modifier(id, () => ({ reponse: evenement.donnees.texte, etat: 'erreur' }));
            break;
          case 'fin':
            this.modifier(id, () => ({ etat: 'terminee' }));
        }
      }
      // Le flux s'est fermé sans événement « fin » : la réponse est incomplète.
      if (this.echanges()[id].etat === 'en-cours') throw new Error('Flux interrompu');
    } catch {
      const arret = this.annulation.signal.aborted;
      this.modifier(id, (e) => ({
        etat: arret ? 'terminee' : 'erreur',
        reponse: arret
          ? `${e.reponse}\n\n[Réponse arrêtée]`.trim()
          : 'Le serveur ne répond pas. Vérifiez que le backend est démarré, puis réessayez.',
      }));
    } finally {
      this.enCours.set(false);
      this.compterPropositions();
    }
  }

  protected arreter(): void {
    this.annulation?.abort();
  }

  /** Sépare « texte [1] » en morceaux, pour transformer [1] en lien vers la source. */
  protected morceaux(echange: Echange): { texte: string; numero?: number }[] {
    return echange.reponse
      .split(/(\[\d+\])/)
      .filter((texte) => texte)
      .map((texte) => {
        const numero = Number(/^\[(\d+)\]$/.exec(texte)?.[1]);
        return echange.sources.some((s) => s.numero === numero) ? { texte, numero } : { texte };
      });
  }

  protected ouvrir(echange: Echange, numero: number): void {
    const element = document.getElementById(`source-${echange.id}-${numero}`) as HTMLDetailsElement;
    element.open = true;
    element.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }

  private modifier(id: number, changement: (e: Echange) => Partial<Echange>): void {
    this.echanges.update((liste) =>
      liste.map((e) => (e.id === id ? { ...e, ...changement(e) } : e)),
    );
  }
}
