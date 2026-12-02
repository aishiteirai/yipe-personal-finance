import { useEffect, useState } from 'react';
import {
  IonBadge, IonButton, IonButtons, IonChip, IonContent, IonHeader, IonInput, IonItem, IonList, IonModal, IonPage,
  IonRefresher, IonRefresherContent, IonSegment, IonSegmentButton, IonSelect, IonSelectOption, IonSkeletonText,
  IonSpinner, IonText, IonTitle, IonToolbar, type RefresherEventDetail,
} from '@ionic/react';
import { ApiError, type Schemas } from '../api/client';
import { useAccounts, useCards, useInvoice, useInvoicePeriods, usePayInvoice } from '../api/hooks';
import { EmptyState, ErrorState } from '../components/States';
import { TransactionItem } from '../components/TransactionItem';
import { todayIso } from '../lib/dates';
import { formatMoney, parseMoneyInput, toInputValue } from '../lib/money';
import { useNotify } from '../lib/useNotify';

const STATUS_COLOR: Record<string, string> = { Paga: 'success', Atrasada: 'danger', Fechada: 'warning', Aberta: 'medium' };
const SHORT_MONTHS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];

/** "2026-04" → "abr/26" */
export function shortPeriod(period: string): string {
  const [y, m] = period.split('-');
  return `${SHORT_MONTHS[Number(m) - 1]}/${y.slice(2)}`;
}

/** "2026-04-05" → "05/04" */
function dayMonth(iso: string): string {
  const [, m, d] = iso.split('-');
  return `${d}/${m}`;
}

export default function Faturas() {
  const cards = useCards();
  const [card, setCard] = useState<string>();
  const periods = useInvoicePeriods(card);
  const [period, setPeriod] = useState<string>();
  const invoice = useInvoice(card, period);
  const [paying, setPaying] = useState(false);

  // Primeiro cartão e, para cada cartão, a fatura que está recebendo as compras de hoje.
  useEffect(() => {
    if (!card && cards.data?.length) setCard(cards.data[0].name);
  }, [card, cards.data]);
  useEffect(() => {
    setPeriod(periods.data?.current);
  }, [periods.data]);

  async function refresh(e: CustomEvent<RefresherEventDetail>) {
    await Promise.all([periods.refetch(), invoice.refetch()]);
    e.detail.complete();
  }

  const inv = invoice.data;

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Faturas</IonTitle>
        </IonToolbar>
        {(cards.data?.length ?? 0) > 1 && (
          <IonToolbar>
            <IonSegment scrollable value={card} onIonChange={(e) => setCard(String(e.detail.value))} aria-label="Cartão">
              {cards.data!.map((c) => (
                <IonSegmentButton key={c.name} value={c.name}>{c.name}</IonSegmentButton>
              ))}
            </IonSegment>
          </IonToolbar>
        )}
      </IonHeader>
      <IonContent>
        <IonRefresher slot="fixed" onIonRefresh={refresh}>
          <IonRefresherContent />
        </IonRefresher>
        <div className="page-narrow">
          {cards.isSuccess && cards.data.length === 0 && (
            <EmptyState title="Nenhum cartão cadastrado" hint="Cadastre em Mais → Configurações." />
          )}
          {cards.isError && <ErrorState error={cards.error} onRetry={() => cards.refetch()} />}

          {periods.data && (
            <div className="chip-scroll" role="radiogroup" aria-label="Fatura">
              {periods.data.periods.map((p) => (
                <IonChip key={p} role="radio" aria-checked={p === period ? 'true' : 'false'}
                         outline={p !== period} color={p === period ? 'primary' : undefined} onClick={() => setPeriod(p)}>
                  {shortPeriod(p)}{p === periods.data.current ? ' · atual' : ''}
                </IonChip>
              ))}
            </div>
          )}

          {invoice.isError && <ErrorState error={invoice.error} onRetry={() => invoice.refetch()} />}
          {card && (
            <section className="card invoice-card" aria-label="Resumo da fatura">
              <div className="invoice-head">
                <span className="metric-label">{inv ? `Fatura de ${inv.label}` : 'Fatura'}</span>
                {inv && <IonBadge color={STATUS_COLOR[inv.status] ?? 'medium'}>{inv.status}</IonBadge>}
              </div>
              {inv ? <strong className="balance">{formatMoney(inv.total)}</strong>
                : <IonSkeletonText animated style={{ width: '50%', height: 34 }} />}
              {inv && (
                <div className="invoice-dates">
                  <span>Fecha <strong>{dayMonth(inv.closingDate)}</strong></span>
                  <span>Vence <strong>{dayMonth(inv.dueDate)}</strong></span>
                  {Number(inv.paid) > 0 && <span>Pago <strong className="money-positive">{formatMoney(inv.paid)}</strong></span>}
                </div>
              )}
              {inv && Number(inv.remaining) > 0 && (
                <IonButton expand="block" className="ion-margin-top" onClick={() => setPaying(true)}>
                  Pagar {formatMoney(inv.remaining)}
                </IonButton>
              )}
            </section>
          )}

          {inv && inv.transactions.length === 0 && <EmptyState title="Nenhuma compra nesta fatura" />}
          {inv && inv.transactions.length > 0 && (
            <IonList className="list-card" lines="inset">
              {inv.transactions.map((t) => <TransactionItem key={t.id} t={t} />)}
            </IonList>
          )}
        </div>

        <IonModal isOpen={paying} onDidDismiss={() => setPaying(false)} initialBreakpoint={0.75} breakpoints={[0, 0.75, 1]}>
          {inv && <PayInvoiceForm invoice={inv} onDone={() => setPaying(false)} />}
        </IonModal>
      </IonContent>
    </IonPage>
  );
}

