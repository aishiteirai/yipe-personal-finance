import { useEffect, useMemo, useState } from 'react';
import {
  IonButton, IonChip, IonInput, IonItem, IonLabel, IonList, IonSegment, IonSegmentButton, IonSelect,
  IonSelectOption, IonSpinner, IonText,
} from '@ionic/react';
import { ApiError, type Schemas } from '../api/client';
import { useAccounts, useCards, useCategories, useCreateTransaction, useUpdateTransaction } from '../api/hooks';
import { todayIso } from '../lib/dates';
import { parseMoneyInput, toInputValue } from '../lib/money';
import { lastChoice, rememberChoice } from '../lib/prefs';
import { usesCategory, type Transaction, type TransactionType } from '../lib/transactions';

/** Os quatro tipos do dia a dia ficam no topo; os demais em "Outros". */
const MAIN_TYPES: { value: TransactionType; label: string }[] = [
  { value: 'DEBIT', label: 'Débito/Pix' },
  { value: 'CREDIT', label: 'Crédito' },
  { value: 'VR', label: 'VR' },
  { value: 'INCOME', label: 'Entrada' },
];
const OTHER_TYPES: { value: TransactionType; label: string }[] = [
  { value: 'INVESTMENT', label: 'Investimento' },
  { value: 'RESERVE', label: 'Reserva' },
  { value: 'INVOICE_PAYMENT', label: 'Pagamento de fatura' },
  { value: 'ADJUSTMENT_INCOME', label: 'Ajuste de entrada' },
  { value: 'ADJUSTMENT_EXPENSE', label: 'Ajuste de saída' },
];

interface Props {
  /** Lançamento a editar; sem ele, o formulário cria um novo. */
  initial?: Transaction;
  onSaved?: (message: string) => void;
}

type Errors = Partial<Record<'amount' | 'description' | 'account' | 'date' | 'form', string>>;

