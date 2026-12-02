import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { useNotify } from '../lib/useNotify';
import { TransactionForm } from '../components/TransactionForm';

/** Lançamento rápido: o formulário fica aberto e limpo depois de salvar, para lançar vários seguidos. */
export default function Lancar() {
  const notify = useNotify();
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Novo lançamento</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <div className="page-narrow">
          <TransactionForm
            onSaved={(message) => notify(message)}
          />
        </div>
      </IonContent>
    </IonPage>
  );
}
