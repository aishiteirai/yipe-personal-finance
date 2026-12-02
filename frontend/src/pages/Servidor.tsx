import { useState } from 'react';
import { IonButton, IonContent, IonIcon, IonInput, IonItem, IonList, IonPage, IonSpinner, IonText } from '@ionic/react';
import { flash } from 'ionicons/icons';
import { useAuth } from '../auth/AuthProvider';
import { checkServer, normalizeServerUrl } from '../lib/server';

const MESSAGES = {
  unreachable: 'Não foi possível conectar. O PC está ligado com o YIPE rodando, e o Tailscale está ativo no celular?',
  'not-yipe': 'Esse endereço respondeu, mas não como o YIPE atualizado. Atualize o YIPE no PC (git pull e make run).',
} as const;

/** App Android: primeira tela, para escolher o servidor YIPE (o PC, via Tailscale). */
export default function Servidor() {
  const { setServer } = useAuth();
  const [url, setUrl] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const base = normalizeServerUrl(url);
    if (!base) return setError('Digite o endereço do servidor.');
    setBusy(true);
    setError(null);
    const result = await checkServer(base);
    setBusy(false);
    if (result === 'ok') setServer(base);
    else setError(MESSAGES[result]);
  }

  return (
    <IonPage>
      <IonContent className="ion-padding">
        <div className="login-wrap">
          <div className="login-brand">
            <IonIcon icon={flash} aria-hidden="true" />
            <h1>YIPE</h1>
            <p>Conectar ao servidor</p>
          </div>
          <form onSubmit={submit} noValidate>
            <IonList inset lines="full">
              <IonItem>
                <IonInput label="Endereço do servidor" aria-label="Endereço do servidor" labelPlacement="stacked"
                          inputmode="url" autocapitalize="off" placeholder="meu-pc.tail1234.ts.net"
                          value={url} onIonInput={(e) => setUrl(e.detail.value ?? '')} />
              </IonItem>
            </IonList>
            {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
            <div className="ion-padding-horizontal">
              <IonButton type="submit" expand="block" size="large" disabled={busy}>
                {busy ? <IonSpinner name="dots" /> : 'Conectar'}
              </IonButton>
            </div>
            <p className="muted ion-padding">
              Use o endereço do PC onde o YIPE está rodando. Com o Tailscale: o endereço mostrado pelo
              <code> tailscale serve --bg 8080</code> (ex.: meu-pc.tail1234.ts.net) ou <code>100.x.y.z:8080</code>.
            </p>
          </form>
        </div>
      </IonContent>
    </IonPage>
  );
}
