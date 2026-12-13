import { VERBOSE_PAYMENT_TYPES, type VerbosePaymentType } from '@/common/const';
import type { FormattedCategory } from '@/common/types';
import { findFormattedCategoryById } from '@/stores/categories/helpers';
import {
  TRANSACTION_TYPES,
  type AccountModel,
  type CreateTransactionTemplateBody,
  type RecordId,
  type TransactionTemplateModel,
} from '@bt/shared/types';
import { ref } from 'vue';

import type { TemplateFormMode } from '../../composables/use-transaction-templating';

/** Mirrors the backend's `name` schema, so a seeded name never fails validation on arrival. */
export const NAME_MAX_LENGTH = 100;
// Leaves room for the " 2"-style suffix `buildUniqueName` appends.
const SEEDED_NAME_MAX_LENGTH = NAME_MAX_LENGTH - 4;

const buildUniqueName = ({ base, existingNames }: { base: string; existingNames: readonly string[] }) => {
  const seed = base.slice(0, SEEDED_NAME_MAX_LENGTH).trim();
  if (!seed) return '';
  const taken = new Set(existingNames.map((name) => name.toLowerCase()));
  if (!taken.has(seed.toLowerCase())) return seed;
  let suffix = 2;
  while (taken.has(`${seed} ${suffix}`.toLowerCase())) suffix += 1;
  return `${seed} ${suffix}`;
};

type TemplateSeed = Omit<CreateTransactionTemplateBody, 'name'>;

export const editsExistingTemplate = (mode: TemplateFormMode) => mode === 'edit' || mode === 'update';

/** Owns persisted values and the discard comparison, without modal or mutation lifecycle. */
export function useTemplateFormDraft() {
  const emptyTemplateForm = () => ({
    name: '',
    transactionType: TRANSACTION_TYPES.expense,
    account: null as AccountModel | null,
    keepAccount: true,
    amount: null as number | null,
    noAmount: true,
    category: null as FormattedCategory | null,
    payeeId: null as string | null,
    tagIds: [] as string[],
    paymentType: null as VerbosePaymentType | null,
    note: '',
    originalCurrencyCode: null as string | null,
  });

  const form = ref(emptyTemplateForm());

  const seedFrom = ({
    source,
    sourceAccounts,
    categories,
  }: {
    source: TemplateSeed;
    sourceAccounts: readonly AccountModel[];
    categories: FormattedCategory[];
  }) => {
    const account = source.accountId ? (sourceAccounts.find((item) => item.id === source.accountId) ?? null) : null;

    form.value.transactionType = source.transactionType;
    form.value.account = account;
    form.value.keepAccount = source.accountId == null;
    form.value.amount = source.amount ?? null;
    form.value.noAmount = source.amount == null;
    form.value.category = source.categoryId ? findFormattedCategoryById(categories, source.categoryId) : null;
    form.value.payeeId = source.payeeId ?? null;
    form.value.tagIds = [...(source.tagIds ?? [])];
    form.value.paymentType = VERBOSE_PAYMENT_TYPES.find((item) => item.value === source.paymentType) ?? null;
    form.value.note = source.note ?? '';
    form.value.originalCurrencyCode = source.originalCurrencyCode ?? null;
  };

  const buildPayload = (): CreateTransactionTemplateBody => {
    const accountId = form.value.keepAccount ? null : (form.value.account?.id ?? null);
    const note = form.value.note.trim();

    return {
      name: form.value.name.trim(),
      transactionType: form.value.transactionType,
      accountId,
      amount: accountId === null || form.value.noAmount ? null : form.value.amount,
      categoryId: form.value.category?.id ?? null,
      payeeId: (form.value.payeeId as RecordId | null) ?? null,
      paymentType: form.value.paymentType?.value ?? null,
      note: note || null,
      originalCurrencyCode: form.value.originalCurrencyCode,
      tagIds: [...form.value.tagIds].sort() as RecordId[],
    };
  };

  const resetDraft = ({
    mode,
    template,
    initial,
    existingNames,
    sourceAccounts,
    categories,
    lookupPayeeName,
  }: {
    mode: TemplateFormMode;
    template?: TransactionTemplateModel | null;
    initial?: TemplateSeed | null;
    existingNames: readonly string[];
    sourceAccounts: readonly AccountModel[];
    categories: FormattedCategory[];
    lookupPayeeName: (id: RecordId) => string | undefined;
  }) => {
    const source = initial ?? template ?? null;
    form.value = emptyTemplateForm();
    if (source) seedFrom({ source, sourceAccounts, categories });
    if (editsExistingTemplate(mode)) {
      form.value.name = template?.name ?? '';
    } else if (mode !== 'new') {
      const payeeName = initial?.payeeId ? lookupPayeeName(initial.payeeId) : null;
      form.value.name = buildUniqueName({ base: (payeeName ?? initial?.note ?? '').trim(), existingNames });
    }
  };

  const initialFormSnapshot = ref('');
  const clearBaseline = () => {
    initialFormSnapshot.value = '';
  };
  const captureBaseline = () => {
    initialFormSnapshot.value = JSON.stringify(buildPayload());
  };
  const hasUnsavedChanges = () =>
    Boolean(initialFormSnapshot.value) && JSON.stringify(buildPayload()) !== initialFormSnapshot.value;

  return { form, resetDraft, buildPayload, clearBaseline, captureBaseline, hasUnsavedChanges };
}
