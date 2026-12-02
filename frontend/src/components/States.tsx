import { IonButton, IonIcon, IonSkeletonText } from '@ionic/react';
import { cloudOfflineOutline, fileTrayOutline } from 'ionicons/icons';
import { ApiError } from '../api/client';

export function LoadingList({ rows = 6 }: { rows?: number }) {
  return (
    <div className="ion-padding" aria-busy="true" aria-label="Carregando">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="skeleton-row">
          <IonSkeletonText animated style={{ width: 36, height: 36, borderRadius: 18 }} />
          <div style={{ flex: 1 }}>
            <IonSkeletonText animated style={{ width: '60%' }} />
            <IonSkeletonText animated style={{ width: '35%' }} />
          </div>
          <IonSkeletonText animated style={{ width: 70 }} />
        </div>
      ))}
    </div>
  );
}

export function ErrorState({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const message = error instanceof ApiError ? error.message : 'Algo deu errado.';
  return (
    <div className="state" role="alert">
      <IonIcon icon={cloudOfflineOutline} />
      <p>{message}</p>
      {onRetry && <IonButton fill="outline" size="small" onClick={onRetry}>Tentar de novo</IonButton>}
    </div>
  );
}

export function EmptyState({ title, hint }: { title: string; hint?: string }) {
  return (
    <div className="state">
      <IonIcon icon={fileTrayOutline} />
      <p>{title}</p>
      {hint && <small>{hint}</small>}
    </div>
  );
}
