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

// ---------------- Faturas ----------------

const enc = encodeURIComponent;

export function useInvoicePeriods(card: string | undefined) {
  return useQuery({
    queryKey: ['invoices', card, 'periods'],
    queryFn: () => api<Schemas['InvoicePeriods']>(`/cards/${enc(card!)}/invoices`),
    enabled: !!card,
  });
}

export function useInvoice(card: string | undefined, period: string | undefined) {
  return useQuery({
    queryKey: ['invoices', card, period],
    queryFn: () => api<Schemas['InvoiceView']>(`/cards/${enc(card!)}/invoices/${period}`),
    enabled: !!card && !!period,
  });
}

export function usePayInvoice() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ card, period, body }: { card: string; period: string; body: Schemas['PaymentRequest'] }) =>
      api<Schemas['InvoiceView']>(`/cards/${enc(card)}/invoices/${period}/payments`, {
        method: 'POST', body: JSON.stringify(body),
      }),
    onSuccess: () => Promise.all([
      qc.invalidateQueries({ queryKey: ['invoices'] }),
      qc.invalidateQueries({ queryKey: ['dashboard'] }),
      qc.invalidateQueries({ queryKey: ['transactions'] }),
    ]),
  });
}

// ---------------- Orçamento ----------------

export function useBudget(ym: YearMonth) {
  return useQuery({
    queryKey: ['budget', ym.year, ym.month],
    queryFn: () => api<Schemas['BudgetView']>(`/budget?year=${ym.year}&month=${ym.month}`),
  });
}

export function useBudgetSettings() {
  return useQuery({ queryKey: ['budget', 'settings'], queryFn: () => api<Schemas['BudgetSettingsDto']>('/budget/settings') });
}

export function useSaveBudgetSettings() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['BudgetSettingsDto']) =>
      api<Schemas['BudgetSettingsDto']>('/budget/settings', { method: 'PUT', body: JSON.stringify(body) }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['budget'] }),
  });
}

// ---------------- Importação ----------------

export function useImportPreview() {
  return useMutation({
    mutationFn: ({ file, account }: { file: File; account: string }) => {
      const form = new FormData();
      form.append('file', file);
      form.append('account', account);
      return api<Schemas['ImportPreview']>('/imports', { method: 'POST', body: form });
    },
  });
}

export function useImportConfirm() {
  const invalidate = useInvalidateTransactions();
  return useMutation({
    mutationFn: ({ id, body }: { id: string; body: Schemas['ImportConfirm'] }) =>
      api<Schemas['ImportResult']>(`/imports/${id}/confirm`, { method: 'POST', body: JSON.stringify(body) }),
    onSuccess: invalidate,
  });
}

// ---------------- Cadastros ----------------

type RefKind = 'accounts' | 'cards' | 'categories';

/** Criar (name ausente) ou editar/renomear (name = nome atual) uma conta, cartão ou categoria. */
export function useSaveReference<T>(kind: RefKind) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ name, body }: { name?: string; body: T }) =>
      api<T>(name ? `/${kind}/${enc(name)}` : `/${kind}`, {
        method: name ? 'PUT' : 'POST', body: JSON.stringify(body),
      }),
    // Renomear atualiza lançamentos e orçamento no servidor: recarrega tudo que mostra nomes.
    onSuccess: () => qc.invalidateQueries(),
  });
}

export function useDeleteReference(kind: RefKind) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (name: string) => api<void>(`/${kind}/${enc(name)}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: [kind] }),
  });
}

export function useSalaries() {
  return useQuery({ queryKey: ['salaries'], queryFn: () => api<Schemas['SalaryDto'][]>('/salaries') });
}

export function useSaveSalary() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['SalaryDto']) =>
      api<Schemas['SalaryDto']>(body.id ? `/salaries/${body.id}` : '/salaries', {
        method: body.id ? 'PUT' : 'POST', body: JSON.stringify(body),
      }),
    onSuccess: () => Promise.all([
      qc.invalidateQueries({ queryKey: ['salaries'] }),
      qc.invalidateQueries({ queryKey: ['budget'] }),
    ]),
  });
}

export function useDeleteSalary() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => api<void>(`/salaries/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['salaries'] }),
  });
}

export function useUpcomingInvoices() {
  return useQuery({
    queryKey: ['invoices', 'upcoming'],
    queryFn: () => api<Schemas['UpcomingInvoice'][]>('/invoices/upcoming'),
  });
}

// ---------------- Etapa 5: funções que vieram das telas antigas ----------------

export function useBulkUpdate() {
  const invalidate = useInvalidateTransactions();
  return useMutation({
    mutationFn: (body: Schemas['BulkUpdate']) =>
      api<Schemas['BulkResult']>('/transactions/bulk-update', { method: 'POST', body: JSON.stringify(body) }),
    onSuccess: invalidate,
  });
}

export function useInstallments(id: number | undefined, enabled: boolean) {
  return useQuery({
    queryKey: ['transactions', 'installments', id],
    queryFn: () => api<Schemas['TransactionView'][]>(`/transactions/${id}/installments`),
    enabled: enabled && id !== undefined,
  });
}

export function useRestructureInstallments() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: number; body: Schemas['RestructureInstallments'] }) =>
      api<Schemas['TransactionView'][]>(`/transactions/${id}/installments/restructure`, {
        method: 'POST', body: JSON.stringify(body),
      }),
    onSuccess: () => Promise.all([
      qc.invalidateQueries({ queryKey: ['transactions'] }),
      qc.invalidateQueries({ queryKey: ['dashboard'] }),
      qc.invalidateQueries({ queryKey: ['invoices'] }),
    ]),
  });
}

export function useRestoreBackup() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append('file', file);
      return api<Schemas['BackupRestoreResult']>('/backup/restore', { method: 'POST', body: form });
    },
    onSuccess: () => qc.invalidateQueries(),
  });
}
