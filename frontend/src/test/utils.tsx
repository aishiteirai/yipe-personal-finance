import { render } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ReactElement } from 'react';
import { vi } from 'vitest';

export function renderWithClient(ui: ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

type Handler = (url: URL, init: RequestInit) => { status?: number; body?: unknown } | undefined;

/** Simula a API: cada handler recebe a URL e devolve {status, body}; o primeiro que responder vence. */
export function mockApi(...handlers: Handler[]) {
  const calls: { url: URL; init: RequestInit; body: unknown }[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = new URL(String(input), 'http://localhost');
    const body = typeof init.body === 'string' ? JSON.parse(init.body) : undefined;
    calls.push({ url, init, body });
    for (const h of handlers) {
      const r = h(url, init);
      if (r) {
        return new Response(r.body === undefined ? null : JSON.stringify(r.body), {
          status: r.status ?? 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
    }
    return new Response(JSON.stringify({ status: 404, detail: `sem mock: ${url.pathname}` }), { status: 404 });
  });
  vi.stubGlobal('fetch', fetchMock);
  return { calls, fetchMock };
}

export const route = (method: string, path: string | RegExp, response: { status?: number; body?: unknown }): Handler =>
  (url, init) => {
    const m = (init.method ?? 'GET').toUpperCase();
    const matches = typeof path === 'string' ? url.pathname === path : path.test(url.pathname);
    return m === method && matches ? response : undefined;
  };

export const referenceData = [
  route('GET', '/api/v1/accounts', { body: [{ name: 'Itaú', type: 'Banco' }, { name: 'Vale Refeição', type: 'VR' }] }),
  route('GET', '/api/v1/cards', { body: [{ name: 'Cartão Nubank', bank: 'Nubank', closingDay: 25, dueDay: 5 }] }),
  route('GET', '/api/v1/categories', { body: [{ name: 'Alimentação' }, { name: 'Transporte' }] }),
];

export function transaction(overrides: Record<string, unknown> = {}) {
  return {
    id: 1, date: '2026-03-10', type: 'DEBIT', typeLabel: 'Débito/Pix', amount: '32.50', category: 'Alimentação',
    account: 'Itaú', description: 'Almoço', installment: 'Única', imported: false, ...overrides,
  };
}
