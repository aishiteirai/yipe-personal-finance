import { expect, test, type Page } from '@playwright/test';
import { mockApi, UPCOMING_DUE } from './api-mock';

/**
 * Simula o app Android. No aparelho, o Capacitor injeta antes do app:
 *  - window.androidBridge (é por ela que o @capacitor/core sabe que está no Android);
 *  - window.Capacitor com PluginHeaders (plugins disponíveis) e nativePromise/nativeCallback (ponte).
 * `responses` define o que cada "Plugin.método" devolve, em ordem; sem resposta definida, devolve {}.
 */
async function asNativeApp(page: Page, responses: Record<string, unknown[]> = {}) {
  await page.addInitScript((resp) => {
    const queues = resp as Record<string, unknown[]>;
    const w = window as unknown as Record<string, unknown>;
    w.androidBridge = { postMessage: () => undefined };
    w.Capacitor = {
      PluginHeaders: [
        { name: 'ShareTarget', methods: [{ name: 'getSharedFile', rtype: 'promise' },
          { name: 'addListener', rtype: 'callback' }, { name: 'removeListener', rtype: 'promise' }] },
        { name: 'LocalNotifications', methods: [{ name: 'getPending', rtype: 'promise' },
          { name: 'cancel', rtype: 'promise' }, { name: 'checkPermissions', rtype: 'promise' },
          { name: 'requestPermissions', rtype: 'promise' }, { name: 'schedule', rtype: 'promise' }] },
      ],
      nativePromise: async (plugin: string, method: string, options: unknown) => {
        ((w.__nativeCalls ??= []) as unknown[]).push({ plugin, method, options });
        const queue = queues[`${plugin}.${method}`];
        if (queue && queue.length) return queue.shift();
        if (method === 'getPending') return { notifications: [] };
        if (method === 'checkPermissions') return { display: 'granted' };
        return {};
      },
      nativeCallback: () => 'cb-' + Math.random().toString(36).slice(2),
    };
  }, responses);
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

test('início mostra os próximos vencimentos', async ({ page }) => {
  await mockApi(page, { loggedIn: true });
  await page.goto('./inicio');
  const card = page.locator('section[aria-label="Próximos vencimentos"]');
  await expect(card).toContainText('Cartão Nubank');
  await expect(card).toContainText('Vence 05/04');
  await expect(card).toContainText('R$ 250,00');
  await expect(card.locator('ion-badge')).toHaveText('Atrasada');
});

test('app: extrato compartilhado com o YIPE abre a importação com o arquivo escolhido', async ({ page }) => {
  await asNativeApp(page, {
    'ShareTarget.getSharedFile': [
      { file: { name: 'NU_extrato.ofx', mimeType: 'application/x-ofx', base64: 'PE9GWD48L09GWD4=' } },
    ],
  });
  await page.addInitScript(() => {
    localStorage.setItem('yipe.apiBaseUrl', 'https://meu-pc.tail1234.ts.net');
    localStorage.setItem('yipe.token', 'tok');
  });
  const api = await mockApi(page, { loggedIn: true });
  await page.goto('./inicio');

  await expect(page.getByText('Importar extrato')).toBeVisible();
  await expect(page.getByText('NU_extrato.ofx')).toBeVisible();
  await page.locator('ion-select[data-testid="import-account"]').click();
  await page.getByRole('radio', { name: 'Itaú', exact: true }).click();
  await page.getByRole('button', { name: 'Revisar lançamentos' }).click();
  await expect(page.getByText('Revisar importação')).toBeVisible();
  expect(api.requests.some((r) => r.method === 'POST' && r.path === '/imports')).toBe(true);
});

test('app: agenda os avisos de vencimento das faturas futuras', async ({ page }) => {
  await asNativeApp(page);
  await page.addInitScript(() => {
    localStorage.setItem('yipe.apiBaseUrl', 'https://meu-pc.tail1234.ts.net');
    localStorage.setItem('yipe.token', 'tok');
  });
  await mockApi(page, { loggedIn: true });
  await page.goto('./inicio');
  await expect(page.locator('section[aria-label="Próximos vencimentos"]')).toContainText('Próxima');

  const schedule = await expect.poll(async () => page.evaluate(() =>
    ((window as unknown as { __nativeCalls?: { method: string; options: { notifications: unknown[] } }[] }).__nativeCalls ?? [])
      .find((c) => c.method === 'schedule')?.options.notifications)).toHaveLength(2);
  void schedule;
  const notifications = await page.evaluate(() =>
    ((window as unknown as { __nativeCalls: { method: string; options: { notifications: { title: string; schedule: { at: string } }[] } }[] })
      .__nativeCalls.find((c) => c.method === 'schedule')!.options.notifications)
      .map((n) => [n.title, new Date(n.schedule.at).getDate()]));
  const due = Number(UPCOMING_DUE.slice(8, 10));
  expect(notifications[0][0]).toBe('Fatura Cartão Nubank vence em 2 dias');
  expect(notifications[1]).toEqual(['Fatura Cartão Nubank vence hoje', due]);
});
