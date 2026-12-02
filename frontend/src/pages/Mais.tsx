import { useRef, useState } from 'react';
import {
  IonContent, IonHeader, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonPage, IonTitle, IonToggle, IonToolbar,
  useIonAlert,
} from '@ionic/react';
import {
  barChartOutline, cloudDownloadOutline, cloudUploadOutline, logOutOutline, notificationsOutline, pieChartOutline,
  refreshCircleOutline, serverOutline, settingsOutline,
} from 'ionicons/icons';
import { ApiError, downloadFile } from '../api/client';
import { useRestoreBackup, useUpcomingInvoices } from '../api/hooks';
import { useAuth } from '../auth/AuthProvider';
import { remindersEnabled, setRemindersEnabled, syncInvoiceReminders } from '../lib/native';
import { isNativeApp } from '../lib/server';
import { useNotify } from '../lib/useNotify';

export default function Mais() {
  const { logout, server, resetServer } = useAuth();
  const native = isNativeApp();
  const notify = useNotify();
  const [alert] = useIonAlert();
  const upcoming = useUpcomingInvoices();
  const restore = useRestoreBackup();
  const restoreInput = useRef<HTMLInputElement>(null);
  const [reminders, setReminders] = useState(remindersEnabled);

  function toggleReminders(on: boolean) {
    setReminders(on);
    setRemindersEnabled(on);
    void syncInvoiceReminders(upcoming.data ?? []);
  }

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

  async function onRestoreFile(file: File | undefined) {
    if (!file) return;
    try {
      const r = await restore.mutateAsync(file);
      alert({
        header: 'Backup restaurado',
        message: `${r.imported} lançamento(s) restaurado(s)`
          + (r.skipped ? `, ${r.skipped} já existiam` : '')
          + (r.errors ? `, ${r.errors} linha(s) ignorada(s) por erro` : '') + '.',
        buttons: ['OK'],
      });
    } catch (err) {
      notify(err instanceof ApiError ? err.message : 'Não foi possível restaurar o backup.', 'error');
    } finally {
      if (restoreInput.current) restoreInput.current.value = '';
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
            <IonItem routerLink="/relatorios" detail>
              <IonIcon icon={pieChartOutline} slot="start" aria-hidden="true" />
              <IonLabel>Relatórios</IonLabel>
            </IonItem>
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
            <IonListHeader><IonLabel>Backup</IonLabel></IonListHeader>
            <IonItem button detail={false} onClick={backup}>
              <IonIcon icon={cloudDownloadOutline} slot="start" aria-hidden="true" />
              <IonLabel>
                Baixar backup (CSV)
                <p>Todos os lançamentos</p>
              </IonLabel>
            </IonItem>
            <IonItem button detail={false} onClick={() => restoreInput.current?.click()} disabled={restore.isPending}>
              <IonIcon icon={refreshCircleOutline} slot="start" aria-hidden="true" />
              <IonLabel>
                Restaurar backup (CSV)
                <p>O que já existe é ignorado: restaurar duas vezes não duplica</p>
              </IonLabel>
            </IonItem>
          </IonList>
          <input ref={restoreInput} type="file" accept=".csv,text/csv" hidden aria-label="Arquivo de backup"
                 onChange={(e) => onRestoreFile(e.target.files?.[0])} />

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
