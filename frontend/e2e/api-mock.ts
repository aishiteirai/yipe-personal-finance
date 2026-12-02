import type { Page, Route } from '@playwright/test';

/** API simulada em memória, com o mesmo formato da API real (dinheiro como string, Problem Details). */
export interface MockState {
  token: string | null;
  transactions: Record<string, unknown>[];
  requests: { method: string; path: string; body: unknown; auth: string | null }[];
}

export const dashboard = {
  year: 2026, month: 3, balance: '1500.00', invested: '300.00',
  today: { credit: '0.00', debit: '32.50' },
  monthTotals: { income: '5000.00', expenses: '2908.00', invested: '800.00', net: '1292.00' },
  daily: [], byCategory: [{ category: 'Transporte', amount: '1357.00' }, { category: 'Lazer', amount: '367.00' }],
  flows: [], yearByCategory: {},
};

export function tx(overrides: Record<string, unknown> = {}) {
  return {
    id: 1, date: new Date().toISOString().slice(0, 10), type: 'DEBIT', typeLabel: 'Débito/Pix', amount: '32.50',
    category: 'Alimentação', account: 'Itaú', description: 'Almoço', installment: 'Única', imported: false, ...overrides,
  };
}

export async function mockApi(page: Page, opts: { loggedIn?: boolean; transactions?: Record<string, unknown>[] } = {}) {
  const state: MockState = { token: opts.loggedIn ? 'tok' : null, transactions: opts.transactions ?? [], requests: [] };
  let nextId = 100;

  if (opts.loggedIn) {
    await page.addInitScript(() => localStorage.setItem('yipe.token', 'tok'));
  }

  await page.route('**/api/v1/**', async (route: Route) => {
    const req = route.request();
    const url = new URL(req.url());
    const path = url.pathname.replace('/api/v1', '');
    const method = req.method();
    const body = req.postData() ? JSON.parse(req.postData()!) : undefined;
    const auth = req.headers()['authorization'] ?? null;
    state.requests.push({ method, path, body, auth });
    const json = (status: number, data?: unknown) =>
      route.fulfill({ status, contentType: 'application/json', body: data === undefined ? '' : JSON.stringify(data) });

    if (method === 'POST' && path === '/auth/login') {
      if (body.password !== 'segredo') return json(401, { status: 401, detail: 'Usuário ou senha inválidos.' });
      state.token = 'tok';
      return json(200, { token: 'tok', username: body.username });
    }
    if (auth !== `Bearer ${state.token}` || !state.token) {
      return json(401, { status: 401, detail: 'Faça login para usar a API.' });
    }
    if (path === '/auth/logout') { state.token = null; return json(204); }
    if (path === '/accounts') return json(200, [{ name: 'Itaú', type: 'Banco' }, { name: 'Vale Refeição', type: 'VR' }]);
    if (path === '/cards') return json(200, [{ name: 'Cartão Nubank', bank: 'Nubank', closingDay: 25, dueDay: 5 }]);
    if (path === '/categories') return json(200, [{ name: 'Alimentação' }, { name: 'Lazer' }, { name: 'Transporte' }]);
    if (path === '/dashboard') return json(200, dashboard);

    if (path === '/transactions' && method === 'GET') {
      const q = url.searchParams.get('q')?.toLowerCase();
      const items = state.transactions.filter((t) => !q || String(t.description).toLowerCase().includes(q));
      return json(200, { items, page: 0, size: 50, totalItems: items.length, totalPages: 1 });
    }
    if (path === '/transactions' && method === 'POST') {
      if (String(body.description).length > 40) {
        return json(400, { status: 400, detail: 'Dados inválidos.', errors: { description: 'tamanho máximo 40' } });
      }
      const months = body.recurrence?.months ?? 1;
      const created = Array.from({ length: months }, (_, i) => tx({
        ...body, id: nextId++, amount: body.amount, installment: months > 1 ? `${i + 1}/${months}` : 'Única',
        typeLabel: body.type, category: body.category ?? null,
      }));
      state.transactions.unshift(...created);
      return json(201, created);
    }
    const m = /^\/transactions\/(\d+)$/.exec(path);
    if (m) {
      const id = Number(m[1]);
      const index = state.transactions.findIndex((t) => t.id === id);
      if (index < 0) return json(404, { status: 404, detail: 'Lançamento não encontrado' });
      if (method === 'DELETE') { state.transactions.splice(index, 1); return json(204); }
      if (method === 'PUT') {
        state.transactions[index] = { ...state.transactions[index], ...body, category: body.category ?? null };
        return json(200, state.transactions[index]);
      }
    }
    return json(404, { status: 404, detail: `sem mock: ${method} ${path}` });
  });
  return state;
}
