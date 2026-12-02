import { useEffect, useState } from 'react';
import {
  IonBadge, IonButton, IonContent, IonHeader, IonItem, IonLabel, IonList, IonNote, IonPage, IonRefresher, IonRefresherContent, IonSkeletonText,
  IonTitle, IonToolbar, type RefresherEventDetail,
} from '@ionic/react';
import { useDashboard, useTransactions, useUpcomingInvoices } from '../api/hooks';
import { syncInvoiceReminders } from '../lib/native';
import { MonthPicker } from '../components/MonthPicker';
import { EmptyState, ErrorState } from '../components/States';
import { TransactionItem } from '../components/TransactionItem';
import { currentYearMonth, type YearMonth } from '../lib/dates';
import { formatMoney } from '../lib/money';

/** "Olhada de 30 segundos": saldo, hoje, o mês e para onde o dinheiro foi. */
export default function Inicio() {
  const [ym, setYm] = useState<YearMonth>(currentYearMonth);
  const dashboard = useDashboard(ym);
  const recent = useTransactions({ size: 5 });
  const upcoming = useUpcomingInvoices();

  // No app: mantém os avisos de vencimento em dia com as faturas a pagar.
  useEffect(() => {
    if (upcoming.data) void syncInvoiceReminders(upcoming.data);
  }, [upcoming.data]);

  async function refresh(e: CustomEvent<RefresherEventDetail>) {
    await Promise.all([dashboard.refetch(), recent.refetch(), upcoming.refetch()]);
    e.detail.complete();
  }

  const d = dashboard.data;
  const maxCategory = d ? Math.max(...d.byCategory.map((c) => Number(c.amount)), 1) : 1;

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Início</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <IonRefresher slot="fixed" onIonRefresh={refresh}>
          <IonRefresherContent />
        </IonRefresher>
        <div className="page-narrow">
          {dashboard.isError ? (
            <ErrorState error={dashboard.error} onRetry={() => dashboard.refetch()} />
          ) : (
            <>
              <section className="card balance-card" aria-label="Saldo geral">
                <span className="metric-label">Saldo geral</span>
                {d ? (
                  <strong className={`balance ${Number(d.balance) < 0 ? 'money-negative' : 'money-positive'}`}>
                    {formatMoney(d.balance)}
                  </strong>
                ) : <IonSkeletonText animated style={{ width: '60%', height: 34 }} />}
                <span className="metric-sub">Investido: {d ? formatMoney(d.invested) : '…'}</span>
              </section>

              <section className="metric-row" aria-label="Gastos de hoje">
                <div className="card metric">
                  <span className="metric-label">Hoje no débito</span>
                  <strong>{d ? formatMoney(d.today.debit) : '…'}</strong>
                </div>
                <div className="card metric">
                  <span className="metric-label">Hoje no crédito</span>
                  <strong>{d ? formatMoney(d.today.credit) : '…'}</strong>
                </div>
              </section>

              {upcoming.data && upcoming.data.length > 0 && (
                <section className="card" aria-label="Próximos vencimentos">
                  <h2 className="card-title">Próximos vencimentos</h2>
                  <IonList lines="none" className="upcoming-list">
                    {upcoming.data.slice(0, 3).map((inv) => (
                      <IonItem key={`${inv.card}-${inv.period}`} routerLink="/faturas" detail={false}>
                        <IonLabel>
                          <h3>{inv.card}</h3>
                          <p>Vence {inv.dueDate.split('-').reverse().slice(0, 2).join('/')} · {inv.label}</p>
                        </IonLabel>
                        <div slot="end" className="upcoming-end">
                          <strong>{formatMoney(inv.remaining)}</strong>
                          {inv.status === 'Atrasada' && <IonBadge color="danger">Atrasada</IonBadge>}
                        </div>
                      </IonItem>
                    ))}
                  </IonList>
                  {upcoming.data.length > 3 && <IonNote>e mais {upcoming.data.length - 3}</IonNote>}
                </section>
              )}

              <MonthPicker value={ym} onChange={setYm} />

              <section className="card" aria-label="Resumo do mês">
                <div className="month-grid">
                  <div><span className="metric-label">Receitas</span><strong className="money-positive">{d ? formatMoney(d.monthTotals.income) : '…'}</strong></div>
                  <div><span className="metric-label">Despesas</span><strong>{d ? formatMoney(d.monthTotals.expenses) : '…'}</strong></div>
                  <div><span className="metric-label">Investido</span><strong>{d ? formatMoney(d.monthTotals.invested) : '…'}</strong></div>
                  <div>
                    <span className="metric-label">Sobrou</span>
                    <strong className={d && Number(d.monthTotals.net) < 0 ? 'money-negative' : 'money-positive'}>
                      {d ? formatMoney(d.monthTotals.net) : '…'}
                    </strong>
                  </div>
                </div>
              </section>

              <section className="card" aria-label="Gastos por categoria">
                <h2 className="card-title">Para onde foi</h2>
                {d && d.byCategory.length === 0 && <p className="muted">Nenhum gasto neste mês.</p>}
                {d?.byCategory.slice(0, 6).map((c) => (
                  <div key={c.category} className="bar-row">
                    <div className="bar-head">
                      <span>{c.category}</span>
                      <span>{formatMoney(c.amount)}</span>
                    </div>
                    <div className="bar-track">
                      <div className="bar-fill" style={{ width: `${(Number(c.amount) / maxCategory) * 100}%` }} />
                    </div>
                  </div>
                ))}
              </section>
            </>
          )}

          <section aria-label="Últimos lançamentos">
            <div className="section-head">
              <h2 className="card-title">Últimos lançamentos</h2>
              <IonButton fill="clear" size="small" routerLink="/extrato">Ver extrato</IonButton>
            </div>
            {recent.data?.pages[0].items.length === 0 && (
              <EmptyState title="Nenhum lançamento ainda" hint="Toque em + para lançar o primeiro." />
            )}
            <IonList lines="inset" className="list-card">
              {recent.data?.pages[0].items.map((t) => <TransactionItem key={t.id} t={t} />)}
            </IonList>
          </section>
        </div>
      </IonContent>
    </IonPage>
  );
}
