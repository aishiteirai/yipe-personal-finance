/** Regras de exibição do orçamento 50/30/20. */

export type BucketLevel = 'ok' | 'warning' | 'over';

/** Até 85% do teto: ok; de 85% a 100%: atenção; acima: estourou. */
export function bucketLevel(usedPercent: number): BucketLevel {
  if (usedPercent >= 100) return 'over';
  if (usedPercent >= 85) return 'warning';
  return 'ok';
}

export type Group = 'needs' | 'wants' | 'none';

export interface PercentCheck {
  total: number;
  valid: boolean;
}

export function checkPercents(needs: number, wants: number, invest: number): PercentCheck {
  const values = [needs, wants, invest];
  const total = values.reduce((a, b) => a + (Number.isFinite(b) ? b : 0), 0);
  return { total, valid: values.every((v) => Number.isInteger(v) && v >= 0 && v <= 100) && total === 100 };
}

/** Divide as categorias em necessidades/desejos a partir do mapa categoria → grupo. */
export function splitGroups(groups: Record<string, Group>): { needs: string[]; wants: string[] } {
  const entries = Object.entries(groups);
  return {
    needs: entries.filter(([, g]) => g === 'needs').map(([c]) => c),
    wants: entries.filter(([, g]) => g === 'wants').map(([c]) => c),
  };
}
