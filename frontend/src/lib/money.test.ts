import { describe, expect, it } from 'vitest';
import { formatMoney, parseMoneyInput, toInputValue } from './money';

describe('parseMoneyInput', () => {
  it.each([
    ['12', '12.00'],
    ['12,5', '12.50'],
    ['12,50', '12.50'],
    ['1.234,56', '1234.56'],
    ['1234.56', '1234.56'],
    ['1.234', '1234.00'],
    ['R$ 9,90', '9.90'],
    [' 0,01 ', '0.01'],
  ])('%s → %s', (raw, expected) => {
    expect(parseMoneyInput(raw)).toBe(expected);
  });

  it.each(['', '0', '0,00', '-5', 'abc', '1,234,5', '12,345'])('rejeita "%s"', (raw) => {
    expect(parseMoneyInput(raw)).toBeNull();
  });
});

describe('formatação', () => {
  it('formata em reais', () => {
    expect(formatMoney('1234.5')).toBe('R$ 1.234,50');
    expect(formatMoney(0)).toBe('R$ 0,00');
  });
  it('prepara valor para edição', () => {
    expect(toInputValue('1234.50')).toBe('1.234,50');
  });
});
