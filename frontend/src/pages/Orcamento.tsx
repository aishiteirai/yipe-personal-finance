import { useEffect, useState } from 'react';
import {
  IonBackButton, IonButton, IonButtons, IonContent, IonHeader, IonInput, IonItem, IonLabel, IonList, IonListHeader,
  IonModal, IonPage, IonRefresher, IonRefresherContent, IonSegment, IonSegmentButton, IonSkeletonText, IonSpinner,
  IonText, IonTitle, IonToolbar, type RefresherEventDetail,
} from '@ionic/react';
import { ApiError, type Schemas } from '../api/client';
import { useBudget, useBudgetSettings, useCategories, useSaveBudgetSettings } from '../api/hooks';
import { MonthPicker } from '../components/MonthPicker';
import { ErrorState } from '../components/States';
import { bucketLevel, checkPercents, splitGroups, type Group } from '../lib/budget';
import { currentYearMonth, type YearMonth } from '../lib/dates';
import { formatMoney, parseMoneyInput, toInputValue } from '../lib/money';
import { useNotify } from '../lib/useNotify';

const BUCKETS: { key: 'needs' | 'wants' | 'invest'; label: string; hint: string }[] = [
  { key: 'needs', label: 'Necessidades', hint: 'Gastos essenciais' },
  { key: 'wants', label: 'Desejos', hint: 'Lazer e extras' },
  { key: 'invest', label: 'Investir', hint: 'Investimentos e reserva' },
];

export default function Orcamento() {
  const [ym, setYm] = useState<YearMonth>(currentYearMonth);
  const budget = useBudget(ym);
  const settings = useBudgetSettings();
  const [editing, setEditing] = useState(false);
  const b = budget.data;

  async function refresh(e: CustomEvent<RefresherEventDetail>) {
    await budget.refetch();
    e.detail.complete();
  }

  const incomeSource = settings.data?.baseIncome
    ? 'renda fixa configurada'
    : b && Number(b.realIncome) > 0 ? 'receitas do mês' : 'prevista pelos salários';

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonButtons slot="start"><IonBackButton defaultHref="/mais" text="" /></IonButtons>
          <IonTitle>Orçamento</IonTitle>
          <IonButtons slot="end"><IonButton onClick={() => setEditing(true)}>Ajustar</IonButton></IonButtons>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <IonRefresher slot="fixed" onIonRefresh={refresh}><IonRefresherContent /></IonRefresher>
        <div className="page-narrow">
          <MonthPicker value={ym} onChange={setYm} />
          {budget.isError && <ErrorState error={budget.error} onRetry={() => budget.refetch()} />}

          <section className="card" aria-label="Renda base">
            <span className="metric-label">Renda base</span>
            {b ? <strong className="balance">{formatMoney(b.baseIncome)}</strong>
              : <IonSkeletonText animated style={{ width: '45%', height: 30 }} />}
            <span className="metric-sub">{b ? incomeSource : '…'}</span>
          </section>

          {BUCKETS.map(({ key, label, hint }) => {
            const bucket = b?.[key];
            const level = bucket ? bucketLevel(bucket.usedPercent) : 'ok';
            const left = bucket ? Number(bucket.ceiling) - Number(bucket.spent) : 0;
            return (
              <section key={key} className={`card bucket bucket-${level}`} aria-label={label}>
                <div className="bucket-head">
                  <div>
                    <strong>{label}</strong> <span className="muted">· {bucket?.percent ?? '…'}%</span>
                    <div className="muted">{hint}</div>
                  </div>
                  <div className="bucket-values">
                    <strong>{bucket ? formatMoney(bucket.spent) : '…'}</strong>
                    <div className="muted">de {bucket ? formatMoney(bucket.ceiling) : '…'}</div>
                  </div>
                </div>
                <div className="bar-track" role="progressbar" aria-label={`${label}: uso do teto`}
                     aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(Math.min(bucket?.usedPercent ?? 0, 100))}>
                  <div className="bar-fill" style={{ width: `${Math.min(bucket?.usedPercent ?? 0, 100)}%` }} />
                </div>
                {bucket && (
                  <div className={`bucket-left ${level === 'over' ? 'money-negative' : ''}`}>
                    {left >= 0 ? `Restam ${formatMoney(left)}` : `Passou ${formatMoney(-left)}`}
                    <span className="muted"> · {Math.round(bucket.usedPercent)}% usado</span>
                  </div>
                )}
              </section>
            );
          })}
        </div>

        <IonModal isOpen={editing} onDidDismiss={() => setEditing(false)}>
          {settings.data && <SettingsForm initial={settings.data} onDone={() => setEditing(false)} />}
        </IonModal>
      </IonContent>
    </IonPage>
  );
}

