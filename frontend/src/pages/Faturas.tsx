import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { EmBreve } from '../components/EmBreve';

/** Faturas por cartão, status e pagamento. */
export default function Faturas() {
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Faturas</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent fullscreen>
        <EmBreve tela="Faturas" />
      </IonContent>
    </IonPage>
  );
}