export function TransactionForm({ initial, onSaved }: Props) {
  const editing = !!initial;
  const accounts = useAccounts();
  const cards = useCards();
  const categories = useCategories();
  const create = useCreateTransaction();
  const update = useUpdateTransaction();

  const [type, setType] = useState<TransactionType>(initial?.type ?? 'DEBIT');
  const [amount, setAmount] = useState(initial ? toInputValue(initial.amount) : '');
  const [description, setDescription] = useState(initial?.description ?? '');
  const [date, setDate] = useState(initial?.date ?? todayIso());
  const [account, setAccount] = useState(initial?.account ?? lastChoice('DEBIT').account ?? '');
  const [category, setCategory] = useState<string | null>(initial?.category ?? lastChoice('DEBIT').category ?? null);
  const [installments, setInstallments] = useState(1);
  const [errors, setErrors] = useState<Errors>({});

  const isCard = type === 'CREDIT';
  const accountOptions = useMemo(
    () => (isCard ? (cards.data ?? []).map((c) => c.name) : (accounts.data ?? []).map((a) => a.name)),
    [isCard, cards.data, accounts.data],
  );

  // Ao trocar o tipo num lançamento novo, sugere a última conta/categoria usada com aquele tipo.
  function changeType(next: TransactionType) {
    setType(next);
    if (editing) return;
    const last = lastChoice(next);
    setAccount(last.account ?? '');
    setCategory(last.category ?? null);
    setInstallments(1);
  }

  // Conta lembrada que não existe mais (ou ainda não carregou): escolhe a primeira opção.
  useEffect(() => {
    if (accountOptions.length && !accountOptions.includes(account)) {
      const vr = type === 'VR' ? accounts.data?.find((a) => /vr|refei/i.test(`${a.type} ${a.name}`))?.name : undefined;
      setAccount(vr ?? accountOptions[0]);
    }
  }, [accountOptions, account, type, accounts.data]);

  const saving = create.isPending || update.isPending;

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const parsed = parseMoneyInput(amount);
    const next: Errors = {};
    if (!parsed) next.amount = 'Informe um valor maior que zero.';
    if (!description.trim()) next.description = 'Descreva o lançamento.';
    if (!account) next.account = isCard ? 'Escolha o cartão.' : 'Escolha a conta.';
    if (!date) next.date = 'Informe a data.';
    setErrors(next);
    if (Object.keys(next).length) return;

    const cat = usesCategory(type) ? category : null;
    try {
      if (editing) {
        await update.mutateAsync({
          id: initial!.id,
          body: { type, date, amount: parsed!, description: description.trim(), account, category: cat ?? undefined },
        });
        onSaved?.('Lançamento atualizado');
      } else {
        const body: Schemas['CreateTransaction'] = {
          type, date, amount: parsed!, description: description.trim(), account, category: cat ?? undefined,
        };
        if (isCard && installments > 1) body.recurrence = { kind: 'INSTALLMENTS', months: installments };
        await create.mutateAsync(body);
        rememberChoice(type, account, cat);
        setAmount('');
        setDescription('');
        setInstallments(1);
        onSaved?.(installments > 1 ? `Compra lançada em ${installments}x` : 'Lançamento salvo');
      }
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors({ ...(err.fieldErrors as Errors), form: Object.keys(err.fieldErrors).length ? undefined : err.message });
      } else {
        setErrors({ form: 'Não foi possível salvar.' });
      }
    }
  }

  const otherSelected = OTHER_TYPES.some((t) => t.value === type);

  return (
    <form onSubmit={submit} noValidate className="tx-form">
      <IonSegment
        scrollable
        value={otherSelected ? undefined : type}
        onIonChange={(e) => e.detail.value && changeType(e.detail.value as TransactionType)}
        aria-label="Tipo de lançamento"
      >
        {MAIN_TYPES.map((t) => (
          <IonSegmentButton key={t.value} value={t.value}>
            <IonLabel>{t.label}</IonLabel>
          </IonSegmentButton>
        ))}
      </IonSegment>

      <div className="amount-field">
        <span className="amount-prefix">R$</span>
        <IonInput
          aria-label="Valor"
          inputmode="decimal"
          placeholder="0,00"
          value={amount}
          onIonInput={(e) => setAmount(e.detail.value ?? '')}
          className={errors.amount ? 'ion-invalid ion-touched' : ''}
          autofocus={!editing}
        />
      </div>
      {errors.amount && <IonText color="danger" className="field-error">{errors.amount}</IonText>}

      <IonList inset lines="full">
        <IonItem>
          <IonInput
            label="Descrição"
            aria-label="Descrição"
            labelPlacement="stacked"
            placeholder="Ex.: Almoço, Uber, Mercado"
            value={description}
            maxlength={255}
            autocapitalize="sentences"
            onIonInput={(e) => setDescription(e.detail.value ?? '')}
            errorText={errors.description}
            className={errors.description ? 'ion-invalid ion-touched' : ''}
          />
        </IonItem>
        <IonItem>
          <IonSelect
            data-testid="account"
            label={isCard ? 'Cartão' : 'Conta'}
            labelPlacement="stacked"
            interface="action-sheet"
            cancelText="Cancelar"
            value={account}
            placeholder="Escolha…"
            onIonChange={(e) => setAccount(e.detail.value)}
          >
            {accountOptions.map((name) => <IonSelectOption key={name} value={name}>{name}</IonSelectOption>)}
          </IonSelect>
        </IonItem>
        {errors.account && <IonText color="danger" className="field-error">{errors.account}</IonText>}
        <IonItem>
          <IonInput
            label="Data"
            aria-label="Data"
            labelPlacement="stacked"
            type="date"
            value={date}
            onIonInput={(e) => setDate(e.detail.value ?? '')}
          />
        </IonItem>
        {isCard && !editing && (
          <IonItem>
            <IonSelect
              data-testid="installments"
              label="Parcelas"
              labelPlacement="stacked"
              interface="action-sheet"
            cancelText="Cancelar"
              value={installments}
              onIonChange={(e) => setInstallments(Number(e.detail.value))}
            >
              <IonSelectOption value={1}>À vista</IonSelectOption>
              {Array.from({ length: 23 }, (_, i) => i + 2).map((n) => (
                <IonSelectOption key={n} value={n}>{n}x</IonSelectOption>
              ))}
            </IonSelect>
          </IonItem>
        )}
        <IonItem>
          <IonSelect
            data-testid="other-types"
            label="Outros tipos"
            labelPlacement="stacked"
            interface="action-sheet"
            cancelText="Cancelar"
            value={otherSelected ? type : null}
            placeholder="Investimento, fatura, ajuste…"
            onIonChange={(e) => e.detail.value && changeType(e.detail.value as TransactionType)}
          >
            {OTHER_TYPES.map((t) => <IonSelectOption key={t.value} value={t.value}>{t.label}</IonSelectOption>)}
          </IonSelect>
        </IonItem>
      </IonList>

      {usesCategory(type) && (
        <div className="category-chips" role="radiogroup" aria-label="Categoria">
          {(categories.data ?? []).map((c) => (
            <IonChip
              key={c.name}
              role="radio"
              aria-checked={category === c.name ? 'true' : 'false'}
              outline={category !== c.name}
              color={category === c.name ? 'primary' : undefined}
              onClick={() => setCategory(category === c.name ? null : c.name)}
            >
              {c.name}
            </IonChip>
          ))}
        </div>
      )}

      {errors.form && <IonText color="danger" className="field-error" role="alert">{errors.form}</IonText>}

      <div className="ion-padding">
        <IonButton type="submit" expand="block" size="large" disabled={saving}>
          {saving ? <IonSpinner name="dots" /> : editing ? 'Salvar alterações' : 'Salvar'}
        </IonButton>
      </div>
    </form>
  );
}
