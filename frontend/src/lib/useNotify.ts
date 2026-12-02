import { useIonToast } from '@ionic/react';
import { alertCircle, checkmarkCircle } from 'ionicons/icons';
import { useCallback } from 'react';

/**
 * Avisos no topo, um por vez. Sem fechar o anterior, o Ionic enfileira e um aviso disparado logo depois de
 * outro (ex.: editar e já excluir) podia não aparecer.
 */
export function useNotify() {
  const [present, dismiss] = useIonToast();
  return useCallback(async (message: string, kind: 'success' | 'error' | 'info' = 'success') => {
    await dismiss().catch(() => undefined);
    await present({
      message,
      duration: kind === 'error' ? 3500 : 1800,
      position: 'top',
      icon: kind === 'success' ? checkmarkCircle : kind === 'error' ? alertCircle : undefined,
      color: kind === 'success' ? 'success' : kind === 'error' ? 'danger' : undefined,
    });
  }, [present, dismiss]);
}
