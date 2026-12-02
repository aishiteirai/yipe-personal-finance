import { describe, expect, it } from 'vitest';
import { dailySeries, monthlyTotals, yearByCategory } from './reports';

describe('relatórios', () => {
  it('série diária com todos os dias do mês', () => {
    const s = dailySeries({ year: 2026, month: 2, daily: [{ day: 1, amount: '10.00' }, { day: 28, amount: '5.50' }] });
    expect(s).toHaveLength(28);
    expect(s[0]).toBe(10);
    expect(s[27]).toBe(5.5);
    expect(s[1]).toBe(0);
  });

  it('totais por mês e categorias do ano', () => {
    const o = { yearByCategory: {
      Lazer: ['10.00', '0.00', ...Array(10).fill('0.00')],
      Mercado: ['30.00', '20.00', ...Array(10).fill('0.00')],
      Vazia: Array(12).fill('0.00'),
    } };
    expect(monthlyTotals(o).slice(0, 3)).toEqual([40, 20, 0]);
    expect(yearByCategory(o)).toEqual([
      { category: 'Mercado', total: 50, share: (50 / 60) * 100 },
      { category: 'Lazer', total: 10, share: (10 / 60) * 100 },
    ]);
  });
});
