import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, type Schemas } from './client';
import type { YearMonth } from '../lib/dates';

/** Chaves do cache: invalidar 'transactions' e 'dashboard' depois de qualquer mudança em lançamentos. */
export const keys = {
  accounts: ['accounts'] as const,
  cards: ['cards'] as const,
  categories: ['categories'] as const,
  dashboard: (ym: YearMonth) => ['dashboard', ym.year, ym.month] as const,
  transactions: (filter: TransactionFilter) => ['transactions', filter] as const,
};

const LONG = 5 * 60_000;

export function useAccounts() {
  return useQuery({ queryKey: keys.accounts, queryFn: () => api<Schemas['AccountDto'][]>('/accounts'), staleTime: LONG });
}

export function useCards() {
  return useQuery({ queryKey: keys.cards, queryFn: () => api<Schemas['CardDto'][]>('/cards'), staleTime: LONG });
}

export function useCategories() {
  return useQuery({
    queryKey: keys.categories,
    queryFn: () => api<Schemas['CategoryDto'][]>('/categories'),
    staleTime: LONG,
  });
}

export function useDashboard(ym: YearMonth) {
  return useQuery({
    queryKey: keys.dashboard(ym),
    queryFn: () => api<Schemas['Overview']>(`/dashboard?year=${ym.year}&month=${ym.month}`),
  });
}

export interface TransactionFilter {
  year?: number;
  month?: number;
  q?: string;
  size?: number;
}

export function useTransactions(filter: TransactionFilter) {
  return useInfiniteQuery({
    queryKey: keys.transactions(filter),
    initialPageParam: 0,
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams({ page: String(pageParam), size: String(filter.size ?? 50) });
      if (filter.year) params.set('year', String(filter.year));
      if (filter.month) params.set('month', String(filter.month));
      if (filter.q) params.set('q', filter.q);
      return api<Schemas['PageDtoTransactionView']>(`/transactions?${params}`);
    },
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  });
}

function useInvalidateTransactions() {
  const qc = useQueryClient();
  return () => Promise.all([
    qc.invalidateQueries({ queryKey: ['transactions'] }),
    qc.invalidateQueries({ queryKey: ['dashboard'] }),
  ]);
}

export function useCreateTransaction() {
  const invalidate = useInvalidateTransactions();
  return useMutation({
    mutationFn: (body: Schemas['CreateTransaction']) =>
      api<Schemas['TransactionView'][]>('/transactions', { method: 'POST', body: JSON.stringify(body) }),
    onSuccess: invalidate,
  });
}

export function useUpdateTransaction() {
  const invalidate = useInvalidateTransactions();
  return useMutation({
    mutationFn: ({ id, body }: { id: number; body: Schemas['UpdateTransaction'] }) =>
      api<Schemas['TransactionView']>(`/transactions/${id}`, { method: 'PUT', body: JSON.stringify(body) }),
    onSuccess: invalidate,
  });
}

export function useDeleteTransaction() {
  const invalidate = useInvalidateTransactions();
  return useMutation({
    mutationFn: (id: number) => api<void>(`/transactions/${id}`, { method: 'DELETE' }),
    onSuccess: invalidate,
  });
}
