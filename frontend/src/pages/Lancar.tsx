import { IonContent, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { EmBreve } from '../components/EmBreve';

/** Formulário rápido em folha que sobe de baixo. */
export default function Lancar() {
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Novo lançamento</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent fullscreen>
        <EmBreve tela="Novo lançamento" />
      </IonContent>
    </IonPage>
  );
}
