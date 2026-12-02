import type { Schemas } from '../api/client';
import { formatMoney } from './money';

export type UpcomingInvoice = Schemas['UpcomingInvoice'];

export interface Reminder {
  id: number;
  title: string;
  body: string;
  at: Date;
}

/** Faixa de ids das notificações do YIPE (para cancelar só as nossas ao reagendar). */
export const REMINDER_ID_BASE = 7_000;
const HOUR = 9; // avisos às 9h

function atNine(iso: string, daysBefore: number): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d - daysBefore, HOUR, 0, 0);
}

/**
 * Avisos de vencimento: 2 dias antes e no dia, às 9h, para cada fatura com valor a pagar.
 * Só agenda o que ainda está no futuro. Ids estáveis por (posição, tipo) para reagendar sem duplicar.
 */
export function buildReminders(invoices: UpcomingInvoice[], now: Date = new Date()): Reminder[] {
  const reminders: Reminder[] = [];
  invoices.slice(0, 40).forEach((inv, i) => {
    const value = formatMoney(inv.remaining);
    const candidates: Reminder[] = [
      {
        id: REMINDER_ID_BASE + i * 2,
        title: `Fatura ${inv.card} vence em 2 dias`,
        body: `${inv.label}: ${value} a pagar`,
        at: atNine(inv.dueDate, 2),
      },
      {
        id: REMINDER_ID_BASE + i * 2 + 1,
        title: `Fatura ${inv.card} vence hoje`,
        body: `${inv.label}: ${value} a pagar`,
        at: atNine(inv.dueDate, 0),
      },
    ];
    reminders.push(...candidates.filter((r) => r.at.getTime() > now.getTime()));
  });
  return reminders;
}
