import { TestBed } from '@angular/core/testing';
import { Analyse } from './analyse';

describe('Analyse', () => {
  let flux: string;
  const appels: string[] = [];

  async function lancer(numero: string) {
    const fixture = TestBed.createComponent(Analyse);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;
    const champ = page.querySelector('input')!;
    champ.value = numero;
    champ.dispatchEvent(new Event('input'));
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    await new Promise((r) => setTimeout(r, 20));
    await fixture.whenStable();
    return page;
  }

  beforeEach(() => {
    appels.length = 0;
    vi.stubGlobal('fetch', async (url: string) => {
      if (url === '/api/propositions') return new Response('[]');
      appels.push(url);
      return new Response(flux);
    });
  });

  afterEach(() => vi.unstubAllGlobals());

  it("affiche les étapes puis l'analyse", async () => {
    flux =
      'event:etape\ndata:{"texte":"Lecture du sinistre"}\n\n' +
      'event:texte\ndata:{"texte":"Franchise de 150 €"}\n\nevent:fin\ndata:{"texte":""}\n\n';
    const page = await lancer('sin-2001');

    expect(appels).toEqual(['/agent/analyses/SIN-2001']);
    expect(page.querySelector('li')!.textContent).toBe('Lecture du sinistre');
    expect(page.querySelector('.analyse')!.textContent).toBe('Franchise de 150 €');
    expect(page.querySelector('[role=alert]')!.textContent).toBe('');
  });

  it('signale une analyse interrompue', async () => {
    flux = 'event:etape\ndata:{"texte":"Lecture du sinistre"}\n\n';
    const page = await lancer('SIN-2001');
    expect(page.querySelector('[role=alert]')!.textContent).toContain('ne répond pas');
  });

  it("n'appelle pas l'agent si le numéro est invalide", async () => {
    const page = await lancer('bonjour');
    expect(appels).toEqual([]);
    expect(page.querySelector('[role=alert]')!.textContent).toContain('SIN-2001');
  });
});
