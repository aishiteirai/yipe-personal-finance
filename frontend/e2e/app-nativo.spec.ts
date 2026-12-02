import { expect, test, type Page } from '@playwright/test';
import { mockApi } from './api-mock';

/** Simula o app Android: o Capacitor injeta window.Capacitor e o frontend roda de dentro do APK. */
async function asNativeApp(page: Page) {
  await page.addInitScript(() => {
    (window as unknown as { Capacitor: unknown }).Capacitor = {
      isNativePlatform: () => true, getPlatform: () => 'android', isPluginAvailable: () => false,
    };
  });
}

test('app: escolhe o servidor, entra e usa a API do servidor configurado', async ({ page }) => {
  await asNativeApp(page);
  const errors: string[] = [];
  page.on('pageerror', (e) => errors.push(e.message));
  const api = await mockApi(page);
  await page.goto('./');

  await expect(page.getByText('Conectar ao servidor')).toBeVisible();
  await page.getByLabel('Endereço do servidor', { exact: true }).fill('meu-pc.tail1234.ts.net/app/');
  await page.getByRole('button', { name: 'Conectar' }).click();

  await expect(page.getByText('Servidor: meu-pc.tail1234.ts.net')).toBeVisible();
  await page.getByLabel('Usuário', { exact: true }).fill('ryan');
  await page.getByLabel('Senha', { exact: true }).fill('segredo');
  await page.getByRole('button', { name: 'Entrar' }).click();
  await expect(page.getByText('R$ 1.500,00')).toBeVisible();

  expect([...api.hosts]).toEqual(['meu-pc.tail1234.ts.net']);
  expect(await page.evaluate(() => localStorage.getItem('yipe.apiBaseUrl'))).toBe('https://meu-pc.tail1234.ts.net');
  expect(errors).toEqual([]);
});

test('app: servidor fora do ar mostra orientação e não avança', async ({ page }) => {
  await asNativeApp(page);
  await page.route('**/api/v1/**', (route) => route.abort('connectionrefused'));
  await page.goto('./');
  await page.getByLabel('Endereço do servidor', { exact: true }).fill('100.64.1.2:8080');
  await page.getByRole('button', { name: 'Conectar' }).click();
  await expect(page.getByRole('alert')).toContainText('Tailscale está ativo no celular');
  await expect(page.getByText('Conectar ao servidor')).toBeVisible();
});

test('app: aproveita o endereço salvo pela tela de conexão antiga e permite trocar', async ({ page }) => {
  await asNativeApp(page);
  await page.addInitScript(() => {
    if (!sessionStorage.getItem('seeded')) {
      localStorage.setItem('yipe.serverUrl', 'https://antigo.tail1234.ts.net');
      localStorage.setItem('yipe.token', 'tok');
      sessionStorage.setItem('seeded', '1');
    }
  });
  const api = await mockApi(page, { loggedIn: true });
  await page.goto('./mais');

  await expect(page.getByText('Trocar servidor')).toBeVisible();
  await expect(page.getByText('antigo.tail1234.ts.net')).toBeVisible();
  // Telas antigas apontam para o servidor (o app roda em https://localhost)
  await expect(page.locator('ion-item', { hasText: 'Versão antiga completa' }))
    .toHaveAttribute('href', 'https://antigo.tail1234.ts.net/dashboard');

  await page.locator('ion-tab-button[tab="inicio"]').click();
  await expect(page.getByText('R$ 1.500,00')).toBeVisible();
  expect([...api.hosts]).toEqual(['antigo.tail1234.ts.net']);

  await page.locator('ion-tab-button[tab="mais"]').click();
  await page.getByText('Trocar servidor').click();
  await expect(page.getByText('Conectar ao servidor')).toBeVisible();
  expect(await page.evaluate(() => localStorage.getItem('yipe.token'))).toBeNull();
});

test('navegador: sem Capacitor não pede servidor (API na mesma origem)', async ({ page }) => {
  await mockApi(page);
  await page.goto('./');
  await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();
  await expect(page.getByText('Conectar ao servidor')).toHaveCount(0);
});