function PayInvoiceForm({ invoice, onDone }: { invoice: Schemas['InvoiceView']; onDone: () => void }) {
  const accounts = useAccounts();
  const pay = usePayInvoice();
  const notify = useNotify();
  const [account, setAccount] = useState<string>('');
  const [date, setDate] = useState(todayIso());
  const [amount, setAmount] = useState(toInputValue(invoice.remaining));
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const banks = accounts.data?.filter((a) => !/vr|refei/i.test(`${a.type} ${a.name}`)) ?? [];
    if (!account && banks.length) setAccount(banks[0].name);
  }, [account, accounts.data]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const value = parseMoneyInput(amount);
    if (!value) return setError('Informe um valor maior que zero.');
    if (!account) return setError('Escolha a conta que pagou.');
    try {
      await pay.mutateAsync({ card: invoice.card, period: invoice.period, body: { account, date, amount: value } });
      notify('Pagamento registrado');
      onDone();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível registrar.');
    }
  }

  return (
    <>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Pagar fatura de {invoice.label}</IonTitle>
          <IonButtons slot="end"><IonButton onClick={onDone}>Fechar</IonButton></IonButtons>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <form onSubmit={submit} noValidate>
          <p className="muted ion-padding-horizontal">
            O pagamento sai da conta escolhida e desconta do saldo. As compras do cartão já contam como gasto.
          </p>
          <IonList inset lines="full">
            <IonItem>
              <IonSelect data-testid="pay-account" label="Pago com a conta" labelPlacement="stacked" interface="action-sheet"
                         cancelText="Cancelar" value={account} onIonChange={(e) => setAccount(e.detail.value)}>
                {accounts.data?.map((a) => <IonSelectOption key={a.name} value={a.name}>{a.name}</IonSelectOption>)}
              </IonSelect>
            </IonItem>
            <IonItem>
              <IonInput label="Valor" aria-label="Valor do pagamento" labelPlacement="stacked" inputmode="decimal"
                        value={amount} onIonInput={(e) => setAmount(e.detail.value ?? '')} />
            </IonItem>
            <IonItem>
              <IonInput label="Data" aria-label="Data do pagamento" labelPlacement="stacked" type="date"
                        value={date} onIonInput={(e) => setDate(e.detail.value ?? '')} />
            </IonItem>
          </IonList>
          {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
          <div className="ion-padding">
            <IonButton type="submit" expand="block" size="large" disabled={pay.isPending}>
              {pay.isPending ? <IonSpinner name="dots" /> : 'Registrar pagamento'}
            </IonButton>
          </div>
        </form>
      </IonContent>
    </>
  );
}
