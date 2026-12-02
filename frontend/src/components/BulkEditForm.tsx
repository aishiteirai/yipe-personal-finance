import { useState } from 'react';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonItem, IonList, IonSelect, IonSelectOption, IonSpinner, IonText,
  IonTitle, IonToolbar,
} from '@ionic/react';
import { ApiError } from '../api/client';
import { useAccounts, useBulkUpdate, useCards, useCategories } from '../api/hooks';

const KEEP = '__manter__';

/** Muda a categoria e/ou a conta de vários lançamentos de uma vez (o que ficar em "Não alterar" fica igual). */
export function BulkEditForm({ ids, onDone }: { ids: number[]; onDone: (message?: string) => void }) {
  const categories = useCategories();
  const accounts = useAccounts();
  const cards = useCards();
  const bulk = useBulkUpdate();
  const [category, setCategory] = useState(KEEP);
  const [account, setAccount] = useState(KEEP);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (category === KEEP && account === KEEP) return setError('Escolha o que alterar.');
    try {
      const r = await bulk.mutateAsync({
        ids,
        category: category === KEEP ? undefined : category,
        account: account === KEEP ? undefined : account,
      });
      onDone(`${r.updated} lançamento(s) alterado(s)`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível alterar.');
    }
  }

  return (
    <>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Alterar {ids.length} lançamento(s)</IonTitle>
          <IonButtons slot="end"><IonButton onClick={() => onDone()}>Fechar</IonButton></IonButtons>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <form className="page-narrow" onSubmit={submit} noValidate>
          <IonList inset lines="full">
            <IonItem>
              <IonSelect data-testid="bulk-category" label="Categoria" labelPlacement="stacked" interface="action-sheet"
                         cancelText="Cancelar" value={category} onIonChange={(e) => setCategory(e.detail.value)}>
                <IonSelectOption value={KEEP}>Não alterar</IonSelectOption>
                {categories.data?.map((c) => <IonSelectOption key={c.name} value={c.name}>{c.name}</IonSelectOption>)}
              </IonSelect>
            </IonItem>
            <IonItem>
              <IonSelect data-testid="bulk-account" label="Conta ou cartão" labelPlacement="stacked" interface="action-sheet"
                         cancelText="Cancelar" value={account} onIonChange={(e) => setAccount(e.detail.value)}>
                <IonSelectOption value={KEEP}>Não alterar</IonSelectOption>
                {accounts.data?.map((a) => <IonSelectOption key={a.name} value={a.name}>{a.name}</IonSelectOption>)}
                {cards.data?.map((c) => <IonSelectOption key={c.name} value={c.name}>{c.name} (cartão)</IonSelectOption>)}
              </IonSelect>
            </IonItem>
          </IonList>
          {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
          <div className="ion-padding">
            <IonButton type="submit" expand="block" size="large" disabled={bulk.isPending}>
              {bulk.isPending ? <IonSpinner name="dots" /> : 'Aplicar'}
            </IonButton>
          </div>
        </form>
      </IonContent>
    </>
  );
}
