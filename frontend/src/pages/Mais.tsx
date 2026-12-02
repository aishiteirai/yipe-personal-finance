import {
  IonContent, IonHeader, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonPage, IonTitle, IonToolbar,
} from '@ionic/react';
import { barChartOutline, cloudUploadOutline, downloadOutline, logOutOutline, openOutline, settingsOutline } from 'ionicons/icons';
import { downloadFile } from '../api/client';
import { useNotify } from '../lib/useNotify';
import { useAuth } from '../auth/AuthProvider';

export default function Mais() {
  const { logout } = useAuth();
  const notify = useNotify();

  async function backup() {
    try {
      await downloadFile('/export', 'yipe_backup.csv');
    } catch {
      notify('Não foi possível baixar o backup.', 'error');
    }
  }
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
            <IonItem routerLink="/orcamento" detail>
              <IonIcon icon={barChartOutline} slot="start" aria-hidden="true" />
              <IonLabel>Orçamento</IonLabel>
            </IonItem>
            <IonItem routerLink="/importar" detail>
              <IonIcon icon={cloudUploadOutline} slot="start" aria-hidden="true" />
              <IonLabel>Importar extrato do banco</IonLabel>
            </IonItem>
            <IonItem routerLink="/configuracoes" detail>
              <IonIcon icon={settingsOutline} slot="start" aria-hidden="true" />
              <IonLabel>Contas, cartões e categorias</IonLabel>
            </IonItem>
          </IonList>
          <IonList inset>
            <IonListHeader><IonLabel>Outros</IonLabel></IonListHeader>
            <IonItem button detail={false} onClick={backup}>
              <IonIcon icon={downloadOutline} slot="start" aria-hidden="true" />
              <IonLabel>
                Baixar backup (CSV)
                <p>Todos os lançamentos; restaure pela versão antiga, se precisar</p>
              </IonLabel>
            </IonItem>
            <IonItem href="/dashboard" detail>
              <IonIcon icon={openOutline} slot="start" aria-hidden="true" />
              <IonLabel>Versão antiga completa</IonLabel>
            </IonItem>
          </IonList>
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
