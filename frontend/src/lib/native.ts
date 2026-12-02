/**
 * Recursos do app Android (Capacitor). No navegador nada disto roda: cada função checa isNativeApp().
 */
import { registerPlugin } from '@capacitor/core';
import { LocalNotifications } from '@capacitor/local-notifications';
import { buildReminders, REMINDER_ID_BASE, type UpcomingInvoice } from './reminders';
import { isNativeApp } from './server';

// ---------------- Compartilhar → YIPE ----------------

interface SharedFile {
  name: string;
  mimeType: string | null;
  base64: string;
}

interface ShareTargetPlugin {
  getSharedFile(): Promise<{ file?: SharedFile }>;
  addListener(event: 'sharedFile', handler: () => void): Promise<{ remove: () => Promise<void> }>;
}

/** Plugin próprio do app (mobile/android/.../ShareTargetPlugin.java). */
const ShareTarget = registerPlugin<ShareTargetPlugin>('ShareTarget');

/** Avisa a tela de importação (se já estiver aberta) que chegou um arquivo. */
export const SHARED_FILE_EVENT = 'yipe:shared-file';

/** Arquivo compartilhado aguardando a tela de importação. */
let pendingImport: File | null = null;

export function takePendingImport(): File | null {
  const file = pendingImport;
  pendingImport = null;
  return file;
}

function toFile(shared: SharedFile): File {
  const bytes = Uint8Array.from(atob(shared.base64), (c) => c.charCodeAt(0));
  return new File([bytes], shared.name, { type: shared.mimeType ?? 'application/octet-stream' });
}

/**
 * Busca um arquivo compartilhado com o app (na abertura e sempre que chegar outro). Quando houver,
 * guarda para a tela de importação e chama onFile (que navega até ela).
 */
export async function watchSharedFiles(onFile: () => void): Promise<() => void> {
  if (!isNativeApp()) return () => undefined;
  const check = async () => {
    try {
      const { file } = await ShareTarget.getSharedFile();
      if (file) {
        pendingImport = toFile(file);
        onFile();
      }
    } catch {
      /* plugin indisponível (versão antiga do app) */
    }
  };
  await check();
  const handle = await ShareTarget.addListener('sharedFile', check).catch(() => null);
  return () => void handle?.remove();
}

// ---------------- Avisos de vencimento ----------------

const REMINDERS_KEY = 'yipe.invoiceReminders';

export function remindersEnabled(): boolean {
  try {
    return localStorage.getItem(REMINDERS_KEY) !== 'off';
  } catch {
    return true;
  }
}

export function setRemindersEnabled(on: boolean): void {
  try {
    localStorage.setItem(REMINDERS_KEY, on ? 'on' : 'off');
  } catch {
    /* ignora */
  }
}

/** Reagenda os avisos de vencimento (cancela os antigos do YIPE e agenda os atuais). */
export async function syncInvoiceReminders(invoices: UpcomingInvoice[]): Promise<void> {
  if (!isNativeApp()) return;
  try {
    const pending = await LocalNotifications.getPending();
    const ours = pending.notifications.filter((n) => n.id >= REMINDER_ID_BASE && n.id < REMINDER_ID_BASE + 1000);
    if (ours.length) await LocalNotifications.cancel({ notifications: ours.map((n) => ({ id: n.id })) });
    if (!remindersEnabled()) return;

    const reminders = buildReminders(invoices);
    if (!reminders.length) return;
    let { display } = await LocalNotifications.checkPermissions();
    if (display === 'prompt' || display === 'prompt-with-rationale') {
      ({ display } = await LocalNotifications.requestPermissions());
    }
    if (display !== 'granted') return;
    await LocalNotifications.schedule({
      notifications: reminders.map((r) => ({
        id: r.id, title: r.title, body: r.body, schedule: { at: r.at, allowWhileIdle: true },
      })),
    });
  } catch {
    /* sem permissão ou plugin indisponível: segue sem avisos */
  }
}
