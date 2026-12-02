import { expect, test } from '@playwright/test';
import { mockApi, tx } from './api-mock';

test.describe('login', () => {
  test('entra e vê o Início com o saldo', async ({ page }) => {
    const api = await mockApi(page);
    await page.goto('./');
    await page.getByLabel('Usuário', { exact: true }).fill('ryan');
    await page.getByLabel('Senha', { exact: true }).fill('segredo');
    await page.getByRole('button', { name: 'Entrar' }).click();

    await expect(page.getByText('R$ 1.500,00')).toBeVisible();
    await expect(page.getByText('Transporte')).toBeVisible();
    expect(api.requests.find((r) => r.path === '/dashboard')?.auth).toBe('Bearer tok');
  });

  test('senha errada mostra a mensagem e continua no login', async ({ page }) => {
    await mockApi(page);
    await page.goto('./');
    await page.getByLabel('Usuário', { exact: true }).fill('ryan');
    await page.getByLabel('Senha', { exact: true }).fill('errada');
    await page.getByRole('button', { name: 'Entrar' }).click();
    await expect(page.getByRole('alert')).toHaveText('Usuário ou senha inválidos.');
  });

  test('sair volta para o login', async ({ page }) => {
    await mockApi(page, { loggedIn: true });
    await page.goto('./mais');
    await page.getByText('Sair deste aparelho').click();
    await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();
  });
});

test.describe('lançar', () => {
  test('gasto no débito com valor brasileiro; lembra conta e categoria no próximo', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./lancar');
    await page.getByLabel('Valor', { exact: true }).fill('1.234,56');
    await page.getByLabel('Descrição', { exact: true }).fill('  Mercado do mês ');
    await page.locator('ion-chip', { hasText: 'Alimentação' }).click();
    await page.getByRole('button', { name: 'Salvar' }).click();

    await expect(page.getByText('Lançamento salvo')).toBeVisible();
    const post = api.requests.find((r) => r.method === 'POST' && r.path === '/transactions')!;
    expect(post.body).toMatchObject({
      type: 'DEBIT', amount: '1234.56', description: 'Mercado do mês', account: 'Itaú', category: 'Alimentação',
    });
    // Campos de valor e descrição limpos; categoria mantida para o próximo lançamento
    await expect(page.getByLabel('Valor', { exact: true })).toHaveValue('');
    await expect(page.locator('ion-chip[aria-checked="true"]')).toHaveText('Alimentação');
  });

  test('crédito parcelado usa o cartão e envia as parcelas', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./lancar');
    await page.locator('ion-segment-button', { hasText: 'Crédito' }).click();
    await page.getByLabel('Valor', { exact: true }).fill('300');
    await page.getByLabel('Descrição', { exact: true }).fill('Fone');
    await page.locator('ion-select[data-testid="installments"]').click();
    await page.getByRole('radio', { name: '3x', exact: true }).click();
    await page.getByRole('button', { name: 'Salvar' }).click();

    await expect(page.getByText('Compra lançada em 3x')).toBeVisible();
    const post = api.requests.find((r) => r.method === 'POST' && r.path === '/transactions')!;
    expect(post.body).toMatchObject({
      type: 'CREDIT', account: 'Cartão Nubank', amount: '300.00', recurrence: { kind: 'INSTALLMENTS', months: 3 },
    });
  });

  test('valida antes de enviar', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true });
    await page.goto('./lancar');
    await page.getByLabel('Valor', { exact: true }).fill('0');
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(page.getByText('Informe um valor maior que zero.')).toBeVisible();
    await expect(page.getByText('Descreva o lançamento.')).toBeVisible();
    expect(api.requests.some((r) => r.method === 'POST' && r.path === '/transactions')).toBe(false);
  });

  test('mostra o erro do campo vindo da API', async ({ page }) => {
    await mockApi(page, { loggedIn: true });
    await page.goto('./lancar');
    await page.getByLabel('Valor', { exact: true }).fill('10');
    await page.getByLabel('Descrição', { exact: true }).fill('x'.repeat(50));
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(page.getByText('tamanho máximo 40')).toBeVisible();
  });
});

test.describe('extrato', () => {
  test('agrupa por dia, edita e exclui', async ({ page }) => {
    const today = new Date().toISOString().slice(0, 10);
    const api = await mockApi(page, {
      loggedIn: true,
      transactions: [tx({ id: 1, date: today, description: 'Almoço' }), tx({ id: 2, date: today, description: 'Uber', amount: '20.00', category: 'Transporte' })],
    });
    await page.goto('./extrato');
    await expect(page.locator('ion-item-divider', { hasText: 'Hoje' })).toContainText('R$ 52,50');

    await page.locator('.tx-desc', { hasText: 'Almoço' }).click();
    await expect(page.getByText('Editar lançamento')).toBeVisible();
    await expect(page.locator('ion-modal').getByLabel('Valor', { exact: true })).toHaveValue('32,50');
    await page.locator('ion-modal').getByLabel('Valor', { exact: true }).fill('35');
    await page.locator('ion-modal').getByRole('button', { name: 'Salvar alterações' }).click();
    await expect(page.getByText('Lançamento atualizado')).toBeVisible();
    expect(api.requests.find((r) => r.method === 'PUT')?.body).toMatchObject({ amount: '35.00' });

    await page.locator('.tx-desc', { hasText: 'Uber' }).click();
    await page.getByRole('button', { name: 'Excluir lançamento' }).click();
    await page.locator('ion-alert').getByRole('button', { name: 'Excluir' }).click();
    await expect.poll(() => api.requests.some((r) => r.method === 'DELETE' && r.path === '/transactions/2')).toBe(true);
    await expect(page.locator('.tx-desc', { hasText: 'Uber' })).toHaveCount(0);
    // O Ionic enfileira os avisos: este aparece depois que o "Lançamento atualizado" some.
    await expect(page.getByText('Lançamento excluído')).toBeVisible({ timeout: 10_000 });
  });

  test('busca envia o texto para a API', async ({ page }) => {
    const api = await mockApi(page, { loggedIn: true, transactions: [tx({ id: 1, description: 'Aluguel' })] });
    await page.goto('./extrato');
    await page.locator('ion-searchbar input').fill('alug');
    await expect(page.getByText('1 resultado(s) para “alug”')).toBeVisible();
    expect(api.requests.some((r) => r.path === '/transactions' && r.method === 'GET')).toBe(true);
  });
});

test('sessão expirada (401) volta para o login', async ({ page }) => {
  await page.addInitScript(() => localStorage.setItem('yipe.token', 'expirado'));
  await mockApi(page);
  await page.goto('./');
  await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();
});
