import { IonContent, IonHeader, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonNote, IonPage, IonTitle, IonToolbar } from '@ionic/react';
import { barChartOutline, cloudUploadOutline, logOutOutline, openOutline, settingsOutline } from 'ionicons/icons';
import { useAuth } from '../auth/AuthProvider';

/** Telas ainda não migradas abrem a versão antiga (completa), no mesmo servidor. */
const LEGACY = [
  { href: '/budget', label: 'Orçamento', icon: barChartOutline },
  { href: '/import-export', label: 'Importar extrato / backup', icon: cloudUploadOutline },
  { href: '/settings', label: 'Contas, cartões e categorias', icon: settingsOutline },
  { href: '/dashboard', label: 'Versão antiga completa', icon: openOutline },
];

export default function Mais() {
  const { logout } = useAuth();
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Mais</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <div className="page-narrow">
          <IonList inset>
            <IonListHeader>
              <IonLabel>Ainda na versão antiga</IonLabel>
            </IonListHeader>
            {LEGACY.map((l) => (
              <IonItem key={l.href} href={l.href} detail>
                <IonIcon icon={l.icon} slot="start" aria-hidden="true" />
                <IonLabel>{l.label}</IonLabel>
              </IonItem>
            ))}
          </IonList>
          <IonNote className="ion-padding-horizontal muted" style={{ display: 'block' }}>
            A versão antiga pede o login dela na primeira vez. Essas telas serão migradas nas próximas atualizações.
          </IonNote>
          <IonList inset>
            <IonItem button detail={false} onClick={() => logout()}>
              <IonIcon icon={logOutOutline} slot="start" color="danger" aria-hidden="true" />
              <IonLabel color="danger">Sair deste aparelho</IonLabel>
            </IonItem>
          </IonList>
        </div>
      </IonContent>
    </IonPage>
  );
}
