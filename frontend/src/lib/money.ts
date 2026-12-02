/** Dinheiro: a API envia/recebe strings decimais ("1234.56"); a interface mostra "R$ 1.234,56". */

const BRL = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

/** "1234.56" → "R$ 1.234,56" */
export function formatMoney(amount: string | number): string {
  return BRL.format(Number(amount)).replace(/ /g, ' ');
}

/**
 * Lê o que a pessoa digitou no campo de valor e devolve a string decimal da API, ou null se inválido.
 * Aceita "12", "12,5", "12,50", "1.234,56", "1234.56", "R$ 9,90".
 */
export function parseMoneyInput(raw: string): string | null {
  let s = raw.replace(/R\$/gi, '').replace(/\s/g, '').trim();
  if (!s) return null;
  const lastComma = s.lastIndexOf(',');
  const lastDot = s.lastIndexOf('.');
  if (lastComma >= 0 && lastDot >= 0) {
    s = lastComma > lastDot ? s.replace(/\./g, '').replace(',', '.') : s.replace(/,/g, '');
  } else if (lastComma >= 0) {
    s = s.replace(',', '.');
  } else if (lastDot >= 0 && /^\d{1,3}(\.\d{3})+$/.test(s)) {
    s = s.replace(/\./g, ''); // "1.234" = mil duzentos e trinta e quatro
  }
  if (!/^\d+(\.\d{1,2})?$/.test(s)) return null;
  const value = Number(s);
  if (!(value > 0)) return null;
  return value.toFixed(2);
}

/** "1234.50" → "1.234,50" (para preencher o campo ao editar). */
export function toInputValue(amount: string): string {
  return Number(amount).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
