import type { Page, Route } from '@playwright/test';

/** API simulada em memória, com o mesmo formato da API real (dinheiro como string, Problem Details). */
export interface MockState {
  token: string | null;
  transactions: Record<string, unknown>[];
  categories: string[];
  budgetSettings: Record<string, unknown>;
  invoicePaid: string;
  /** Hosts que receberam chamadas da API (no modo app, deve ser o servidor configurado). */
  hosts: Set<string>;
  requests: { method: string; path: string; body: unknown; auth: string | null }[];
}

export const dashboard = {
  year: 2026, month: 3, balance: '1500.00', invested: '300.00',
  today: { credit: '0.00', debit: '32.50' },
  monthTotals: { income: '5000.00', expenses: '2908.00', invested: '800.00', net: '1292.00' },
  daily: [{ day: 3, amount: '40.00' }, { day: 10, amount: '120.00' }],
  byCategory: [{ category: 'Transporte', amount: '1357.00' }, { category: 'Lazer', amount: '367.00' }],
  flows: [{ source: 'Itaú', target: 'Transporte', amount: '1357.00' }],
  yearByCategory: { Transporte: ['100.00', '200.00', '1357.00', ...Array(9).fill('0.00')], Lazer: ['50.00', ...Array(11).fill('0.00')] },
};

/** Vencimento daqui a 10 dias (ISO, horário local): gera avisos futuros nos testes do app. */
export const UPCOMING_DUE = (() => {
  const d = new Date();
  d.setDate(d.getDate() + 10);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
})();

export function tx(overrides: Record<string, unknown> = {}) {
  return {
    id: 1, date: new Date().toISOString().slice(0, 10), type: 'DEBIT', typeLabel: 'Débito/Pix', amount: '32.50',
    category: 'Alimentação', account: 'Itaú', description: 'Almoço', installment: 'Única', imported: false, ...overrides,
  };
}

