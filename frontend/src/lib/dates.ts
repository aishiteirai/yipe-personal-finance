/** Datas: a API usa ISO ("2026-03-10"); sem fuso, para o dia não "voltar" um dia no horário de Brasília. */

export function todayIso(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function parseIso(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

const WEEKDAY = new Intl.DateTimeFormat('pt-BR', { weekday: 'short', day: 'numeric', month: 'short' });
const FULL = new Intl.DateTimeFormat('pt-BR', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });

/** Cabeçalho de dia no extrato: "Hoje", "Ontem", "seg., 9 de mar." (com ano se não for o atual). */
export function dayLabel(iso: string, today: string = todayIso()): string {
  if (iso === today) return 'Hoje';
  const t = parseIso(today);
  t.setDate(t.getDate() - 1);
  const yesterday = `${t.getFullYear()}-${String(t.getMonth() + 1).padStart(2, '0')}-${String(t.getDate()).padStart(2, '0')}`;
  if (iso === yesterday) return 'Ontem';
  const date = parseIso(iso);
  return (date.getFullYear() === parseIso(today).getFullYear() ? WEEKDAY : FULL).format(date);
}

const MONTHS = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto', 'Setembro',
  'Outubro', 'Novembro', 'Dezembro'];

export interface YearMonth {
  year: number;
  month: number; // 1-12
}

export function currentYearMonth(): YearMonth {
  const d = new Date();
  return { year: d.getFullYear(), month: d.getMonth() + 1 };
}

export function addMonths(ym: YearMonth, delta: number): YearMonth {
  const index = ym.year * 12 + (ym.month - 1) + delta;
  return { year: Math.floor(index / 12), month: (index % 12) + 1 };
}

export function monthLabel(ym: YearMonth): string {
  return `${MONTHS[ym.month - 1]} ${ym.year}`;
}
