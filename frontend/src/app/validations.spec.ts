import { TestBed } from '@angular/core/testing';
import { Proposition } from './propositions.service';
import { Validations } from './validations';

const PROPOSITION: Proposition = {
  id: 'p1',
  numeroSinistre: 'SIN-2001',
  titre: 'Relancer Camille Martin',
  echeance: '2027-01-15',
  motif: 'Factures manquantes',
  question: 'Ajoute une relance',
  statut: 'EN_ATTENTE',
  creeeLe: '2026-12-30T10:00:00Z',
  decideeLe: null,
};

describe('Validations', () => {
  const json = (corps: unknown, status = 200) => new Response(JSON.stringify(corps), { status });
  let proposition: Proposition;
  let reponseDecision: () => Response;
  const appels: string[] = [];

  async function ouvrir() {
    const fixture = TestBed.createComponent(Validations);
    const stabiliser = async () => {
      await new Promise((r) => setTimeout(r, 10));
      await fixture.whenStable();
    };
    await stabiliser();
    return { page: fixture.nativeElement as HTMLElement, stabiliser };
  }

  beforeEach(() => {
    appels.length = 0;
    proposition = { ...PROPOSITION };
    vi.stubGlobal('fetch', async (url: string, options?: RequestInit) => {
      if (options?.method !== 'POST') return json([proposition]);
      appels.push(url);
      return reponseDecision();
    });
  });

  afterEach(() => vi.unstubAllGlobals());

  it('ne décide rien sans clic, puis approuve', async () => {
    reponseDecision = () => {
      proposition = { ...proposition, statut: 'APPROUVEE', decideeLe: '2026-12-30T11:00:00Z' };
      return json(proposition);
    };
    const { page, stabiliser } = await ouvrir();
    expect(page.textContent).toContain('Factures manquantes');
    expect(appels).toEqual([]);

    page.querySelector<HTMLButtonElement>('.actions button')!.click();
    await stabiliser();

    expect(appels).toEqual(['/api/propositions/p1/approuver']);
    expect(page.textContent).toContain('Tâche créée');
    expect(page.querySelector('.actions')).toBeNull();
  });

  it('propose seulement de réessayer si la création est incertaine', async () => {
    reponseDecision = () => {
      proposition = { ...proposition, statut: 'EN_COURS' };
      return json({ detail: 'Le serveur de gestion ne répond pas.' }, 502);
    };
    const { page, stabiliser } = await ouvrir();
    page.querySelector<HTMLButtonElement>('.actions button')!.click();
    await stabiliser();

    expect(page.querySelector('[role=alert]')!.textContent).toContain('ne répond pas');
    const boutons = [...page.querySelectorAll('.actions button')].map((b) => b.textContent!.trim());
    expect(boutons).toEqual(['Réessayer']);
  });
});
