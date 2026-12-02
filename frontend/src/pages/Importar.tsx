import { useEffect, useMemo, useRef, useState } from 'react';
import {
  IonBackButton, IonButton, IonButtons, IonCheckbox, IonContent, IonFooter, IonHeader, IonIcon, IonItem, IonList,
  IonPage, IonSelect, IonSelectOption, IonSpinner, IonText, IonTitle, IonToolbar, useIonRouter,
} from '@ionic/react';
import { documentAttachOutline } from 'ionicons/icons';
import { ApiError, type Schemas } from '../api/client';
import { useAccounts, useCards, useCategories, useImportConfirm, useImportPreview } from '../api/hooks';
import { EmptyState } from '../components/States';
import { dayLabel } from '../lib/dates';
import { formatMoney } from '../lib/money';
import { TYPE_LABELS, type TransactionType } from '../lib/transactions';
import { useNotify } from '../lib/useNotify';
import { SHARED_FILE_EVENT, takePendingImport } from '../lib/native';

type Row = Schemas['ImportRow'];
const IGNORE = 'IGNORE';

/** Importa OFX/CSV do Itaú, Nubank, Mercado Pago...: escolher arquivo → revisar → confirmar. */
export default function Importar() {
  const [preview, setPreview] = useState<Schemas['ImportPreview'] | null>(null);
  // Arquivo recebido por "Compartilhar → YIPE" volta para a etapa de envio, já escolhido.
  useEffect(() => {
    const onShared = () => setPreview(null);
    window.addEventListener(SHARED_FILE_EVENT, onShared);
    return () => window.removeEventListener(SHARED_FILE_EVENT, onShared);
  }, []);
  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonButtons slot="start"><IonBackButton defaultHref="/mais" text="" /></IonButtons>
          <IonTitle>{preview ? 'Revisar importação' : 'Importar extrato'}</IonTitle>
        </IonToolbar>
      </IonHeader>
      {preview ? <Review preview={preview} onReset={() => setPreview(null)} /> : <Upload onPreview={setPreview} />}
    </IonPage>
  );
}

function Upload({ onPreview }: { onPreview: (p: Schemas['ImportPreview']) => void }) {
  const accounts = useAccounts();
  const cards = useCards();
  const previewMutation = useImportPreview();
  const [account, setAccount] = useState('');
  const [file, setFile] = useState<File | null>(() => takePendingImport());
  const [error, setError] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const onShared = () => {
      const shared = takePendingImport();
      if (shared) setFile(shared);
    };
    window.addEventListener(SHARED_FILE_EVENT, onShared);
    return () => window.removeEventListener(SHARED_FILE_EVENT, onShared);
  }, []);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!account) return setError('Escolha de qual conta ou cartão é o extrato.');
    if (!file) return setError('Escolha o arquivo .ofx ou .csv.');
    setError(null);
    try {
      onPreview(await previewMutation.mutateAsync({ file, account }));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível ler o arquivo.');
    }
  }

  return (
    <IonContent>
      <form className="page-narrow" onSubmit={submit} noValidate>
        <p className="muted ion-padding-horizontal">
          Baixe o extrato ou a fatura no app/internet banking em <strong>OFX</strong> ou <strong>CSV</strong> (Itaú,
          Nubank, Mercado Pago e outros). Nada é salvo antes da revisão, e o que já foi importado é ignorado.
        </p>
        <IonList inset lines="full">
          <IonItem>
            <IonSelect data-testid="import-account" label="De qual conta ou cartão?" labelPlacement="stacked"
                       interface="action-sheet" cancelText="Cancelar" placeholder="Escolha…" value={account}
                       onIonChange={(e) => setAccount(e.detail.value)}>
              {accounts.data?.map((a) => <IonSelectOption key={a.name} value={a.name}>{a.name}</IonSelectOption>)}
              {cards.data?.map((c) => <IonSelectOption key={c.name} value={c.name}>{c.name} (cartão)</IonSelectOption>)}
            </IonSelect>
          </IonItem>
          <IonItem button detail={false} onClick={() => fileInput.current?.click()}>
            <IonIcon icon={documentAttachOutline} slot="start" aria-hidden="true" />
            <span className={file ? '' : 'muted'}>{file ? file.name : 'Escolher arquivo (.ofx ou .csv)'}</span>
          </IonItem>
        </IonList>
        <input ref={fileInput} type="file" accept=".ofx,.qfx,.csv,.txt" hidden aria-label="Arquivo do extrato"
               onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
        {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
        <div className="ion-padding">
          <IonButton type="submit" expand="block" size="large" disabled={previewMutation.isPending}>
            {previewMutation.isPending ? <IonSpinner name="dots" /> : 'Revisar lançamentos'}
          </IonButton>
        </div>
        <details className="help ion-padding-horizontal">
          <summary>Onde baixar o extrato</summary>
          <ul>
            <li><strong>Itaú:</strong> extrato da conta no internet banking → salvar/exportar em OFX.</li>
            <li><strong>Nubank:</strong> peça o extrato da conta em OFX ou CSV; fatura do cartão em CSV.</li>
            <li><strong>Mercado Pago:</strong> Sua atividade/Extrato → baixar em CSV.</li>
          </ul>
        </details>
      </form>
    </IonContent>
  );
}

