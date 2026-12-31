import { TestBed } from '@angular/core/testing';
import { App } from './app';
import { AssistantService, Evenement, lireEvenements } from './assistant.service';

const SOURCE = { numero: 1, titre: 'Contrat vol', section: 'Franchise', extrait: '300 euros.', score: 0.9 };

async function afficher(evenements: Evenement[]): Promise<HTMLElement> {
  const assistant = {
    async *poser() {
      yield* evenements;
    },
  };
  TestBed.configureTestingModule({ providers: [{ provide: AssistantService, useValue: assistant }] });
  const fixture = TestBed.createComponent(App);
  await fixture.whenStable();
  const page: HTMLElement = fixture.nativeElement;
  page.querySelector<HTMLButtonElement>('.accueil button')!.click();
  await new Promise((r) => setTimeout(r, 20));
  await fixture.whenStable();
  return page;
}

function repondre(statut: number, corps: unknown) {
  return Promise.resolve(new Response(JSON.stringify(corps), { status: statut }));
}

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn(() => repondre(200, [])));
});

afterEach(() => vi.unstubAllGlobals());

describe('App', () => {
  it('affiche la réponse et transforme [1] en citation', async () => {
    const page = await afficher([
      { type: 'sources', donnees: [SOURCE] },
      { type: 'texte', donnees: { texte: '300 euros [1], pas [7]' } },
      { type: 'fin', donnees: { texte: '' } },
    ]);
    expect(page.querySelectorAll('.citation').length).toBe(1);
    expect(page.querySelector('.reponse')!.textContent).toContain('pas [7]');
    expect(page.querySelector('summary')!.textContent).toContain('Contrat vol');
  });

  it('signale une réponse interrompue', async () => {
    const page = await afficher([{ type: 'texte', donnees: { texte: '300' } }]);
    expect(page.querySelector('.erreur')!.textContent).toContain('Le serveur ne répond pas');
  });
});

describe('lireEvenements', () => {
  it('reconstitue un événement coupé, même au milieu d’un accent', async () => {
    const octets = new TextEncoder().encode('event:texte\ndata:{"texte":"délai"}\n\n');
    const coupe = octets.indexOf(0xc3) + 1;
    const flux = new ReadableStream<Uint8Array>({
      start(c) {
        c.enqueue(octets.slice(0, coupe));
        c.enqueue(octets.slice(coupe));
        c.close();
      },
    });
    const recus: Evenement[] = [];
    for await (const e of lireEvenements(flux)) recus.push(e);
    expect(recus).toEqual([{ type: 'texte', donnees: { texte: 'délai' } }]);
  });
});
