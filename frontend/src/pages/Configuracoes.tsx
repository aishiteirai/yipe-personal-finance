import { useState } from 'react';
import {
  IonBackButton, IonButton, IonButtons, IonContent, IonHeader, IonIcon, IonInput, IonItem, IonLabel, IonList,
  IonModal, IonNote, IonPage, IonSegment, IonSegmentButton, IonSelect, IonSelectOption, IonSpinner, IonText,
  IonTitle, IonToolbar, useIonAlert,
} from '@ionic/react';
import { add } from 'ionicons/icons';
import { ApiError, type Schemas } from '../api/client';
import {
  useAccounts, useCards, useCategories, useDeleteReference, useDeleteSalary, useSalaries, useSaveReference, useSaveSalary,
} from '../api/hooks';
import { EmptyState, LoadingList } from '../components/States';
import { formatMoney, parseMoneyInput, toInputValue } from '../lib/money';
import { useNotify } from '../lib/useNotify';

type Section = 'accounts' | 'cards' | 'categories' | 'salaries';
const ACCOUNT_TYPES = ['Banco', 'Conta Corrente', 'Poupança', 'VR', 'Carteira'];

type Editing =
  | { kind: 'accounts'; item?: Schemas['AccountDto'] }
  | { kind: 'cards'; item?: Schemas['CardDto'] }
  | { kind: 'categories'; item?: Schemas['CategoryDto'] }
  | { kind: 'salaries'; item?: Schemas['SalaryDto'] };

export default function Configuracoes() {
  const [section, setSection] = useState<Section>('accounts');
  const [editing, setEditing] = useState<Editing | null>(null);
  const accounts = useAccounts();
  const cards = useCards();
  const categories = useCategories();
  const salaries = useSalaries();

  const lists: Record<Section, { loading: boolean; rows: { key: string; title: string; detail?: string; open: () => void }[] }> = {
    accounts: {
      loading: accounts.isPending,
      rows: (accounts.data ?? []).map((a) => ({ key: a.name, title: a.name, detail: a.type, open: () => setEditing({ kind: 'accounts', item: a }) })),
    },
    cards: {
      loading: cards.isPending,
      rows: (cards.data ?? []).map((c) => ({
        key: c.name, title: c.name, detail: `${c.bank} · fecha dia ${c.closingDay} · vence dia ${c.dueDay}`,
        open: () => setEditing({ kind: 'cards', item: c }),
      })),
    },
    categories: {
      loading: categories.isPending,
      rows: (categories.data ?? []).map((c) => ({ key: c.name, title: c.name, open: () => setEditing({ kind: 'categories', item: c }) })),
    },
    salaries: {
      loading: salaries.isPending,
      rows: (salaries.data ?? []).map((s) => ({
        key: String(s.id), title: s.name, detail: `${formatMoney(s.amount)} · dia ${s.day} · ${s.account}`,
        open: () => setEditing({ kind: 'salaries', item: s }),
      })),
    },
  };
  const current = lists[section];

  return (
    <IonPage>
      <IonHeader>
        <IonToolbar>
          <IonButtons slot="start"><IonBackButton defaultHref="/mais" text="" /></IonButtons>
          <IonTitle>Configurações</IonTitle>
        </IonToolbar>
        <IonToolbar>
          <IonSegment scrollable value={section} onIonChange={(e) => setSection(e.detail.value as Section)} aria-label="Seção">
            <IonSegmentButton value="accounts"><IonLabel>Contas</IonLabel></IonSegmentButton>
            <IonSegmentButton value="cards"><IonLabel>Cartões</IonLabel></IonSegmentButton>
            <IonSegmentButton value="categories"><IonLabel>Categorias</IonLabel></IonSegmentButton>
            <IonSegmentButton value="salaries"><IonLabel>Salários</IonLabel></IonSegmentButton>
          </IonSegment>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <div className="page-narrow">
          {current.loading && <LoadingList rows={4} />}
          {!current.loading && current.rows.length === 0 && <EmptyState title="Nada cadastrado ainda" />}
          <IonList inset lines="full">
            {current.rows.map((r) => (
              <IonItem key={r.key} button detail onClick={r.open}>
                <IonLabel>
                  <h3>{r.title}</h3>
                  {r.detail && <p>{r.detail}</p>}
                </IonLabel>
              </IonItem>
            ))}
          </IonList>
          <div className="ion-padding-horizontal">
            <IonButton expand="block" fill="outline" onClick={() => setEditing({ kind: section } as Editing)}>
              <IonIcon slot="start" icon={add} aria-hidden="true" /> Adicionar
            </IonButton>
          </div>
          {section === 'categories' && (
            <IonNote className="ion-padding muted" style={{ display: 'block' }}>
              Renomear uma categoria atualiza os lançamentos e o orçamento. Categorias em uso não podem ser excluídas.
            </IonNote>
          )}
          {section === 'accounts' && (
            <IonNote className="ion-padding muted" style={{ display: 'block' }}>
              Renomear uma conta atualiza os lançamentos e salários dela.
            </IonNote>
          )}
        </div>

        <IonModal isOpen={!!editing} onDidDismiss={() => setEditing(null)}>
          {editing && <Editor editing={editing} accounts={accounts.data ?? []} onDone={() => setEditing(null)} />}
        </IonModal>
      </IonContent>
    </IonPage>
  );
}