function Review({ preview, onReset }: { preview: Schemas['ImportPreview']; onReset: () => void }) {
  const categories = useCategories();
  const confirm = useImportConfirm();
  const notify = useNotify();
  const router = useIonRouter();
  const [included, setIncluded] = useState<Set<number>>(
    () => new Set(preview.rows.filter((r) => r.includedByDefault).map((r) => r.index)));
  const [types, setTypes] = useState<Record<number, string>>({});
  const [cats, setCats] = useState<Record<number, string>>({});
  const [error, setError] = useState<string | null>(null);

  const count = included.size;
  const typeOf = (r: Row) => types[r.index] ?? r.type ?? IGNORE;
  const typeOptions = useMemo(() => Object.entries(TYPE_LABELS) as [TransactionType, string][], []);

  function toggle(index: number, on: boolean) {
    setIncluded((prev) => {
      const next = new Set(prev);
      if (on) next.add(index); else next.delete(index);
      return next;
    });
  }

  function changeType(r: Row, value: string) {
    setTypes((prev) => ({ ...prev, [r.index]: value }));
    toggle(r.index, value !== IGNORE);
  }

  async function submit() {
    setError(null);
    try {
      const result = await confirm.mutateAsync({
        id: preview.id,
        body: { include: [...included], types, categories: cats },
      });
      notify(`${result.imported} lançamento(s) importado(s) em ${preview.account}`);
      onReset();
      // Abre o extrato no mês mais recente do que foi importado (extratos costumam ser de meses passados).
      const latest = preview.rows.filter((r) => included.has(r.index)).map((r) => r.date).sort().at(-1);
      router.push(latest ? `/extrato?mes=${latest.slice(0, 7)}` : '/extrato', 'root');
    } catch (err) {
      setError(err instanceof ApiError
        ? (err.status === 404 ? 'A revisão expirou. Envie o arquivo de novo.' : err.message)
        : 'Não foi possível importar.');
    }
  }

  return (
    <>
      <IonContent>
        <div className="page-narrow">
          <p className="muted ion-padding-horizontal">
            <strong>{preview.account}</strong> · {preview.format} · {preview.rows.length} linha(s)
            {preview.duplicates > 0 && ` · ${preview.duplicates} já importada(s), desmarcada(s)`}
            {preview.skippedLines > 0 && ` · ${preview.skippedLines} linha(s) de resumo ignorada(s)`}
          </p>
          {preview.rows.length === 0 && <EmptyState title="Nenhum lançamento no arquivo" />}
          <div className="import-rows">
            {preview.rows.map((r) => {
              const negative = Number(r.amount) < 0;
              const isIncome = typeOf(r) === 'INCOME' || typeOf(r) === 'ADJUSTMENT_INCOME';
              return (
                <div key={r.index} className={`import-row ${r.duplicate ? 'is-duplicate' : ''}`}>
                  <IonCheckbox aria-label={`Importar ${r.description}`} checked={included.has(r.index)}
                               onIonChange={(e) => toggle(r.index, e.detail.checked)} />
                  <div className="import-main">
                    <div className="import-top">
                      <span className="tx-desc">{r.description}</span>
                      <span className={`tx-amount ${isIncome || negative ? 'money-positive' : ''}`}>
                        {formatMoney(Math.abs(Number(r.amount)))}
                      </span>
                    </div>
                    <div className="tx-details">
                      {dayLabel(r.date)}
                      {r.installment !== 'Única' && ` · ${r.installment}`}
                      {(r.duplicate || r.note) && <> · <em>{r.duplicate ? 'Já importado antes' : r.note}</em></>}
                    </div>
                    <div className="import-selects">
                      <IonSelect aria-label={`Tipo de ${r.description}`} interface="popover" fill="outline"
                                 value={typeOf(r)} onIonChange={(e) => changeType(r, e.detail.value)}>
                        <IonSelectOption value={IGNORE}>Não importar</IonSelectOption>
                        {typeOptions.map(([v, label]) => <IonSelectOption key={v} value={v}>{label}</IonSelectOption>)}
                      </IonSelect>
                      <IonSelect aria-label={`Categoria de ${r.description}`} interface="popover" fill="outline"
                                 value={cats[r.index] ?? r.category ?? ''} placeholder="Categoria"
                                 onIonChange={(e) => setCats((prev) => ({ ...prev, [r.index]: e.detail.value }))}>
                        <IonSelectOption value="">Sem categoria</IonSelectOption>
                        {categories.data?.map((c) => <IonSelectOption key={c.name} value={c.name}>{c.name}</IonSelectOption>)}
                      </IonSelect>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      </IonContent>
      <IonFooter>
        <IonToolbar>
          {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
          <div className="import-actions-bar">
            <IonButton fill="clear" onClick={onReset}>Cancelar</IonButton>
            <IonButton onClick={submit} disabled={count === 0 || confirm.isPending}>
              {confirm.isPending ? <IonSpinner name="dots" /> : `Importar ${count}`}
            </IonButton>
          </div>
        </IonToolbar>
      </IonFooter>
    </>
  );
}
