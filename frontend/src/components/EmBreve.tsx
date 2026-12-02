import { IonIcon, IonText } from '@ionic/react';
import { constructOutline } from 'ionicons/icons';

/** Placeholder das telas que ainda serão migradas do Thymeleaf para o novo frontend. */
export function EmBreve({ tela }: { tela: string }) {
  return (
    <div className="ion-padding ion-text-center" style={{ marginTop: '20vh' }}>
      <IonIcon icon={constructOutline} style={{ fontSize: 48, color: 'var(--yipe-text-secondary)' }} />
      <h2>{tela}</h2>
      <IonText color="medium">
        <p>Esta tela está sendo redesenhada para o celular.</p>
      </IonText>
    </div>
  );
}
