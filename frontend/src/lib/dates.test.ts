import { describe, expect, it } from 'vitest';
import { addMonths, dayLabel, monthLabel } from './dates';

describe('datas', () => {
  it('rótulos de dia relativos a hoje', () => {
    expect(dayLabel('2026-03-10', '2026-03-10')).toBe('Hoje');
    expect(dayLabel('2026-03-09', '2026-03-10')).toBe('Ontem');
    expect(dayLabel('2026-02-28', '2026-03-01')).toBe('Ontem');
    expect(dayLabel('2026-03-01', '2026-03-10')).toMatch(/1.*mar/);
    expect(dayLabel('2025-12-31', '2026-03-10')).toMatch(/2025/);
  });

  it('navega entre meses atravessando o ano', () => {
    expect(addMonths({ year: 2026, month: 1 }, -1)).toEqual({ year: 2025, month: 12 });
    expect(addMonths({ year: 2026, month: 12 }, 1)).toEqual({ year: 2027, month: 1 });
    expect(addMonths({ year: 2026, month: 3 }, -14)).toEqual({ year: 2025, month: 1 });
    expect(monthLabel({ year: 2026, month: 3 })).toBe('Março 2026');
  });
});
