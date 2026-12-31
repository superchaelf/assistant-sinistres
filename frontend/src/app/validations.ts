import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { Proposition, PropositionsService } from './propositions.service';

@Component({
  selector: 'app-validations',
  imports: [DatePipe],
  templateUrl: './validations.html',
  styleUrl: './validations.css',
})
export class Validations implements OnInit {
  protected readonly propositions = inject(PropositionsService);
  protected readonly enCours = signal<string | null>(null);
  protected readonly erreur = signal('');

  ngOnInit(): void {
    this.propositions.charger().catch((e: Error) => this.erreur.set(e.message));
  }

  protected async decider(p: Proposition, decision: 'approuver' | 'refuser'): Promise<void> {
    this.erreur.set('');
    this.enCours.set(p.id);
    try {
      await this.propositions.decider(p.id, decision);
    } catch (e) {
      this.erreur.set((e as Error).message);
    } finally {
      this.enCours.set(null);
    }
  }
}
