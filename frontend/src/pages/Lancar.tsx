import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar, useIonToast } from '@ionic/react';
import { checkmarkCircle } from 'ionicons/icons';
import { TransactionForm } from '../components/TransactionForm';

/** Lançamento rápido: o formulário fica aberto e limpo depois de salvar, para lançar vários seguidos. */
export default function Lancar() {
  const [toast] = useIonToast();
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
            onSaved={(message) => toast({ message, duration: 1800, position: 'top', icon: checkmarkCircle, color: 'success' })}
          />
        </div>
      </IonContent>
    </IonPage>
  );
}
