import { IonButton, IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { EmBreve } from '../components/EmBreve';

/** Próxima leva da etapa 3. Até lá, aponta para a tela antiga (que já mostra status e pagamento). */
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
        <div className="ion-padding ion-text-center">
          <IonButton fill="outline" href="/invoices">Abrir faturas na versão antiga</IonButton>
        </div>
      </IonContent>
    </IonPage>
  );
}
