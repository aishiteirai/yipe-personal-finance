import { useState } from 'react';
import {
  IonBackButton, IonButtons, IonContent, IonHeader, IonPage, IonRefresher, IonRefresherContent, IonTitle, IonToolbar,
  type RefresherEventDetail,
} from '@ionic/react';
import { useDashboard } from '../api/hooks';
import { MonthPicker } from '../components/MonthPicker';
import { ErrorState, LoadingList } from '../components/States';
import { currentYearMonth, type YearMonth } from '../lib/dates';
import { formatMoney } from '../lib/money';
import { dailySeries, monthlyTotals, yearByCategory } from '../lib/reports';

const MONTH_INITIALS = ['J', 'F', 'M', 'A', 'M', 'J', 'J', 'A', 'S', 'O', 'N', 'D'];
const MONTH_NAMES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro',
  'outubro', 'novembro', 'dezembro'];

/** Barras verticais em CSS. `label(i)` dá o rótulo do eixo (ou vazio). */
function Bars({ values, label, highlight, ariaLabel }: {
  values: number[]; label: (i: number) => string; highlight?: number; ariaLabel: string;
}) {
  const max = Math.max(...values, 1);
  return (
    <div className="bars" role="img" aria-label={ariaLabel}>
      {values.map((v, i) => (
        <div key={i} className={`bar-col ${i === highlight ? 'is-current' : ''}`} title={formatMoney(v)}>
          <div className="bar-v" style={{ height: `${(v / max) * 100}%` }} />
          <span className="bar-x">{label(i)}</span>
        </div>
      ))}
    </div>
  );
}

/** Gráficos que existiam no dashboard antigo: gasto por dia, ano mês a mês, ano por categoria e de onde saiu. */
export default function Relatorios() {
  const [ym, setYm] = useState<YearMonth>(currentYearMonth);
  const dashboard = useDashboard(ym);
  const d = dashboard.data;

  async function refresh(e: CustomEvent<RefresherEventDetail>) {
    await dashboard.refetch();
    e.detail.complete();
  }

  const daily = d ? dailySeries(d) : [];
  const dailyTotal = daily.reduce((a, v) => a + v, 0);
  const daysWithSpend = daily.filter((v) => v > 0).length;
  const months = d ? monthlyTotals(d) : [];
  const categories = d ? yearByCategory(d) : [];
  const peakDay = daily.indexOf(Math.max(...daily, 0));

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonButtons slot="start"><IonBackButton defaultHref="/mais" text="" /></IonButtons>
          <IonTitle>Relatórios</IonTitle>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <IonRefresher slot="fixed" onIonRefresh={refresh}><IonRefresherContent /></IonRefresher>
        <div className="page-narrow">
          <MonthPicker value={ym} onChange={setYm} />
          {dashboard.isPending && <LoadingList rows={3} />}
          {dashboard.isError && <ErrorState error={dashboard.error} onRetry={() => dashboard.refetch()} />}

          {d && (
            <>
              <section className="card" aria-label="Gasto por dia">
                <h2 className="card-title">Gasto por dia</h2>
                <p className="muted">
                  {formatMoney(dailyTotal)} no mês · média de {formatMoney(daysWithSpend ? dailyTotal / daily.length : 0)} por dia
                  {daysWithSpend > 0 && ` · maior gasto no dia ${peakDay + 1} (${formatMoney(daily[peakDay])})`}
                </p>
                <Bars values={daily} label={(i) => ((i + 1) % 5 === 0 || i === 0 ? String(i + 1) : '')}
                      ariaLabel={`Gasto por dia: total ${formatMoney(dailyTotal)}, ${daysWithSpend} dia(s) com gasto`} />
              </section>

              <section className="card" aria-label={`Gastos em ${d.year}`}>
                <h2 className="card-title">Gastos em {d.year}</h2>
                <p className="muted">{formatMoney(months.reduce((a, v) => a + v, 0))} no ano</p>
                <Bars values={months} label={(i) => MONTH_INITIALS[i]} highlight={d.month - 1}
                      ariaLabel={months.map((v, i) => `${MONTH_NAMES[i]}: ${formatMoney(v)}`).join('; ')} />
              </section>

              <section className="card" aria-label={`Categorias em ${d.year}`}>
                <h2 className="card-title">Categorias em {d.year}</h2>
                {categories.length === 0 && <p className="muted">Nenhum gasto no ano.</p>}
                {categories.map((c) => (
                  <div key={c.category} className="bar-row">
                    <div className="bar-head">
                      <span>{c.category}</span>
                      <span>{formatMoney(c.total)} · {Math.round(c.share)}%</span>
                    </div>
                    <div className="bar-track"><div className="bar-fill" style={{ width: `${c.share}%` }} /></div>
                  </div>
                ))}
              </section>

              <section className="card" aria-label="De onde saiu o dinheiro">
                <h2 className="card-title">De onde saiu (no mês)</h2>
                {d.flows.length === 0 && <p className="muted">Nenhum gasto no mês.</p>}
                <ul className="flow-list">
                  {d.flows.map((f) => (
                    <li key={`${f.source}-${f.target}`}>
                      <span><strong>{f.source}</strong> → {f.target}</span>
                      <span className="tx-amount">{formatMoney(f.amount)}</span>
                    </li>
                  ))}
                </ul>
              </section>
            </>
          )}
        </div>
      </IonContent>
    </IonPage>
  );
}
