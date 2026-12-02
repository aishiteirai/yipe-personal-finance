import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { EmBreve } from '../components/EmBreve';

/** Dashboard com saldo, gastos do dia e do mês. */
export default function Inicio() {
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Início</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent fullscreen>
        <EmBreve tela="Início" />
      </IonContent>
    </IonPage>
  );
}
