import type { Schemas } from '../api/client';

type Overview = Schemas['Overview'];

/** Gasto de cada dia do mês (dias sem gasto = 0), para o gráfico de barras. */
export function dailySeries(o: Pick<Overview, 'year' | 'month' | 'daily'>): number[] {
  const days = new Date(o.year, o.month, 0).getDate();
  const series = Array.from({ length: days }, () => 0);
  for (const d of o.daily) series[d.day - 1] = Number(d.amount);
  return series;
}

/** Total de gastos de cada mês do ano (soma de todas as categorias). */
export function monthlyTotals(o: Pick<Overview, 'yearByCategory'>): number[] {
  const totals = Array.from({ length: 12 }, () => 0);
  for (const values of Object.values(o.yearByCategory)) values.forEach((v, i) => { totals[i] += Number(v); });
  return totals;
}

/** Categorias do ano, da maior para a menor, com a fatia de cada uma (0–100). */
export function yearByCategory(o: Pick<Overview, 'yearByCategory'>): { category: string; total: number; share: number }[] {
  const rows = Object.entries(o.yearByCategory).map(([category, values]) => ({
    category, total: values.reduce((a, v) => a + Number(v), 0),
  }));
  const sum = rows.reduce((a, r) => a + r.total, 0) || 1;
  return rows.filter((r) => r.total > 0).sort((a, b) => b.total - a.total)
    .map((r) => ({ ...r, share: (r.total / sum) * 100 }));
}
