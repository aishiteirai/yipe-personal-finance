import { describe, expect, it } from 'vitest';
import { buildReminders, REMINDER_ID_BASE } from './reminders';

const inv = (dueDate: string, remaining = '250.00') => ({
  card: 'Cartão Nubank', period: dueDate.slice(0, 7), label: 'Abril/2026', dueDate,
  total: remaining, remaining, status: 'Fechada',
});

describe('avisos de vencimento', () => {
  const now = new Date(2026, 3, 1, 12, 0); // 01/04/2026 12h

  it('agenda 2 dias antes e no dia, às 9h', () => {
    const r = buildReminders([inv('2026-04-05')], now);
    expect(r.map((x) => [x.title, x.at.getDate(), x.at.getHours()])).toEqual([
      ['Fatura Cartão Nubank vence em 2 dias', 3, 9],
      ['Fatura Cartão Nubank vence hoje', 5, 9],
    ]);
    expect(r[0].body).toBe('Abril/2026: R$ 250,00 a pagar');
  });

  it('não agenda o que já passou', () => {
    expect(buildReminders([inv('2026-04-02')], now).map((x) => x.title)).toEqual(['Fatura Cartão Nubank vence hoje']);
    expect(buildReminders([inv('2026-03-20')], now)).toEqual([]);
  });

  it('ids estáveis e distintos por fatura', () => {
    const r = buildReminders([inv('2026-04-10'), inv('2026-05-10')], now);
    expect(r.map((x) => x.id)).toEqual([REMINDER_ID_BASE, REMINDER_ID_BASE + 1, REMINDER_ID_BASE + 2, REMINDER_ID_BASE + 3]);
  });

  it('vencimento no dia 1 vira o fim do mês anterior para o aviso de 2 dias', () => {
    const r = buildReminders([inv('2026-05-01')], now);
    expect([r[0].at.getMonth(), r[0].at.getDate()]).toEqual([3, 29]);
  });
});
