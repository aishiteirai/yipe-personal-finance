/** Preferências locais do aparelho (última conta/categoria por tipo), para lançar mais rápido. */
const KEY = 'yipe.lastChoices';

interface Choices {
  [type: string]: { account?: string; category?: string };
}

function load(): Choices {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? '{}') as Choices;
  } catch {
    return {};
  }
}

export function lastChoice(type: string): { account?: string; category?: string } {
  return load()[type] ?? {};
}

export function rememberChoice(type: string, account: string, category: string | null): void {
  try {
    const all = load();
    all[type] = { account, category: category ?? undefined };
    localStorage.setItem(KEY, JSON.stringify(all));
  } catch {
    /* sem armazenamento: só não lembra */
  }
}
