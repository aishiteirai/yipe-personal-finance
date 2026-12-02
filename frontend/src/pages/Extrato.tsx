import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonInfiniteScroll, IonInfiniteScrollContent, IonItemDivider,
  IonItemGroup, IonItemOption, IonItemOptions, IonItemSliding, IonLabel, IonList, IonModal, IonPage, IonRefresher,
  IonFooter, IonRefresherContent, IonSearchbar, IonTitle, IonToolbar, useIonAlert, type RefresherEventDetail,
} from '@ionic/react';
import { useDeleteTransaction, useTransactions } from '../api/hooks';
import { MonthPicker } from '../components/MonthPicker';
import { EmptyState, ErrorState, LoadingList } from '../components/States';
import { TransactionForm } from '../components/TransactionForm';
import { TransactionItem } from '../components/TransactionItem';
import { BulkEditForm } from '../components/BulkEditForm';
import { InstallmentsEditor, isInstallment } from '../components/InstallmentsEditor';
import { currentYearMonth, dayLabel, type YearMonth } from '../lib/dates';
import { formatMoney } from '../lib/money';
import { groupByDay, type Transaction } from '../lib/transactions';
import { useNotify } from '../lib/useNotify';

function useDebounced<T>(value: T, ms: number): T {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const id = setTimeout(() => setDebounced(value), ms);
    return () => clearTimeout(id);
  }, [value, ms]);
  return debounced;
}

/** "?mes=2026-03" abre o extrato naquele mês (usado depois de importar um extrato antigo). */
function monthFromUrl(search: string): YearMonth | null {
  const m = /^(\d{4})-(\d{2})$/.exec(new URLSearchParams(search).get('mes') ?? '');
  return m ? { year: Number(m[1]), month: Number(m[2]) } : null;
}

/** Extrato agrupado por dia. Com busca, procura em todos os meses. "Selecionar" altera vários de uma vez. */
export default function Extrato() {
  const location = useLocation();
  const [ym, setYm] = useState<YearMonth>(() => monthFromUrl(location.search) ?? currentYearMonth());
  useEffect(() => {
    const fromUrl = monthFromUrl(location.search);
    if (fromUrl) setYm(fromUrl);
  }, [location.search]);
  const [search, setSearch] = useState('');
  const q = useDebounced(search.trim(), 300);
  const query = useTransactions(q ? { q } : { year: ym.year, month: ym.month });
  const remove = useDeleteTransaction();
  const [editing, setEditing] = useState<Transaction | null>(null);
  const [selecting, setSelecting] = useState(false);
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [bulkOpen, setBulkOpen] = useState(false);

  function toggleSelected(id: number) {
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id); else next.add(id);
      return next;
    });
  }

  function stopSelecting() {
    setSelecting(false);
    setSelected(new Set());
  }
  const [alert] = useIonAlert();
  const notify = useNotify();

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
            notify('Lançamento excluído', 'info');
          },
        },
      ],
    });
  }

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>{selecting ? `${selected.size} selecionado(s)` : 'Extrato'}</IonTitle>
          <IonButtons slot="end">
            {selecting
              ? <IonButton onClick={stopSelecting}>Cancelar</IonButton>
              : <IonButton onClick={() => setSelecting(true)} disabled={items.length === 0}>Selecionar</IonButton>}
          </IonButtons>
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
                    <TransactionItem t={t}
                      selected={selecting ? selected.has(t.id) : undefined}
                      onClick={() => (selecting ? toggleSelected(t.id) : setEditing(t))} />
                    <IonItemOptions side="end" hidden={selecting}>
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
                    notify(message);
                  }}
                />
                {isInstallment(editing) && (
                  <InstallmentsEditor
                    key={`parcelas-${editing.id}`}
                    transaction={editing}
                    onDone={(message) => {
                      setEditing(null);
                      notify(message);
                    }}
                  />
                )}
                <div className="ion-padding-horizontal">
                  <IonButton expand="block" fill="clear" color="danger" onClick={() => confirmDelete(editing)}>
                    Excluir lançamento
                  </IonButton>
                </div>
              </div>
            )}
          </IonContent>
        </IonModal>
        <IonModal isOpen={bulkOpen} onDidDismiss={() => setBulkOpen(false)}>
          {bulkOpen && (
            <BulkEditForm
              ids={[...selected]}
              onDone={(message) => {
                setBulkOpen(false);
                if (message) {
                  stopSelecting();
                  notify(message);
                }
              }}
            />
          )}
        </IonModal>
      </IonContent>
      {selecting && (
        <IonFooter>
          <IonToolbar>
            <div className="import-actions-bar">
              <IonButton fill="clear" onClick={() => setSelected(new Set(items.map((t) => t.id)))}>Todos</IonButton>
              <IonButton disabled={selected.size === 0} onClick={() => setBulkOpen(true)}>
                Alterar {selected.size || ''}
              </IonButton>
            </div>
          </IonToolbar>
        </IonFooter>
      )}
    </IonPage>
  );
}
