import { screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { mockApi, renderWithClient, route } from './test/utils';

const dashboard = {
  year: 2026, month: 3, balance: '1500.00', invested: '300.00',
  today: { credit: '0.00', debit: '32.50' },
  monthTotals: { income: '5000.00', expenses: '2908.00', invested: '800.00', net: '1292.00' },
  daily: [], byCategory: [{ category: 'Transporte', amount: '1357.00' }], flows: [], yearByCategory: {},
};
const page = (items: unknown[]) => ({ items, page: 0, size: 50, totalItems: items.length, totalPages: 1 });

describe('App', () => {
  beforeEach(() => {
    localStorage.clear();
    window.history.pushState({}, '', '/app/');
  });
  afterEach(() => vi.unstubAllGlobals());

  it('token expirado (401) volta para o login', async () => {
    localStorage.setItem('yipe.token', 'velho');
    mockApi(
      route('GET', '/api/v1/dashboard', { status: 401, body: { status: 401, detail: 'Faça login para usar a API.' } }),
      route('GET', '/api/v1/transactions', { status: 401, body: { status: 401 } }),
    );
    renderWithClient(<App />);
    expect(await screen.findByText('Entrar')).toBeInTheDocument();
    await waitFor(() => expect(localStorage.getItem('yipe.token')).toBeNull());
  });

  it('mostra as cinco abas', async () => {
    localStorage.setItem('yipe.token', 'tok');
    mockApi(
      route('GET', '/api/v1/dashboard', { body: dashboard }),
      route('GET', '/api/v1/transactions', { body: page([]) }),
    );
    renderWithClient(<App />);
    for (const label of ['Início', 'Extrato', 'Lançar', 'Faturas', 'Mais']) {
      expect(await screen.findByText(label, { selector: 'ion-label' })).toBeInTheDocument();
    }
  });
});
