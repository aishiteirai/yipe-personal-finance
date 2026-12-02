import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { EmBreve } from '../components/EmBreve';

/** Orçamento, importação de extratos e configurações. */
export default function Mais() {
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Mais</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent fullscreen>
        <EmBreve tela="Mais" />
      </IonContent>
    </IonPage>
  );
}
