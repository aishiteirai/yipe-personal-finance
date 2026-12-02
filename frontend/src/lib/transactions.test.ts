import { describe, expect, it } from 'vitest';
import { groupByDay, signedAmount, type Transaction } from './transactions';
import { transaction } from '../test/utils';

const tx = (o: Record<string, unknown>) => transaction(o) as unknown as Transaction;

describe('lançamentos', () => {
  it('agrupa por dia com total (entradas − gastos)', () => {
    const groups = groupByDay([
      tx({ id: 1, date: '2026-03-10', type: 'INCOME', amount: '100.00' }),
      tx({ id: 2, date: '2026-03-10', type: 'DEBIT', amount: '30.00' }),
      tx({ id: 3, date: '2026-03-09', type: 'CREDIT', amount: '10.00' }),
    ]);
    expect(groups.map((g) => [g.date, g.items.length, g.total])).toEqual([
      ['2026-03-10', 2, 70],
      ['2026-03-09', 1, -10],
    ]);
  });

  it('estorno no cartão (valor negativo) conta como entrada', () => {
    expect(signedAmount({ type: 'CREDIT', amount: '-23.10' })).toEqual({ text: 23.1, positive: true });
    expect(signedAmount({ type: 'DEBIT', amount: '5.00' })).toEqual({ text: 5, positive: false });
  });
});