const TITLES: Record<Section, [string, string]> = {
  accounts: ['Nova conta', 'Editar conta'],
  cards: ['Novo cartão', 'Editar cartão'],
  categories: ['Nova categoria', 'Editar categoria'],
  salaries: ['Novo salário', 'Editar salário'],
};

function Editor({ editing, accounts, onDone }: { editing: Editing; accounts: Schemas['AccountDto'][]; onDone: () => void }) {
  const notify = useNotify();
  const [alert] = useIonAlert();
  const saveAccount = useSaveReference<Schemas['AccountDto']>('accounts');
  const saveCard = useSaveReference<Schemas['CardDto']>('cards');
  const saveCategory = useSaveReference<Schemas['CategoryDto']>('categories');
  const saveSalary = useSaveSalary();
  const delAccount = useDeleteReference('accounts');
  const delCard = useDeleteReference('cards');
  const delCategory = useDeleteReference('categories');
  const delSalary = useDeleteSalary();

  const item = editing.item as Record<string, unknown> | undefined;
  const [name, setName] = useState(String(item?.name ?? ''));
  const [type, setType] = useState(String(item?.type ?? 'Banco'));
  const [bank, setBank] = useState(String(item?.bank ?? ''));
  const [closingDay, setClosingDay] = useState(String(item?.closingDay ?? ''));
  const [dueDay, setDueDay] = useState(String(item?.dueDay ?? ''));
  const [day, setDay] = useState(String(item?.day ?? ''));
  const [amount, setAmount] = useState(item?.amount ? toInputValue(String(item.amount)) : '');
  const [account, setAccount] = useState(String(item?.account ?? accounts[0]?.name ?? ''));
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const isNew = !editing.item;
  const validDay = (d: string) => /^\d+$/.test(d) && Number(d) >= 1 && Number(d) <= 31;

  async function run(action: () => Promise<unknown>, message: string) {
    setBusy(true);
    setError(null);
    try {
      await action();
      notify(message);
      onDone();
    } catch (err) {
      setError(err instanceof ApiError
        ? Object.values(err.fieldErrors)[0] ?? err.message
        : 'Não foi possível salvar.');
    } finally {
      setBusy(false);
    }
  }

  function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!name.trim()) return setError('Informe o nome.');
    const oldName = editing.kind !== 'salaries' ? (editing.item as { name: string } | undefined)?.name : undefined;
    switch (editing.kind) {
      case 'accounts':
        return run(() => saveAccount.mutateAsync({ name: oldName, body: { name: name.trim(), type } }), 'Conta salva');
      case 'categories':
        return run(() => saveCategory.mutateAsync({ name: oldName, body: { name: name.trim() } }), 'Categoria salva');
      case 'cards':
        if (!bank.trim()) return setError('Informe o banco.');
        if (!validDay(closingDay) || !validDay(dueDay)) return setError('Dias de fechamento e vencimento entre 1 e 31.');
        return run(() => saveCard.mutateAsync({
          name: oldName, body: { name: name.trim(), bank: bank.trim(), closingDay: Number(closingDay), dueDay: Number(dueDay) },
        }), 'Cartão salvo');
      case 'salaries': {
        const value = parseMoneyInput(amount);
        if (!validDay(day)) return setError('Dia do pagamento entre 1 e 31.');
        if (!value) return setError('Informe o valor.');
        if (!account) return setError('Escolha a conta.');
        return run(() => saveSalary.mutateAsync({
          id: editing.item?.id ?? null, name: name.trim(), day: Number(day), amount: value, account,
        }), 'Salário salvo');
      }
    }
  }

  function confirmDelete() {
    const label = String(item?.name ?? '');
    alert({
      header: `Excluir ${label}?`,
      buttons: [
        { text: 'Cancelar', role: 'cancel' },
        {
          text: 'Excluir', role: 'destructive',
          handler: () => {
            switch (editing.kind) {
              case 'accounts': return void run(() => delAccount.mutateAsync(label), 'Conta excluída');
              case 'cards': return void run(() => delCard.mutateAsync(label), 'Cartão excluído');
              case 'categories': return void run(() => delCategory.mutateAsync(label), 'Categoria excluída');
              case 'salaries': return void run(() => delSalary.mutateAsync(editing.item!.id!), 'Salário excluído');
            }
          },
        },
      ],
    });
  }

  return (
    <>
      <IonHeader>
        <IonToolbar>
          <IonTitle>{TITLES[editing.kind][isNew ? 0 : 1]}</IonTitle>
          <IonButtons slot="end"><IonButton onClick={onDone}>Fechar</IonButton></IonButtons>
        </IonToolbar>
      </IonHeader>
      <IonContent>
        <form className="page-narrow" onSubmit={submit} noValidate>
          <IonList inset lines="full">
            <IonItem>
              <IonInput label="Nome" aria-label="Nome" labelPlacement="stacked" value={name} maxlength={100}
                        onIonInput={(e) => setName(e.detail.value ?? '')} />
            </IonItem>
            {editing.kind === 'accounts' && (
              <IonItem>
                <IonSelect data-testid="account-type" label="Tipo" labelPlacement="stacked" interface="action-sheet"
                           cancelText="Cancelar" value={type} onIonChange={(e) => setType(e.detail.value)}>
                  {[...new Set([...ACCOUNT_TYPES, type])].map((t) => <IonSelectOption key={t} value={t}>{t}</IonSelectOption>)}
                </IonSelect>
              </IonItem>
            )}
            {editing.kind === 'cards' && (
              <>
                <IonItem>
                  <IonInput label="Banco" aria-label="Banco" labelPlacement="stacked" value={bank}
                            onIonInput={(e) => setBank(e.detail.value ?? '')} />
                </IonItem>
                <IonItem>
                  <IonInput label="Dia do fechamento" aria-label="Dia do fechamento" labelPlacement="stacked" type="number"
                            inputmode="numeric" value={closingDay} onIonInput={(e) => setClosingDay(e.detail.value ?? '')} />
                </IonItem>
                <IonItem>
                  <IonInput label="Dia do vencimento" aria-label="Dia do vencimento" labelPlacement="stacked" type="number"
                            inputmode="numeric" value={dueDay} onIonInput={(e) => setDueDay(e.detail.value ?? '')} />
                </IonItem>
              </>
            )}
            {editing.kind === 'salaries' && (
              <>
                <IonItem>
                  <IonInput label="Valor" aria-label="Valor do salário" labelPlacement="stacked" inputmode="decimal"
                            value={amount} onIonInput={(e) => setAmount(e.detail.value ?? '')} />
                </IonItem>
                <IonItem>
                  <IonInput label="Dia do pagamento" aria-label="Dia do pagamento" labelPlacement="stacked" type="number"
                            inputmode="numeric" value={day} onIonInput={(e) => setDay(e.detail.value ?? '')} />
                </IonItem>
                <IonItem>
                  <IonSelect data-testid="salary-account" label="Conta" labelPlacement="stacked" interface="action-sheet"
                             cancelText="Cancelar" value={account} onIonChange={(e) => setAccount(e.detail.value)}>
                    {accounts.map((a) => <IonSelectOption key={a.name} value={a.name}>{a.name}</IonSelectOption>)}
                  </IonSelect>
                </IonItem>
              </>
            )}
          </IonList>
          {error && <IonText color="danger" className="field-error" role="alert">{error}</IonText>}
          <div className="ion-padding">
            <IonButton type="submit" expand="block" size="large" disabled={busy}>
              {busy ? <IonSpinner name="dots" /> : 'Salvar'}
            </IonButton>
            {!isNew && (
              <IonButton expand="block" fill="clear" color="danger" onClick={confirmDelete} disabled={busy}>
                Excluir
              </IonButton>
            )}
          </div>
        </form>
      </IonContent>
    </>
  );
}