function SettingsForm({ initial, onDone }: { initial: Schemas['BudgetSettingsDto']; onDone: () => void }) {
  const categories = useCategories();
  const save = useSaveBudgetSettings();
  const notify = useNotify();
  const [needs, setNeeds] = useState(String(initial.needsPercent));
  const [wants, setWants] = useState(String(initial.wantsPercent));
  const [invest, setInvest] = useState(String(initial.investPercent));
  const [income, setIncome] = useState(initial.baseIncome ? toInputValue(initial.baseIncome) : '');
  const [groups, setGroups] = useState<Record<string, Group>>({});
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!categories.data) return;
    const g: Record<string, Group> = {};
    for (const c of categories.data) {
      g[c.name] = initial.needsCategories.includes(c.name) ? 'needs' : initial.wantsCategories.includes(c.name) ? 'wants' : 'none';
    }
    setGroups(g);
  }, [categories.data, initial]);

  const check = checkPercents(Number(needs), Number(wants), Number(invest));

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!check.valid) return setError(`As porcentagens somam ${check.total}%. Ajuste para 100%.`);
    const base = income.trim() ? parseMoneyInput(income) : null;
    if (income.trim() && !base) return setError('Renda base inválida (deixe vazio para usar a do mês).');
    const { needs: needsCategories, wants: wantsCategories } = splitGroups(groups);
    try {
      await save.mutateAsync({
        needsPercent: Number(needs), wantsPercent: Number(wants), investPercent: Number(invest),
        baseIncome: base ?? undefined, needsCategories, wantsCategories,
      });
      notify('Orçamento salvo');
      onDone();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível salvar.');
    }
  }

  return (
    <>
      <IonHeader>
        <IonToolbar>
          <IonTitle>Ajustar orçamento</IonTitle>
          <IonButtons slot="end"><IonButton onClick={onDone}>Fechar</IonButton></IonButtons>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <form className="page-narrow" onSubmit={submit} noValidate>
          <IonList inset lines="full">
            <IonListHeader><IonLabel>Divisão da renda (%)</IonLabel></IonListHeader>
            {([['Necessidades', needs, setNeeds], ['Desejos', wants, setWants], ['Investir', invest, setInvest]] as const)
              .map(([label, value, set]) => (
                <IonItem key={label}>
                  <IonInput label={label} aria-label={`${label} (%)`} type="number" inputmode="numeric" min={0} max={100}
                            value={value} onIonInput={(e) => set(e.detail.value ?? '')} />
                </IonItem>
              ))}
          </IonList>
          <p className={`ion-padding-horizontal ${check.valid ? 'muted' : 'money-negative'}`} aria-live="polite">
            Total: {check.total}%{check.valid ? '' : ' (precisa ser 100%)'}
          </p>

          <IonList inset lines="full">
            <IonItem>
              <IonInput label="Renda base (opcional)" aria-label="Renda base" labelPlacement="stacked" inputmode="decimal"
                        placeholder="Vazio = receitas do mês" value={income} onIonInput={(e) => setIncome(e.detail.value ?? '')} />
            </IonItem>
          </IonList>

          <IonList inset lines="full">
            <IonListHeader><IonLabel>Categorias</IonLabel></IonListHeader>
            {categories.data?.map((c) => (
              <IonItem key={c.name}>
                <IonLabel>{c.name}</IonLabel>
                <IonSegment slot="end" className="group-segment" value={groups[c.name] ?? 'none'}
                            aria-label={`Grupo de ${c.name}`}
                            onIonChange={(e) => setGroups((g) => ({ ...g, [c.name]: e.detail.value as Group }))}>
                  <IonSegmentButton value="needs"><IonLabel>Nec.</IonLabel></IonSegmentButton>
                  <IonSegmentButton value="wants"><IonLabel>Des.</IonLabel></IonSegmentButton>
                  <IonSegmentButton value="none"><IonLabel>—</IonLabel></IonSegmentButton>
                </IonSegment>
              </IonItem>
            ))}
          </IonList>

          {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
          <div className="ion-padding">
            <IonButton type="submit" expand="block" size="large" disabled={save.isPending}>
              {save.isPending ? <IonSpinner name="dots" /> : 'Salvar orçamento'}
            </IonButton>
          </div>
        </form>
      </IonContent>
    </>
  );
}
