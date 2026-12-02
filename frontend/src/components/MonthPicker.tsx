import { IonButton, IonIcon } from '@ionic/react';
import { chevronBack, chevronForward } from 'ionicons/icons';
import { addMonths, monthLabel, type YearMonth } from '../lib/dates';

export function MonthPicker({ value, onChange }: { value: YearMonth; onChange: (ym: YearMonth) => void }) {
  return (
    <div className="month-picker">
      <IonButton fill="clear" size="small" aria-label="Mês anterior" onClick={() => onChange(addMonths(value, -1))}>
        <IonIcon slot="icon-only" icon={chevronBack} />
      </IonButton>
      <span className="month-picker-label" aria-live="polite">{monthLabel(value)}</span>
      <IonButton fill="clear" size="small" aria-label="Próximo mês" onClick={() => onChange(addMonths(value, 1))}>
        <IonIcon slot="icon-only" icon={chevronForward} />
      </IonButton>
    </div>
  );
}
