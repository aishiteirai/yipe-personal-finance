import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { EmBreve } from '../components/EmBreve';

/** Lançamentos agrupados por dia, busca e filtros. */
export default function Extrato() {
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Extrato</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent fullscreen>
        <EmBreve tela="Extrato" />
      </IonContent>
    </IonPage>
  );
}