export async function mockApi(page: Page, opts: { loggedIn?: boolean; transactions?: Record<string, unknown>[] } = {}) {
  const state: MockState = {
    token: opts.loggedIn ? 'tok' : null,
    transactions: opts.transactions ?? [],
    categories: ['Alimentação', 'Lazer', 'Transporte'],
    budgetSettings: { needsPercent: 50, wantsPercent: 30, investPercent: 20, baseIncome: null,
      needsCategories: ['Alimentação', 'Transporte'], wantsCategories: ['Lazer'] },
    invoicePaid: '0.00',
    hosts: new Set<string>(),
    requests: [],
  };
  let nextId = 100;

  if (opts.loggedIn) {
    await page.addInitScript(() => localStorage.setItem('yipe.token', 'tok'));
  }

  await page.route('**/api/v1/**', async (route: Route) => {
    const req = route.request();
    const url = new URL(req.url());
    const path = url.pathname.replace('/api/v1', '');
    const method = req.method();
    const isJson = (req.headers()['content-type'] ?? '').includes('application/json');
    const body = isJson && req.postData() ? JSON.parse(req.postData()!) : undefined;
    const auth = req.headers()['authorization'] ?? null;
    if (method !== 'OPTIONS') state.requests.push({ method, path, body, auth });
    // No modo app a API é de outra origem: responde com CORS, como o backend real (ApiSecurityConfig).
    const cors = {
      'Access-Control-Allow-Origin': req.headers()['origin'] ?? '*',
      'Access-Control-Allow-Headers': 'Authorization, Content-Type, Accept',
      'Access-Control-Allow-Methods': 'GET, POST, PUT, PATCH, DELETE, OPTIONS',
    };
    if (method === 'OPTIONS') return route.fulfill({ status: 200, headers: cors });
    state.hosts.add(url.host);
    const json = (status: number, data?: unknown) =>
      route.fulfill({ status, contentType: 'application/json', headers: cors, body: data === undefined ? '' : JSON.stringify(data) });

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
    if (path === '/categories' && method === 'GET') return json(200, state.categories.map((name) => ({ name })));
    if (path === '/categories' && method === 'POST') {
      if (state.categories.includes(body.name)) return json(409, { status: 409, detail: `Já existe uma categoria chamada "${body.name}".` });
      state.categories.push(body.name);
      return json(201, { name: body.name });
    }
    const cat = /^\/categories\/(.+)$/.exec(path);
    if (cat) {
      const name = decodeURIComponent(cat[1]);
      if (method === 'DELETE') {
        if (name === 'Lazer') return json(409, { status: 409, detail: 'A categoria "Lazer" tem 34 lançamento(s).' });
        state.categories = state.categories.filter((c) => c !== name);
        return json(204);
      }
      if (method === 'PUT') {
        state.categories = state.categories.map((c) => (c === name ? body.name : c));
        return json(200, { name: body.name });
      }
    }
    if (path === '/salaries' && method === 'GET') return json(200, [{ id: 1, name: 'Salário', day: 5, amount: '5000.00', account: 'Itaú' }]);
    if (path === '/salaries' && method === 'POST') return json(201, { ...body, id: 2 });

    // Faturas do Cartão Nubank: abr/26 fechada com uma compra; mai/26 aberta
    if (path === '/cards/Cart%C3%A3o%20Nubank/invoices' || path === '/cards/Cartão Nubank/invoices') {
      return json(200, { card: 'Cartão Nubank', current: '2026-05', periods: ['2026-05', '2026-04'] });
    }
    const inv = /^\/cards\/[^/]+\/invoices\/(\d{4}-\d{2})(\/payments)?$/.exec(path);
    if (inv) {
      const period = inv[1];
      if (inv[2] && method === 'POST') state.invoicePaid = body.amount;
      const total = period === '2026-04' ? '250.00' : '0.00';
      const paid = period === '2026-04' ? state.invoicePaid : '0.00';
      const remaining = (Number(total) - Number(paid)).toFixed(2);
      return json(inv[2] ? 201 : 200, {
        card: 'Cartão Nubank', period, label: period === '2026-04' ? 'Abril/2026' : 'Maio/2026',
        total, paid, remaining, closingDate: period === '2026-04' ? '2026-03-25' : '2026-04-25',
        dueDate: period === '2026-04' ? '2026-04-05' : '2026-05-05',
        status: Number(remaining) === 0 && Number(total) > 0 ? 'Paga' : period === '2026-04' ? 'Fechada' : 'Aberta',
        transactions: period === '2026-04'
          ? [tx({ id: 50, type: 'CREDIT', description: 'Mercado', amount: '250.00', account: 'Cartão Nubank', date: '2026-03-10' })]
          : [],
      });
    }

    if (path === '/budget/settings' && method === 'GET') return json(200, state.budgetSettings);
    if (path === '/budget/settings' && method === 'PUT') {
      state.budgetSettings = { ...body, baseIncome: body.baseIncome ?? null };
      return json(200, state.budgetSettings);
    }
    if (path === '/budget') {
      const b = state.budgetSettings as { needsPercent: number; wantsPercent: number; investPercent: number;
        needsCategories: string[]; wantsCategories: string[] };
      const bucket = (percent: number, spent: number) => {
        const ceiling = (5000 * percent) / 100;
        return { percent, ceiling: ceiling.toFixed(2), spent: spent.toFixed(2), usedPercent: ceiling ? (spent / ceiling) * 100 : 0 };
      };
      return json(200, {
        year: 2026, month: 3, baseIncome: '5000.00', realIncome: '5000.00', expectedIncome: '5000.00',
        needs: bucket(b.needsPercent, 1000), wants: bucket(b.wantsPercent, 700), invest: bucket(b.investPercent, 2100),
        needsCategories: b.needsCategories, wantsCategories: b.wantsCategories, allCategories: state.categories,
      });
    }

    if (path === '/imports' && method === 'POST') {
      return json(201, {
        id: 'prev-1', account: 'Itaú', card: false, format: 'OFX (conta)', skippedLines: 0, selected: 2, duplicates: 1,
        rows: [
          { index: 0, date: '2026-03-05', description: 'PAGTO SALARIO', amount: '5000.00', type: 'INCOME', category: null,
            installment: 'Única', externalId: 'F1', duplicate: false, note: null, includedByDefault: true },
          { index: 1, date: '2026-03-06', description: 'UBER *TRIP', amount: '32.50', type: 'DEBIT', category: 'Transporte',
            installment: 'Única', externalId: 'F2', duplicate: false, note: null, includedByDefault: true },
          { index: 2, date: '2026-03-07', description: 'PADARIA', amount: '10.00', type: 'DEBIT', category: null,
            installment: 'Única', externalId: 'F3', duplicate: true, note: 'Já importado antes', includedByDefault: false },
        ],
      });
    }
    if (path === '/imports/prev-1/confirm') return json(200, { imported: body.include.length, ignored: 3 - body.include.length });
    if (path === '/dashboard') return json(200, dashboard);
    if (path === '/invoices/upcoming') {
      return json(200, [
        { card: 'Cartão Nubank', period: '2026-04', label: 'Abril/2026', dueDate: '2026-04-05', total: '250.00',
          remaining: '250.00', status: 'Atrasada' },
        { card: 'Cartão Nubank', period: UPCOMING_DUE.slice(0, 7), label: 'Próxima', dueDate: UPCOMING_DUE,
          total: '99.90', remaining: '99.90', status: 'Fechada' },
      ]);
    }
    if (path === '/export') {
      return route.fulfill({ status: 200, contentType: 'text/csv',
        headers: { ...cors, 'Content-Disposition': 'attachment; filename="yipe_backup_2026-12-02.csv"' },
        body: 'data,descricao,valor\n' });
    }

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
    if (path === '/transactions/bulk-update' && method === 'POST') {
      for (const t of state.transactions) {
        if (body.ids.includes(t.id)) {
          if (body.category) t.category = body.category;
          if (body.account) t.account = body.account;
        }
      }
      return json(200, { updated: body.ids.length });
    }
    const inst = /^\/transactions\/(\d+)\/installments(\/restructure)?$/.exec(path);
    if (inst) {
      const base = state.transactions.find((t) => t.id === Number(inst[1]));
      if (!base) return json(404, { status: 404, detail: 'Lançamento não encontrado' });
      const group = state.transactions.filter((t) => t.description === base.description && String(t.installment).includes('/'));
      if (!inst[2]) return json(200, group);
      state.transactions = state.transactions.filter((t) => !group.includes(t));
      const novas = Array.from({ length: body.count }, (_, i) => tx({
        id: 500 + i, description: base.description, type: base.type, amount: body.amount, account: body.account,
        installment: `${i + 1}/${body.count}`, date: `2026-0${i + 1}-${String(body.day).padStart(2, '0')}`,
      }));
      state.transactions.unshift(...novas);
      return json(200, novas);
    }
    if (path === '/backup/restore' && method === 'POST') return json(200, { imported: 2, skipped: 1, errors: 0 });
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
