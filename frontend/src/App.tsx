import { IonApp, IonIcon, IonLabel, IonRouterOutlet, IonTabBar, IonTabButton, IonTabs } from '@ionic/react';
import { IonReactRouter } from '@ionic/react-router';
import { add, cardOutline, ellipsisHorizontal, homeOutline, listOutline } from 'ionicons/icons';
import { Navigate, Route, Routes } from 'react-router-dom';
import Inicio from './pages/Inicio';
import Extrato from './pages/Extrato';
import Lancar from './pages/Lancar';
import Faturas from './pages/Faturas';
import Mais from './pages/Mais';
import Login from './pages/Login';
import Servidor from './pages/Servidor';
import Importar from './pages/Importar';
import Orcamento from './pages/Orcamento';
import Configuracoes from './pages/Configuracoes';
import Relatorios from './pages/Relatorios';
import { AuthProvider, useAuth } from './auth/AuthProvider';
import { useEffect } from 'react';
import { useIonRouter } from '@ionic/react';
import { SHARED_FILE_EVENT, watchSharedFiles } from './lib/native';

/** O build é servido em /app (ver vite.config.ts e SpaController no backend). */
const BASENAME = import.meta.env.BASE_URL.replace(/\/$/, '');

export default function App() {
  return (
    <IonApp>
      <AuthProvider>
        <AuthGate />
      </AuthProvider>
    </IonApp>
  );
}

function AuthGate() {
  const { loggedIn, needsServer } = useAuth();
  if (needsServer) return <Servidor />;
  return loggedIn ? <Tabs /> : <Login />;
}

/** Navegação principal: abas no rodapé, pensadas para o polegar. */
function Tabs() {
  return (
    <IonReactRouter basename={BASENAME}>
      <SharedFileWatcher />
        <IonTabs>
          <IonRouterOutlet>
            <Routes>
              <Route path="/inicio" element={<Inicio />} />
              <Route path="/extrato" element={<Extrato />} />
              <Route path="/lancar" element={<Lancar />} />
              <Route path="/faturas" element={<Faturas />} />
              <Route path="/mais" element={<Mais />} />
              <Route path="/importar" element={<Importar />} />
              <Route path="/orcamento" element={<Orcamento />} />
              <Route path="/configuracoes" element={<Configuracoes />} />
              <Route path="/relatorios" element={<Relatorios />} />
              <Route path="*" element={<Navigate to="/inicio" replace />} />
            </Routes>
          </IonRouterOutlet>
          <IonTabBar slot="bottom">
            <IonTabButton tab="inicio" href="/inicio">
              <IonIcon aria-hidden="true" icon={homeOutline} />
              <IonLabel>Início</IonLabel>
            </IonTabButton>
            <IonTabButton tab="extrato" href="/extrato">
              <IonIcon aria-hidden="true" icon={listOutline} />
              <IonLabel>Extrato</IonLabel>
            </IonTabButton>
            <IonTabButton tab="lancar" href="/lancar" className="tab-add">
              <IonIcon aria-hidden="true" icon={add} />
              <IonLabel>Lançar</IonLabel>
            </IonTabButton>
            <IonTabButton tab="faturas" href="/faturas">
              <IonIcon aria-hidden="true" icon={cardOutline} />
              <IonLabel>Faturas</IonLabel>
            </IonTabButton>
            <IonTabButton tab="mais" href="/mais">
              <IonIcon aria-hidden="true" icon={ellipsisHorizontal} />
              <IonLabel>Mais</IonLabel>
            </IonTabButton>
          </IonTabBar>
        </IonTabs>
    </IonReactRouter>
  );
}

/** App Android: extrato compartilhado com o YIPE abre direto a importação com o arquivo escolhido. */
function SharedFileWatcher() {
  const router = useIonRouter();
  useEffect(() => {
    let stop: (() => void) | undefined;
    void watchSharedFiles(() => {
      router.push('/importar', 'forward');
      window.dispatchEvent(new Event(SHARED_FILE_EVENT));
    }).then((s) => { stop = s; });
    return () => stop?.();
  }, [router]);
  return null;
}
