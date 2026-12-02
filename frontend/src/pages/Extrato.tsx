import { useEffect, useState } from 'react';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonInfiniteScroll, IonInfiniteScrollContent, IonItemDivider,
  IonItemGroup, IonItemOption, IonItemOptions, IonItemSliding, IonLabel, IonList, IonModal, IonPage, IonRefresher,
  IonRefresherContent, IonSearchbar, IonTitle, IonToolbar, useIonAlert, useIonToast, type RefresherEventDetail,
} from '@ionic/react';
import { checkmarkCircle } from 'ionicons/icons';
import { useDeleteTransaction, useTransactions } from '../api/hooks';
import { MonthPicker } from '../components/MonthPicker';
import { EmptyState, ErrorState, LoadingList } from '../components/States';
import { TransactionForm } from '../components/TransactionForm';
import { TransactionItem } from '../components/TransactionItem';
import { currentYearMonth, dayLabel, type YearMonth } from '../lib/dates';
import { formatMoney } from '../lib/money';
import { groupByDay, type Transaction } from '../lib/transactions';

function useDebounced<T>(value: T, ms: number): T {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const id = setTimeout(() => setDebounced(value), ms);
    return () => clearTimeout(id);
  }, [value, ms]);
  return debounced;
}

/** Extrato agrupado por dia. Com busca, procura em todos os meses. */
export default function Extrato() {
  const [ym, setYm] = useState<YearMonth>(currentYearMonth);
  const [search, setSearch] = useState('');
  const q = useDebounced(search.trim(), 300);
  const query = useTransactions(q ? { q } : { year: ym.year, month: ym.month });
  const remove = useDeleteTransaction();
  const [editing, setEditing] = useState<Transaction | null>(null);
  const [alert] = useIonAlert();
  const [presentToast, dismissToast] = useIonToast();
  // Um aviso por vez: sem isso, um aviso disparado logo após outro (editar e já excluir) se perdia.
  const toast = async (opts: Parameters<typeof presentToast>[0]) => {
    await dismissToast().catch(() => undefined);
    await presentToast(opts);
  };

  const items = query.data?.pages.flatMap((p) => p.items) ?? [];
  const groups = groupByDay(items);
  const total = query.data?.pages[0]?.totalItems ?? 0;

  async function refresh(e: CustomEvent<RefresherEventDetail>) {
    await query.refetch();
    e.detail.complete();
  }

  function confirmDelete(t: Transaction, slider?: HTMLIonItemSlidingElement | null) {
    alert({
      header: 'Excluir lançamento?',
      message: `${t.description} · ${formatMoney(t.amount)}`,
      buttons: [
        { text: 'Cancelar', role: 'cancel', handler: () => slider?.close() },
        {
          text: 'Excluir', role: 'destructive',
          handler: async () => {
            await remove.mutateAsync(t.id);
            setEditing(null);
            toast({ message: 'Lançamento excluído', duration: 1500, position: 'top' });
          },
        },
      ],
    });
  }

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Extrato</IonTitle>
        </IonToolbar>
        <IonToolbar>
          <IonSearchbar
            placeholder="Buscar em todos os meses"
            value={search}
            onIonInput={(e) => setSearch(e.detail.value ?? '')}
            aria-label="Buscar lançamentos"
          />
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <IonRefresher slot="fixed" onIonRefresh={refresh}>
          <IonRefresherContent />
        </IonRefresher>
        <div className="page-narrow">
          {q ? (
            <p className="muted ion-padding-horizontal">{total} resultado(s) para “{q}”</p>
          ) : (
            <MonthPicker value={ym} onChange={setYm} />
          )}

          {query.isPending && <LoadingList />}
          {query.isError && <ErrorState error={query.error} onRetry={() => query.refetch()} />}
          {query.isSuccess && items.length === 0 && (
            <EmptyState title={q ? 'Nada encontrado' : 'Nenhum lançamento neste mês'} />
          )}

          <IonList className="list-card">
            {groups.map((g) => (
              <IonItemGroup key={g.date}>
                <IonItemDivider sticky>
                  <IonLabel>{dayLabel(g.date)}</IonLabel>
                  <IonLabel slot="end" className={g.total >= 0 ? 'money-positive' : ''}>
                    {g.total >= 0 ? '+' : '−'}{formatMoney(Math.abs(g.total))}
                  </IonLabel>
                </IonItemDivider>
                {g.items.map((t) => (
                  <IonItemSliding key={t.id} id={`slide-${t.id}`}>
                    <TransactionItem t={t} onClick={() => setEditing(t)} />
                    <IonItemOptions side="end">
                      <IonItemOption color="danger"
                        onClick={() => confirmDelete(t, document.getElementById(`slide-${t.id}`) as HTMLIonItemSlidingElement)}>
                        Excluir
                      </IonItemOption>
                    </IonItemOptions>
                  </IonItemSliding>
                ))}
              </IonItemGroup>
            ))}
          </IonList>

          <IonInfiniteScroll
            disabled={!query.hasNextPage}
            onIonInfinite={async (e) => {
              await query.fetchNextPage();
              e.target.complete();
            }}
          >
            <IonInfiniteScrollContent loadingText="Carregando mais…" />
          </IonInfiniteScroll>
        </div>

        <IonModal isOpen={!!editing} onDidDismiss={() => setEditing(null)}>
          <IonHeader>
            <IonToolbar>
              <IonTitle>Editar lançamento</IonTitle>
              <IonButtons slot="end">
                <IonButton onClick={() => setEditing(null)}>Fechar</IonButton>
              </IonButtons>
            </IonToolbar>
          </IonHeader>
          <IonContent>
            {editing && (
              <div className="page-narrow">
                <TransactionForm
                  key={editing.id}
                  initial={editing}
                  onSaved={(message) => {
                    setEditing(null);
                    toast({ message, duration: 1500, position: 'top', icon: checkmarkCircle, color: 'success' });
                  }}
                />
                <div className="ion-padding-horizontal">
                  <IonButton expand="block" fill="clear" color="danger" onClick={() => confirmDelete(editing)}>
                    Excluir lançamento
                  </IonButton>
                </div>
              </div>
            )}
          </IonContent>
        </IonModal>
      </IonContent>
    </IonPage>
  );
}
