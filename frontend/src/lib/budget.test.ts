import { describe, expect, it } from 'vitest';
import { bucketLevel, checkPercents, splitGroups } from './budget';

describe('orçamento', () => {
  it('nível do uso do teto', () => {
    expect(bucketLevel(10)).toBe('ok');
    expect(bucketLevel(85)).toBe('warning');
    expect(bucketLevel(99.9)).toBe('warning');
    expect(bucketLevel(100)).toBe('over');
  });

  it('porcentagens precisam somar 100, inteiras e não negativas', () => {
    expect(checkPercents(50, 30, 20)).toEqual({ total: 100, valid: true });
    expect(checkPercents(60, 30, 20)).toEqual({ total: 110, valid: false });
    expect(checkPercents(110, -10, 0).valid).toBe(false);
    expect(checkPercents(33.5, 33.5, 33).valid).toBe(false);
  });

  it('separa categorias por grupo', () => {
    expect(splitGroups({ Alimentação: 'needs', Lazer: 'wants', Presentes: 'none', Transporte: 'needs' }))
      .toEqual({ needs: ['Alimentação', 'Transporte'], wants: ['Lazer'] });
  });
});
