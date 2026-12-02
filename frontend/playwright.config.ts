import { defineConfig, devices } from '@playwright/test';

/**
 * Testes de ponta a ponta no navegador real (Chromium emulando um Pixel 7). A API é simulada com
 * page.route (ver e2e/api-mock.ts), então não precisam do backend rodando.
 */
export default defineConfig({
  testDir: 'e2e',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? 'github' : 'list',
  use: {
    baseURL: 'http://localhost:4174/app/',
    ...devices['Pixel 7'],
  },
  webServer: {
    command: 'npm run build && npx vite preview --port 4174 --strictPort',
    url: 'http://localhost:4174/app/',
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
  },
});
