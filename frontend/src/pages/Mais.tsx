import {
  IonContent, IonHeader, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonPage, IonTitle, IonToggle, IonToolbar,
} from '@ionic/react';
import { barChartOutline, cloudUploadOutline, downloadOutline, logOutOutline, notificationsOutline, openOutline, serverOutline, settingsOutline } from 'ionicons/icons';
import { isNativeApp } from '../lib/server';
import { remindersEnabled, setRemindersEnabled, syncInvoiceReminders } from '../lib/native';
import { useUpcomingInvoices } from '../api/hooks';
import { useState } from 'react';
import { downloadFile } from '../api/client';
import { useNotify } from '../lib/useNotify';
import { useAuth } from '../auth/AuthProvider';

export default function Mais() {
  const { logout, server, resetServer } = useAuth();
  const native = isNativeApp();
  /** Telas antigas ficam no servidor; no app (que roda de dentro do APK) o caminho precisa do endereço dele. */
  const legacy = (path: string) => (native ? `${server}${path}` : path);
  const upcoming = useUpcomingInvoices();
  const [reminders, setReminders] = useState(remindersEnabled);

  function toggleReminders(on: boolean) {
    setReminders(on);
    setRemindersEnabled(on);
    void syncInvoiceReminders(upcoming.data ?? []);
  }
  const notify = useNotify();

  async function backup() {
    if (native) {
      notify('No app ainda não dá para salvar arquivos: baixe o backup pelo navegador, em /app.', 'info');
      return;
    }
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
            <IonItem href={legacy('/dashboard')} detail>
              <IonIcon icon={openOutline} slot="start" aria-hidden="true" />
              <IonLabel>Versão antiga completa</IonLabel>
            </IonItem>
          </IonList>
          {native && (
            <IonList inset>
              <IonItem>
                <IonIcon icon={notificationsOutline} slot="start" aria-hidden="true" />
                <IonToggle checked={reminders} onIonChange={(e) => toggleReminders(e.detail.checked)}>
                  Avisos de vencimento de fatura
                </IonToggle>
              </IonItem>
              <IonItem button detail={false} onClick={() => resetServer()}>
                <IonIcon icon={serverOutline} slot="start" aria-hidden="true" />
                <IonLabel>
                  Trocar servidor
                  <p>{server ? new URL(server).host : ''}</p>
                </IonLabel>
              </IonItem>
            </IonList>
          )}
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
