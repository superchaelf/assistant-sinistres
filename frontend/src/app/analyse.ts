import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { lireEvenements } from './assistant.service';
import { PropositionsService } from './propositions.service';

/** Lance l'agent Python (LangChain) sur un sinistre et affiche ses étapes en direct. */
@Component({
  selector: 'app-analyse',
  imports: [FormsModule],
  templateUrl: './analyse.html',
  styleUrl: './analyse.css',
})
export class Analyse {
  protected readonly propositions = inject(PropositionsService);
  protected readonly exemples = ['SIN-2001', 'SIN-2002', 'SIN-2003'];
  protected readonly etapes = signal<string[]>([]);
  protected readonly texte = signal('');
  protected readonly erreur = signal('');
  protected readonly enCours = signal(false);
  protected saisie = '';

  protected async analyser(numero = this.saisie): Promise<void> {
    numero = numero.trim().toUpperCase();
    if (this.enCours()) return;
    this.saisie = numero;
    this.etapes.set([]);
    this.texte.set('');
    this.erreur.set('');
    if (!/^SIN-\d{1,10}$/.test(numero)) {
      this.erreur.set('Saisissez un numéro de sinistre, par exemple SIN-2001.');
      return;
    }

    this.enCours.set(true);
    let termine = false;
    try {
      const reponse = await fetch(`/agent/analyses/${numero}`, { method: 'POST' });
      if (!reponse.ok || !reponse.body) throw new Error(`Erreur HTTP ${reponse.status}`);
      for await (const evenement of lireEvenements(reponse.body)) {
        if (evenement.type === 'etape') this.etapes.update((e) => [...e, evenement.donnees.texte]);
        if (evenement.type === 'texte') this.texte.set(evenement.donnees.texte);
        if (evenement.type === 'erreur') this.erreur.set(evenement.donnees.texte);
        termine ||= evenement.type === 'fin' || evenement.type === 'erreur';
      }
      if (!termine) throw new Error('Flux interrompu');
    } catch {
      this.erreur.set("L'agent ne répond pas. Vérifiez qu'il est démarré, puis réessayez.");
    } finally {
      this.enCours.set(false);
      this.propositions.charger().catch(() => undefined);
    }
  }
}
