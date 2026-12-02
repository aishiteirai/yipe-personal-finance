import { expect, test } from '@playwright/test';
import { mockApi, tx } from './api-mock';

test('extrato: seleciona vários e muda a categoria de uma vez', async ({ page }) => {
  const today = new Date().toISOString().slice(0, 10);
  const api = await mockApi(page, {
    loggedIn: true,
    transactions: [tx({ id: 1, date: today, description: 'Uber 1' }), tx({ id: 2, date: today, description: 'Uber 2' }),
      tx({ id: 3, date: today, description: 'Padaria' })],
  });
  await page.goto('./extrato');
  await page.getByRole('button', { name: 'Selecionar' }).click();
  await page.locator('.tx-desc', { hasText: 'Uber 1' }).click();
  await page.locator('.tx-desc', { hasText: 'Uber 2' }).click();
  await expect(page.getByText('2 selecionado(s)')).toBeVisible();
  await expect(page.getByRole('checkbox', { name: 'Selecionar Padaria' })).toHaveAttribute('aria-checked', 'false');

  await page.getByRole('button', { name: 'Alterar 2' }).click();
  await page.locator('ion-select[data-testid="bulk-category"]').click();
  await page.getByRole('radio', { name: 'Transporte' }).click();
  await page.getByRole('button', { name: 'Aplicar' }).click();

  await expect(page.getByText('2 lançamento(s) alterado(s)')).toBeVisible();
  await expect(page.locator('ion-title', { hasText: 'Extrato' })).toBeVisible();   // saiu do modo seleção
  const bulk = api.requests.find((r) => r.path === '/transactions/bulk-update')!;
  expect(bulk.body).toMatchObject({ category: 'Transporte' });
  expect([...(bulk.body as { ids: number[] }).ids].sort()).toEqual([1, 2]);
  expect((bulk.body as { account?: string }).account).toBeUndefined();
});

test('extrato: ajustar parcelas de uma compra parcelada', async ({ page }) => {
  const today = new Date().toISOString().slice(0, 10);
  const api = await mockApi(page, {
    loggedIn: true,
    transactions: [
      tx({ id: 10, date: today, type: 'CREDIT', description: 'Celular', amount: '100.00', account: 'Cartão Nubank', installment: '1/3' }),
      tx({ id: 11, date: today, type: 'CREDIT', description: 'Celular', amount: '100.00', account: 'Cartão Nubank', installment: '2/3' }),
    ],
  });
  await page.goto('./extrato');
  await page.locator('.tx-desc', { hasText: 'Celular' }).first().click();
  await expect(page.getByText('Ajustar parcelas')).toBeVisible();
  await expect(page.getByText('2 parcela(s) desta compra')).toBeVisible();

  await page.getByLabel('Quantidade de parcelas', { exact: true }).fill('4');
  await page.getByLabel('Valor de cada parcela', { exact: true }).fill('80');
  await page.getByRole('button', { name: 'Refazer parcelas' }).click();
  await expect(page.getByText('Parcelas refeitas: 4x de R$ 80,00')).toBeVisible();
  expect(api.requests.find((r) => r.path.endsWith('/installments/restructure'))?.body)
    .toMatchObject({ count: 4, amount: '80.00', account: 'Cartão Nubank' });
});

test('lançamento não parcelado não mostra "Ajustar parcelas"', async ({ page }) => {
  const today = new Date().toISOString().slice(0, 10);
  await mockApi(page, { loggedIn: true, transactions: [tx({ id: 1, date: today, description: 'Café' })] });
  await page.goto('./extrato');
  await page.locator('.tx-desc', { hasText: 'Café' }).click();
  await expect(page.getByText('Editar lançamento')).toBeVisible();
  await expect(page.getByText('Ajustar parcelas')).toHaveCount(0);
});

test('mais: restaurar backup mostra o resultado', async ({ page }) => {
  const api = await mockApi(page, { loggedIn: true });
  await page.goto('./mais');
  await expect(page.getByText('Versão antiga')).toHaveCount(0);
  await page.locator('input[aria-label="Arquivo de backup"]').setInputFiles('e2e/fixtures/backup.csv');
  await expect(page.getByText('2 lançamento(s) restaurado(s), 1 já existiam.')).toBeVisible();
  expect(api.requests.some((r) => r.method === 'POST' && r.path === '/backup/restore')).toBe(true);
});

test('relatórios: gasto por dia, ano e categorias', async ({ page }) => {
  await mockApi(page, { loggedIn: true });
  await page.goto('./mais');
  await page.getByText('Relatórios').click();
  const daily = page.locator('section[aria-label="Gasto por dia"]');
  await expect(daily).toContainText('R$ 160,00 no mês');
  await expect(daily).toContainText('maior gasto no dia 10 (R$ 120,00)');
  await expect(page.locator('section[aria-label^="Gastos em"] .bar-col')).toHaveCount(12);
  await expect(page.locator('section[aria-label^="Categorias em"]')).toContainText('Transporte');
  await expect(page.locator('section[aria-label="De onde saiu o dinheiro"]')).toContainText('Itaú → Transporte');
});
