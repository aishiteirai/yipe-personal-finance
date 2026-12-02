// Copia o build do frontend (frontend/dist) para www/app: o APK leva as telas dentro dele e abre
// https://localhost/app/ (mesmo caminho /app/ usado no navegador, então o build é um só).
import { cpSync, existsSync, rmSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const dist = join(root, '..', 'frontend', 'dist');
const target = join(root, 'www', 'app');

if (!existsSync(join(dist, 'index.html'))) {
  console.error('frontend/dist não encontrado. Rode antes: npm --prefix ../frontend run build');
  process.exit(1);
}
rmSync(target, { recursive: true, force: true });
cpSync(dist, target, { recursive: true });
console.log('Frontend copiado para www/app');
