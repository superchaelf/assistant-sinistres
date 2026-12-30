// PostgreSQL (compilé en WebAssembly) + pgvector, accessible comme une vraie base sur le port 5433.
// Réservé au développement : une requête à la fois. En production ou en CI, utiliser compose.yaml.
import { PGlite } from '@electric-sql/pglite';
import { vector } from '@electric-sql/pglite-pgvector';
import { PGLiteSocketServer } from '@electric-sql/pglite-socket';

const port = Number(process.env.DB_PORT ?? 5433);
const dossier = process.env.DB_DIR ?? new URL('./donnees', import.meta.url).pathname;

const db = await PGlite.create({ dataDir: decodeURIComponent(dossier), extensions: { vector } });
const serveur = new PGLiteSocketServer({ db, port, host: '127.0.0.1', maxConnections: 10 });
await serveur.start();
console.log(`Base prête sur le port ${port} (Ctrl+C pour arrêter)`);

for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, async () => {
    await serveur.stop();
    await db.close();
    process.exit(0);
  });
}
