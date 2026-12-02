import { expect, test } from '@playwright/test';
import { mockApi } from './api-mock';

test.describe('faturas', () => {
  test('abre a fatura atual, troca de fatura e registra o pagamento', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./faturas');
    await expect(page.getByText('Fatura de Maio/2026')).toBeVisible();
    await expect(page.locator('ion-chip', { hasText: 'mai/26 · atual' })).toHaveAttribute('aria-checked', 'true');

    await page.locator('ion-chip', { hasText: 'abr/26' }).click();
    await expect(page.getByText('Fatura de Abril/2026')).toBeVisible();
    await expect(page.locator('.invoice-card ion-badge')).toHaveText('Fechada');
    await expect(page.getByText('Vence')).toContainText('05/04');
    await expect(page.locator('.tx-desc', { hasText: 'Mercado' })).toBeVisible();

    await page.getByRole('button', { name: 'Pagar R$ 250,00' }).click();
    await expect(page.getByLabel('Valor do pagamento', { exact: true })).toHaveValue('250,00');
    await page.getByRole('button', { name: 'Registrar pagamento' }).click();
    await expect(page.getByText('Pagamento registrado')).toBeVisible();
    await expect(page.locator('.invoice-card ion-badge')).toHaveText('Paga');
    expect(api.requests.find((r) => r.path.endsWith('/payments'))?.body).toMatchObject({ account: 'Itaú', amount: '250.00' });
  });
});

test.describe('importar extrato', () => {
  test('envia o arquivo, revisa (duplicata desmarcada) e importa', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./importar');

    await page.getByRole('button', { name: 'Revisar lançamentos' }).click();
    await expect(page.getByRole('alert')).toHaveText('Escolha de qual conta ou cartão é o extrato.');

    await page.locator('ion-select[data-testid="import-account"]').click();
    await page.getByRole('radio', { name: 'Itaú', exact: true }).click();
    await page.locator('input[type=file]').setInputFiles('../backend/src/test/resources/extratos/itau-conta.ofx');
    await page.getByRole('button', { name: 'Revisar lançamentos' }).click();

    await expect(page.getByText('Revisar importação')).toBeVisible();
    await expect(page.getByText('1 já importada(s), desmarcada(s)')).toBeVisible();
    await expect(page.getByRole('checkbox', { name: 'Importar PADARIA' })).not.toBeChecked();
    await expect(page.getByRole('button', { name: 'Importar 2' })).toBeVisible();

    // Desmarca o Uber: o botão acompanha
    await page.getByRole('checkbox', { name: 'Importar UBER *TRIP' }).click();
    await page.getByRole('button', { name: 'Importar 1' }).click();

    await expect(page.getByText('1 lançamento(s) importado(s) em Itaú')).toBeVisible();
    await expect(page.getByText('Março 2026')).toBeVisible();   // extrato abre no mês importado
    const confirm = api.requests.find((r) => r.path === '/imports/prev-1/confirm')!;
    expect(confirm.body).toMatchObject({ include: [0] });
    const upload = api.requests.find((r) => r.path === '/imports')!;
    expect(upload.method).toBe('POST');
  });
});

test.describe('orçamento', () => {
  test('mostra as caixas e salva o ajuste (validando a soma)', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./orcamento');
    const needs = page.locator('section[aria-label="Necessidades"]');
    await expect(needs).toContainText('R$ 2.500,00');
    await expect(page.locator('section[aria-label="Investir"]')).toHaveClass(/bucket-over/);   // 2100 de 1000
    await expect(page.locator('section[aria-label="Desejos"]')).toHaveClass(/bucket-ok/);

    await page.getByRole('button', { name: 'Ajustar' }).click();
    await page.getByLabel('Necessidades (%)', { exact: true }).fill('60');
    await page.getByRole('button', { name: 'Salvar orçamento' }).click();
    await expect(page.getByRole('alert')).toContainText('somam 110%');

    await page.getByLabel('Desejos (%)', { exact: true }).fill('20');
    await page.locator('ion-modal ion-item', { hasText: 'Lazer' }).locator('ion-segment-button', { hasText: '—' }).click();
    await page.getByRole('button', { name: 'Salvar orçamento' }).click();
    await expect(page.getByText('Orçamento salvo')).toBeVisible();
    await expect(needs).toContainText('R$ 3.000,00');
    expect(api.requests.find((r) => r.method === 'PUT' && r.path === '/budget/settings')?.body).toMatchObject({
      needsPercent: 60, wantsPercent: 20, investPercent: 20, wantsCategories: [],
    });
  });
});

test.describe('configurações', () => {
  test('categoria em uso não pode ser excluída; renomear funciona', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./configuracoes');
    await page.locator('ion-segment-button', { hasText: 'Categorias' }).click();
    await page.locator('ion-item', { hasText: 'Lazer' }).click();

    await page.getByRole('button', { name: 'Excluir' }).click();
    await page.locator('ion-alert').getByRole('button', { name: 'Excluir' }).click();
    await expect(page.getByRole('alert')).toContainText('tem 34 lançamento(s)');

    await page.getByLabel('Nome', { exact: true }).fill('Diversão');
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(page.getByText('Categoria salva')).toBeVisible();
    await expect(page.locator('ion-item', { hasText: 'Diversão' })).toBeVisible();
    expect(api.requests.find((r) => r.method === 'PUT')?.path).toBe('/categories/Lazer');
  });

  test('nova categoria duplicada mostra o aviso do servidor', async ({ page }) => {
    await mockApi(page, { loggedIn: true });
    await page.goto('./configuracoes');
    await page.locator('ion-segment-button', { hasText: 'Categorias' }).click();
    await page.getByRole('button', { name: 'Adicionar' }).click();
    await page.getByLabel('Nome', { exact: true }).fill('Lazer');
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(page.getByRole('alert')).toContainText('Já existe uma categoria chamada "Lazer"');
  });

  test('salário: valida dia e valor antes de enviar', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./configuracoes');
    await page.locator('ion-segment-button', { hasText: 'Salários' }).click();
    await expect(page.getByText('R$ 5.000,00 · dia 5 · Itaú')).toBeVisible();
    await page.getByRole('button', { name: 'Adicionar' }).click();
    await page.getByLabel('Nome', { exact: true }).fill('Freela');
    await page.getByLabel('Dia do pagamento', { exact: true }).fill('40');
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(page.getByRole('alert')).toHaveText('Dia do pagamento entre 1 e 31.');
    await page.getByLabel('Dia do pagamento', { exact: true }).fill('20');
    await page.getByLabel('Valor do salário', { exact: true }).fill('1.500');
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(page.getByText('Salário salvo')).toBeVisible();
    expect(api.requests.find((r) => r.method === 'POST' && r.path === '/salaries')?.body)
      .toMatchObject({ name: 'Freela', day: 20, amount: '1500.00', account: 'Itaú' });
  });
});

test('Mais baixa o backup em CSV com o token', async ({ page }) => {
  const api = await mockApi(page, { loggedIn: true });
  await page.goto('./mais');
  const download = page.waitForEvent('download');
  await page.getByText('Baixar backup (CSV)').click();
  expect((await download).suggestedFilename()).toBe('yipe_backup_2026-12-02.csv');
  expect(api.requests.find((r) => r.path === '/export')?.auth).toBe('Bearer tok');
});

test('Mais leva às telas novas', async ({ page }) => {
  await mockApi(page, { loggedIn: true });
  await page.goto('./mais');
  await page.getByText('Contas, cartões e categorias').click();
  await expect(page.getByText('Configurações')).toBeVisible();
});
