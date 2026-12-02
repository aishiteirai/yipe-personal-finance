import { useEffect, useState } from 'react';
import { IonButton, IonInput, IonItem, IonList, IonListHeader, IonLabel, IonSelect, IonSelectOption, IonSpinner, IonText } from '@ionic/react';
import { ApiError } from '../api/client';
import { useAccounts, useCards, useInstallments, useRestructureInstallments } from '../api/hooks';
import { formatMoney, parseMoneyInput, toInputValue } from '../lib/money';
import type { Transaction } from '../lib/transactions';

/** É uma parcela "k/n"? */
export function isInstallment(t: Pick<Transaction, 'installment'>): boolean {
  return /^\d+\/\d+$/.test(t.installment);
}

/**
 * Refaz as parcelas de uma compra (vindo da tela antiga "Reestruturar parcelas"): dia, quantidade, valor de cada
 * parcela e conta/cartão. As parcelas recomeçam no mês da primeira.
 */
export function InstallmentsEditor({ transaction, onDone }: { transaction: Transaction; onDone: (message: string) => void }) {
  const group = useInstallments(transaction.id, true);
  const accounts = useAccounts();
  const cards = useCards();
  const restructure = useRestructureInstallments();
  const total = Number(transaction.installment.split('/')[1]);
  const [day, setDay] = useState(transaction.date.slice(8, 10).replace(/^0/, ''));
  const [count, setCount] = useState(String(total));
  const [amount, setAmount] = useState(toInputValue(transaction.amount));
  const [account, setAccount] = useState(transaction.account);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => setError(null), [day, count, amount, account]);

  async function submit() {
    const d = Number(day);
    const n = Number(count);
    const value = parseMoneyInput(amount);
    if (!Number.isInteger(d) || d < 1 || d > 31) return setError('Dia entre 1 e 31.');
    if (!Number.isInteger(n) || n < 1 || n > 120) return setError('Quantidade entre 1 e 120.');
    if (!value) return setError('Informe o valor de cada parcela.');
    try {
      const created = await restructure.mutateAsync({ id: transaction.id, body: { day: d, count: n, amount: value, account } });
      onDone(`Parcelas refeitas: ${created.length}x de ${formatMoney(value)}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível ajustar as parcelas.');
    }
  }

  return (
    <section aria-label="Ajustar parcelas">
      <IonList inset lines="full">
        <IonListHeader><IonLabel>Ajustar parcelas</IonLabel></IonListHeader>
        <IonItem lines="none">
          <IonLabel className="ion-text-wrap muted">
            {group.data
              ? `${group.data.length} parcela(s) desta compra, de ${group.data[0]?.date.split('-').reverse().join('/')} em diante. `
              : 'Carregando parcelas… '}
            Ajustar apaga as parcelas atuais e cria as novas a partir do mês da primeira.
          </IonLabel>
        </IonItem>
        <IonItem>
          <IonInput label="Dia de cada parcela" aria-label="Dia de cada parcela" labelPlacement="stacked" type="number"
                    inputmode="numeric" value={day} onIonInput={(e) => setDay(e.detail.value ?? '')} />
        </IonItem>
        <IonItem>
          <IonInput label="Quantidade de parcelas" aria-label="Quantidade de parcelas" labelPlacement="stacked" type="number"
                    inputmode="numeric" value={count} onIonInput={(e) => setCount(e.detail.value ?? '')} />
        </IonItem>
        <IonItem>
          <IonInput label="Valor de cada parcela" aria-label="Valor de cada parcela" labelPlacement="stacked"
                    inputmode="decimal" value={amount} onIonInput={(e) => setAmount(e.detail.value ?? '')} />
        </IonItem>
        <IonItem>
          <IonSelect data-testid="installments-account" label="Conta ou cartão" labelPlacement="stacked"
                     interface="action-sheet" cancelText="Cancelar" value={account}
                     onIonChange={(e) => setAccount(e.detail.value)}>
            {cards.data?.map((c) => <IonSelectOption key={c.name} value={c.name}>{c.name}</IonSelectOption>)}
            {accounts.data?.map((a) => <IonSelectOption key={a.name} value={a.name}>{a.name}</IonSelectOption>)}
          </IonSelect>
        </IonItem>
      </IonList>
      {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
      <div className="ion-padding-horizontal">
        <IonButton expand="block" fill="outline" onClick={submit} disabled={restructure.isPending}>
          {restructure.isPending ? <IonSpinner name="dots" /> : 'Refazer parcelas'}
        </IonButton>
      </div>
    </section>
  );
}
