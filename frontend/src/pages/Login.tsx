import { useState } from 'react';
import { IonButton, IonContent, IonIcon, IonInput, IonItem, IonList, IonPage, IonSpinner, IonText } from '@ionic/react';
import { flash } from 'ionicons/icons';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthProvider';
import { isNativeApp } from '../lib/server';

export default function Login() {
  const { login, server, resetServer } = useAuth();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!username || !password) {
      setError('Informe usuário e senha.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await login(username.trim(), password);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível entrar.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <IonPage>
      <IonContent className="ion-padding">
        <div className="login-wrap">
          <div className="login-brand">
            <IonIcon icon={flash} aria-hidden="true" />
            <h1>YIPE</h1>
            <p>Controle Financeiro</p>
          </div>
          <form onSubmit={submit} noValidate>
            <IonList inset lines="full">
              <IonItem>
                <IonInput label="Usuário" aria-label="Usuário" labelPlacement="stacked" autocomplete="username" autocapitalize="off"
                          value={username} onIonInput={(e) => setUsername(e.detail.value ?? '')} />
              </IonItem>
              <IonItem>
                <IonInput label="Senha" aria-label="Senha" labelPlacement="stacked" type="password" autocomplete="current-password"
                          value={password} onIonInput={(e) => setPassword(e.detail.value ?? '')}>
                </IonInput>
              </IonItem>
            </IonList>
            {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
            <div className="ion-padding-horizontal">
              <IonButton type="submit" expand="block" size="large" disabled={busy}>
                {busy ? <IonSpinner name="dots" /> : 'Entrar'}
              </IonButton>
            </div>
          </form>
          {isNativeApp() && server && (
            <p className="muted ion-text-center">
              Servidor: {new URL(server).host} ·{' '}
              <button type="button" className="link-button" onClick={() => resetServer()}>trocar</button>
            </p>
          )}
        </div>
      </IonContent>
    </IonPage>
  );
}
