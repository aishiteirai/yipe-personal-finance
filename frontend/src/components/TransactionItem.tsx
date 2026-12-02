import { IonIcon, IonItem, IonLabel, IonNote } from '@ionic/react';
import { checkmarkCircle, ellipseOutline } from 'ionicons/icons';
import { formatMoney } from '../lib/money';
import { signedAmount, typeIcon, type Transaction } from '../lib/transactions';

/** @param selected definido = modo seleção (mostra marcador no lugar do ícone do tipo) */
export function TransactionItem({ t, onClick, selected }: { t: Transaction; onClick?: () => void; selected?: boolean }) {
  const amount = signedAmount(t);
  const details = [t.category ?? (t.type === 'DEBIT' || t.type === 'CREDIT' ? 'Sem categoria' : t.typeLabel), t.account]
    .filter(Boolean)
    .join(' · ');
  return (
    <IonItem button={!!onClick} detail={false} onClick={onClick} lines="inset">
      {selected === undefined ? (
        <div slot="start" className={`tx-icon tx-${t.type.toLowerCase()}`}>
          <IonIcon icon={typeIcon(t.type)} aria-hidden="true" />
        </div>
      ) : (
        <div slot="start" className={`tx-icon ${selected ? 'tx-selected' : ''}`} role="checkbox"
             aria-checked={selected ? 'true' : 'false'} aria-label={`Selecionar ${t.description}`}>
          <IonIcon icon={selected ? checkmarkCircle : ellipseOutline} aria-hidden="true" />
        </div>
      )}
      <IonLabel>
        <h3 className="tx-desc">{t.description}</h3>
        <p className="tx-details">
          {details}
          {t.installment !== 'Única' && t.installment !== 'Recorrente' && <span className="tx-badge">{t.installment}</span>}
        </p>
      </IonLabel>
      <IonNote slot="end" className={`tx-amount ${amount.positive ? 'money-positive' : ''}`}>
        {amount.positive ? '+' : '−'}{formatMoney(amount.text)}
      </IonNote>
    </IonItem>
  );
}
