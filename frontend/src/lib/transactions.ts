import type { Schemas } from '../api/client';
import {
  arrowDownCircleOutline, cardOutline, cartOutline, constructOutline, receiptOutline, restaurantOutline,
  shieldCheckmarkOutline, trendingUpOutline,
} from 'ionicons/icons';

export type TransactionType = Schemas['TransactionView']['type'];
export type Transaction = Schemas['TransactionView'];

/** Tipos que entram no saldo/gráficos como entrada de dinheiro. */
export function isIncome(type: TransactionType): boolean {
  return type === 'INCOME' || type === 'ADJUSTMENT_INCOME';
}

/** Tipos em que a categoria faz sentido (gastos). */
export function usesCategory(type: TransactionType): boolean {
  return type === 'DEBIT' || type === 'CREDIT' || type === 'VR' || type === 'ADJUSTMENT_EXPENSE';
}

export function typeIcon(type: TransactionType): string {
  switch (type) {
    case 'DEBIT': return cartOutline;
    case 'CREDIT': return cardOutline;
    case 'VR': return restaurantOutline;
    case 'INCOME': return arrowDownCircleOutline;
    case 'INVESTMENT': return trendingUpOutline;
    case 'RESERVE': return shieldCheckmarkOutline;
    case 'INVOICE_PAYMENT': return receiptOutline;
    default: return constructOutline;
  }
}

/** Valor com sinal para exibir: entradas "+", gastos "−". Estorno no cartão (valor negativo) vira "+". */
export function signedAmount(t: Pick<Transaction, 'type' | 'amount'>): { text: number; positive: boolean } {
  const value = Number(t.amount);
  if (isIncome(t.type)) return { text: Math.abs(value), positive: true };
  if (value < 0) return { text: Math.abs(value), positive: true };
  return { text: value, positive: false };
}

export interface DayGroup {
  date: string;
  items: Transaction[];
  /** Soma com sinal (entradas − gastos) do dia. */
  total: number;
}

/** Agrupa lançamentos (já ordenados do mais recente para o mais antigo) por dia. */
export function groupByDay(items: Transaction[]): DayGroup[] {
  const groups: DayGroup[] = [];
  for (const t of items) {
    let g = groups[groups.length - 1];
    if (!g || g.date !== t.date) {
      g = { date: t.date, items: [], total: 0 };
      groups.push(g);
    }
    g.items.push(t);
    const s = signedAmount(t);
    g.total += s.positive ? s.text : -s.text;
  }
  return groups;
}

/** Rótulos curtos de cada tipo, na ordem em que aparecem nas listas. */
export const TYPE_LABELS: Record<TransactionType, string> = {
  DEBIT: 'Débito/Pix',
  CREDIT: 'Crédito',
  VR: 'VR',
  INCOME: 'Entrada',
  INVESTMENT: 'Investimento',
  RESERVE: 'Reserva',
  INVOICE_PAYMENT: 'Pagamento de fatura',
  ADJUSTMENT_INCOME: 'Ajuste de entrada',
  ADJUSTMENT_EXPENSE: 'Ajuste de saída',
};
