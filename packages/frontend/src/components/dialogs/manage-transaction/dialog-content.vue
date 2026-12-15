<script lang="ts" setup>
import CurrencyChip from '@/components/common/currency-chip.vue';
import { loadTransactionById } from '@/api/transactions';
import { OUT_OF_WALLET_ACCOUNT_MOCK } from '@/common/const';
import type { FormattedCategory } from '@/common/types';
import { isMacPlatform } from '@/common/utils/platform';
import { findFormattedCategoryById } from '@/stores/categories/helpers';
import { captureException } from '@/lib/sentry';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import TransactionTimeLabel from './components/transaction-time-label.vue';
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import OptionalRemoveButton from './components/optional-remove-button.vue';
import CategorySelectField from '@/components/fields/category-select-field.vue';
import FieldLabel from '@/components/fields/components/field-label.vue';
import PayeeSelectField from '@/components/fields/payee-select-field.vue';
import DateField from '@/components/fields/date-field.vue';
import InputField from '@/components/fields/input-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import LayoutCollapse from '@/components/common/layout-collapse.vue';
import PaymentMethodDialog from '@/components/fields/payment-method-dialog.vue';
import TagSelectField from '@/components/fields/tag-select-field.vue';
import TextareaField from '@/components/fields/textarea-field.vue';
import { Button } from '@/components/lib/ui/button';
import HintIcon from '@/components/common/hint-icon.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { Switch } from '@/components/lib/ui/switch';
import { cn } from '@/lib/utils';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { useNotificationCenter } from '@/components/notification-center';
import { useCurrencyName, useFormatCurrency } from '@/composable/formatters';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import { formatUIAmount } from '@/js/helpers';
import { flattenCategories } from '@/pages/import-export/utils/flatten-categories';
import { ROUTES_NAMES } from '@/routes/constants';
import { useAccountsStore } from '@/stores/accounts';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useCurrenciesStore } from '@/stores/currencies';
import { useTagsStore } from '@/stores/tags';
import { useUserStore } from '@/stores/user';
import {
  isDedicatedFlowAccountCategory,
  isTwoLegTransfer,
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type AccountModel,
  type CurrencyModel,
  type TransactionLocation,
  type TransactionModel,
} from '@bt/shared/types';
import { createReusableTemplate, useEventListener } from '@vueuse/core';
import EntryCanvas from '@/ui-next/transactions/EntryCanvas.vue';
import EntryAmount from '@/ui-next/transactions/EntryAmount.vue';
import EntryTypePicker from '@/ui-next/transactions/EntryTypePicker.vue';
import {
  CommandIcon,
  CopyIcon,
  ClipboardPasteIcon,
  ChevronDownIcon,
  CornerDownLeftIcon,
  ExternalLinkIcon,
  CalendarClockIcon,
  InfoIcon,
  PlusIcon,
  LayersIcon,
  LocateIcon,
  MapIcon,
  MapPinIcon,
  SplitIcon,
  Trash2Icon,
  XIcon,
} from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { DialogTitle } from 'reka-ui';
import { computed, nextTick, onBeforeMount, onMounted, onUnmounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRoute } from 'vue-router';

import AccountField from './components/account-field.vue';
import AttachmentsSection from './components/attachments-section.vue';
import FormRow from './components/form-row.vue';
import DestinationPanel from './components/destination-panel.vue';
import LinkTransactionSection from './components/link-transaction-section.vue';
import PlannedToggle from './components/planned-toggle.vue';
import PlannedUnlockHint from './components/planned-unlock-hint.vue';
import PortfolioLinkedView from './components/portfolio-linked-view.vue';
import VehicleLinkedView from './components/vehicle-linked-view.vue';
import VentureLinkedView from './components/venture-linked-view.vue';
import MarkAsRefundField from './components/mark-as-refund/mark-as-refund-field.vue';
import AmountWithCurrencyField from './components/amount-with-currency-field.vue';
import LabelPill from './components/label-pill.vue';
import LocationPickerDialog from './components/location-picker-dialog.vue';
import PaymentLegsField from './components/payment-legs-field.vue';
import SplitDialog from './components/split-dialog.vue';
import TypeSelector from './components/type-selector.vue';
import TemplateFormDialog from './components/templates/template-form-dialog.vue';
import TemplatesDrawer from './components/templates/templates-drawer.vue';
import TemplatesPanel from './components/templates/templates-panel.vue';
import { openCreateTransactionDialog } from '@/composable/global-state/create-transaction-dialog';
import { useAccountAccess } from '@/composable/use-account-access';
import { useAccountDropdownPrefs } from '@/composable/use-account-dropdown-prefs';
import { useAccountCategories } from '@/composable/data-queries/categories';
import { usePortfolios } from '@/composable/data-queries/portfolios';

import {
  getRefundInfo,
  useDeleteTransaction,
  useSubmitTransaction,
  useTransferFormLogic,
  useUnlinkTransactions,
} from './composables';
import type { TransferDestinationType } from './composables/transfer-form';
import { useCreateCategoryReconciliation } from './composables/use-create-category-reconciliation';
import { useDefaultPaymentType } from './composables/use-default-payment-type';
import { useTransactionValidation } from './composables/use-transaction-validation';
import { useTransferLoanPayment } from './composables/use-transfer-loan-payment';
import { useTransactionDetails } from './composables/use-transaction-details';
import { useFieldReveal } from './composables/use-field-reveal';
import { useDetailReveal } from './composables/use-detail-reveal';
import { useOptionalFields } from './composables/use-optional-fields';
import { useMultiAccountEditor } from './composables/use-multi-account-editor';
import { useOriginalAmountSuggestion } from './composables/use-original-amount-suggestion';
import { useOptionalFieldRemoval } from './composables/use-optional-field-removal';
import { formToCreateMorePrefill } from './utils/form-to-create-more-prefill';
import { formToDuplicatePrefill } from './utils/form-to-duplicate-prefill';
import { canDuplicateTransaction } from './utils/can-duplicate-transaction';
import { useTransactionDraftState } from './composables/use-transaction-draft-state';
import { resolveAccountPaymentType } from './utils/resolve-account-payment-type';
import { captureHydratedTransferPair, type HydratedTransferPair } from './utils/prepare-transfer-metadata-update';
import { useTransactionTemplating } from './composables/use-transaction-templating';
import { useAutoTagApply } from '@/composable/use-auto-tag-apply';
import { useUserSettings } from '@/composable/data-queries/user-settings';

import {
  canDeleteTransaction,
  hasMissingRequiredTransactionFields,
  getUnlistedCategoryIds,
  isPaymentTransaction,
  isConnectedAccount,
  isTxEditableAsManual,
  isTransactionSourceAmountDisabled,
  prepopulateForm,
} from './helpers';
import { FORM_TYPES, type TransactionPrefill, UI_FORM_STRUCT } from './types';
import { isPaymentLegIncomplete, sumPaymentRows } from './utils/payment-legs';

defineOptions({
  name: 'record-form',
});

interface CreateRecordModalProps {
  transaction?: TransactionModel;
  oppositeTransaction?: TransactionModel;
  /** Creation-mode starting values, laid over the form defaults. */
  prefill?: TransactionPrefill;
  /** Creation-mode files uploaded to the new row right after it is created. */
  initialAttachments?: File[];
  /** "Create more" toggle; left undefined, the host can't keep the dialog open and the toggle is hidden. */
  createMore?: boolean;
}

const props = withDefaults(defineProps<CreateRecordModalProps>(), {
  transaction: undefined,
  oppositeTransaction: undefined,
  prefill: undefined,
  initialAttachments: () => [],
  createMore: undefined,
});

// Keep `transaction` as the user-facing primary tx (set by useManageTransactionDialog
// — for external transfers, this is always the external side). Form-data mapping
// (which side is "from"/"to") is handled in prepopulateForm based on transactionType,
// so we no longer swap the props.
const transaction = computed(() => props.transaction);
const oppositeTransaction = computed(() => props.oppositeTransaction);

const emit = defineEmits<{
  'close-modal': [];
  committed: [];
  deleted: [];
  /** A user-initiated close must pass through the host's unsaved-changes guard. */
  'request-close': [];
  created: [result: { transaction: TransactionModel | undefined; attachmentsFailed: boolean }];
  'update:createMore': [value: boolean];
  /** Saved and staying open: the host remounts this content with `prefill` for the next entry. */
  'keep-open': [payload: { prefill: TransactionPrefill }];
}>();
const closeModal = () => {
  emit('close-modal');
};
const requestCloseModal = () => emit('request-close');

const isPortfolioLinkedView = computed(
  () => !!props.transaction && props.transaction.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio,
);

const isVentureLinkedView = computed(
  () => !!props.transaction && props.transaction.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_venture,
);

const route = useRoute();
const { t } = useI18n();
watch(() => route.path, closeModal);

const { baseCurrency, currenciesMap, systemCurrencies } = storeToRefs(useCurrenciesStore());
const {
  accounts: allAccounts,
  accountsRecord,
  isAccountsFetched,
  txTargetableAccountsActiveFirst,
  txTargetableSourceAccountsActiveFirst,
  plannedTargetableAccountsActiveFirst,
} = storeToRefs(useAccountsStore());

// Vehicle balance-adjustments are reused `transfer_out_wallet` rows on a
// vehicle-category account. Editing them in this generic dialog would let the
// user desync amount/date from Vehicle.valueAnchor (which the override service
// keeps in sync). Lock the form and bounce them to the vehicle detail page.
const isVehicleLinkedView = computed(() => {
  if (!props.transaction) return false;
  if (props.transaction.transferNature !== TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) return false;
  const account = accountsRecord.value[props.transaction.accountId];
  return account?.accountCategory === ACCOUNT_CATEGORIES.vehicle;
});
const { formattedCategories, categoriesMap } = storeToRefs(useCategoriesStore());
const isMac = isMacPlatform();
const { user: currentUser } = storeToRefs(useUserStore());
const tagsStore = useTagsStore();
// Load tags when the dialog opens
tagsStore.loadTags();

const isMobileView = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);

const isFormCreation = computed(() => !props.transaction);
const mobileDetailsOpen=ref(false);
const { defaultPaymentType } = useDefaultPaymentType();

const form = ref<UI_FORM_STRUCT>({
  amount: null,
  account: null,
  toAccount: null,
  toPortfolio: null,
  portfolioCashAlreadyReflected: false,
  targetAmount: null,
  category: formattedCategories.value[0] ?? null,
  time: new Date(),
  paymentType: defaultPaymentType.value,
  note: undefined,
  externalUrl: undefined,
  externalReference: undefined,
  latitude: undefined,
  longitude: undefined,
  type: FORM_TYPES.expense,
  refundedByTxs: undefined,
  refundsTx: undefined,
  tagIds: [],
  payeeId: null,
  categoryUserTouched: false,
  isPlanned: false,
  originalAmount: null,
  originalCurrency: null,
});

watch(
  () => form.value.account,
  (account) => {
    if (!isFormCreation.value || form.value.paymentTypeUserTouched) return;
    form.value.paymentType = resolveAccountPaymentType({ account, fallback: defaultPaymentType.value });
  },
);

// PayeeField → category auto-fill (one-shot) + tag auto-apply.
// The form is unaware whether the category was set by the user or by Payee
// auto-fill; mark `categoryUserTouched` whenever the user opens the picker so
// later Payee selections respect their intent. The Payee's explicit default
// wins; the top (most-used) category is a fallback so users who never set
// defaults still get a useful suggestion.
//
// Tags use a different model — see `useAutoTagApply`. In edit mode its
// trackers start empty, so the row's saved tags count as manual: a payee or
// category change only adds, never removes. Prepopulation sets `payeeId` and
// `category` without going through the clear path, consistent with that.
const formTagIds = computed({
  get: () => form.value.tagIds ?? [],
  set: (value: string[]) => {
    form.value.tagIds = value;
  },
});
const { apply: applyAutoTags, reset: resetAutoTagTracking } = useAutoTagApply({
  tagIds: formTagIds,
  sources: {
    payee: () => form.value.payeeId,
    category: () => form.value.category?.id,
  },
  // Transfers carry no category.
  suspended: { category: () => form.value.type === FORM_TYPES.transfer },
});
const applyCategoryTags = ({ category }: { category: FormattedCategory | null }) => {
  if (!category) return;
  applyAutoTags({ source: 'category', autoTagIds: category.defaultTagIds });
};
const handlePayeeSelected = ({
  defaultCategoryId,
  topCategoryId,
  defaultTagIds,
  defaultLocation,
}: {
  payeeId: string;
  defaultCategoryId: string | null;
  topCategoryId: string | null;
  defaultTagIds: string[];
  defaultLocation: TransactionLocation | null;
}) => {
  applyAutoTags({ source: 'payee', autoTagIds: defaultTagIds });

  if (defaultLocation && !isLocationFilled.value) {
    form.value.latitude = defaultLocation.latitude;
    form.value.longitude = defaultLocation.longitude;
  }

  if (form.value.categoryUserTouched) return;
  const targetId = defaultCategoryId ?? topCategoryId;
  if (!targetId) return;
  const match = findFormattedCategoryById(effectiveFormattedCategories.value, targetId);
  if (!match) return;
  form.value.category = match;
  applyCategoryTags({ category: match });
};
const handleCategoryPicked = (category: FormattedCategory | null) => {
  form.value.categoryUserTouched = true;
  applyCategoryTags({ category });
};

const transferDestinationType = ref<TransferDestinationType>('account');

const { data: portfolios } = usePortfolios();

const { addInfoNotification, addErrorNotification, addSuccessNotification } = useNotificationCenter();

const {
  isInitialRefundsDataLoaded,
  initialRefundsFormSlice,
  hasInAppRefundLinks,
  isRefundsLoadFailed,
  hasExternalRefundLink,
  savedRefundShares,
  isRefundSharesOverAssigned,
  isOriginalRefundsOverriden,
  refundTransactionsTypeBasedOnFormType,
} = getRefundInfo({
  initialTransaction: props.transaction,
  form,
  onRefundLinkCleared: () => {
    addInfoNotification(t('dialogs.manageTransaction.markAsRefund.linkRemovedOnTypeChange'));
  },
});

const linkedTransaction = ref<TransactionModel | null>(null);

// Split dialog state
const isSplitDialogOpen = ref(false);

const hasSplits = computed(() => form.value.splits && form.value.splits.length > 0);

const {
  isMultiAccount,
  lastPaymentLegs,
  hasUsedMultiAccount,
  isSavedMultiAccount,
  hasLinkedPaymentLegs,
  showLegErrors,
  confirmDisableMultiAccountOpen,
  setPaymentLegs,
  disableMultiAccount,
  toggleMultiAccount,
} = useMultiAccountEditor({ form, transaction, isEditableAsManual: () => isEditableAsManual.value });

const splitsTotal = computed(() => {
  if (!form.value.splits) return 0;
  return form.value.splits.reduce((sum, split) => sum + (split.amount ?? 0), 0);
});

const isRecordExternal = computed(() => {
  if (!transaction.value) return false;
  // Check the account type, not the transaction type
  // A system transaction in a monobank account should be treated as external
  const account = accountsRecord.value[transaction.value.accountId];
  return (account && account.type !== ACCOUNT_TYPES.system) ?? false;
});
const isOppositeTxExternal = computed(() => {
  if (!oppositeTransaction.value) return false;
  // Check the account type, not the transaction type
  // A system transaction in a monobank account should be treated as external
  const account = accountsRecord.value[oppositeTransaction.value.accountId];
  return (account && account.type !== ACCOUNT_TYPES.system) ?? false;
});
// If record is external (and not a transfer), the account field will be disabled,
// so we need to preselect the account. For transfer cases, prepopulateForm fills
// form.account based on which side is the source – bypassing this preselection.
watch(
  () => isRecordExternal.value,
  (value) => {
    if (!value) return;
    if (transaction.value?.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) return;
    if (isTwoLegTransfer(transaction.value?.transferNature)) return;

    nextTick(() => {
      if (transaction.value && accountsRecord.value[transaction.value.accountId]) {
        form.value.account = accountsRecord.value[transaction.value.accountId]!;
      }
    });
  },
  { immediate: true },
);

const pendingAttachments = ref<File[]>(props.initialAttachments);

const isCreateMoreAvailable = computed(() => isFormCreation.value && props.createMore !== undefined);
let shouldKeepOpen = false;
let isHandedOffToNextEntry = false;
const hasPersisted = ref(false);
const closeAfterCommit = () => {
  hasPersisted.value = true;
  emit('committed');
  closeModal();
};

const submitMutation = useSubmitTransaction({
  onSuccess: ({ created, attachmentsFailed }) => {
    hasPersisted.value = true;
    // Emitted for every creation submit: only a plain creation answers with the new row, and a
    // listener that prefilled the form needs to know when it did not get one.
    if (isFormCreation.value) emit('created', { transaction: created, attachmentsFailed: Boolean(attachmentsFailed) });
    emit('committed');
    if (shouldKeepOpen) {
      addSuccessNotification(t('dialogs.manageTransaction.form.createMore.createdToast'));
      isHandedOffToNextEntry = true;
      emit('keep-open', { prefill: formToCreateMorePrefill({ form: form.value, now: new Date() }) });
      return;
    }
    closeModal();
  },
});
const unlinkMutation = useUnlinkTransactions({ onSuccess: closeAfterCommit });
const deleteMutation = useDeleteTransaction({
  onSuccess: () => {
    emit('deleted');
    closeAfterCommit();
  },
});
const isDeleteConfirmOpen = ref(false);

const isLoading = computed(
  () => submitMutation.isPending.value || unlinkMutation.isPending.value || deleteMutation.isPending.value,
);

// Resolve the account whose share state drives auth + category routing. In edit mode
// it's the tx's parent account (immutable in this dialog); in create mode it's whatever
// the user has currently picked in the account-field.
const resolvedAccountId = computed(() => {
  if (transaction.value) return transaction.value.accountId;
  return form.value.account?.id ?? null;
});
const resolvedAccount = computed(() =>
  resolvedAccountId.value != null ? accountsRecord.value[resolvedAccountId.value] : undefined,
);
const {
  share: accountShare,
  isSharedWithCaller: isAccountSharedWithCaller,
  canMutateTx,
} = useAccountAccess(resolvedAccount);

const sharedAccountCategories = useAccountCategories({
  accountId: () => resolvedAccountId.value ?? undefined,
  enabled: isAccountSharedWithCaller,
});

const effectiveFormattedCategories = computed(() =>
  isAccountSharedWithCaller.value ? sharedAccountCategories.formatted.value : formattedCategories.value,
);
const effectiveCategoriesMap = computed(() =>
  isAccountSharedWithCaller.value ? sharedAccountCategories.map.value : categoriesMap.value,
);

// Treat both success and error as terminal so a failed fetch unblocks the form (the
// composable surfaces the error via toast). Without the `isError` branch, prepopulation
// would hang and the dialog would render a permanently-blank edit form on transient
// network failures.
const isCategoriesReady = computed(
  () =>
    !isAccountSharedWithCaller.value ||
    sharedAccountCategories.isSuccess.value ||
    sharedAccountCategories.isError.value,
);
// Until a shared account's categories load, the selected category may belong to another owner.
const isSubmitBlocked = computed(() => isFormCreation.value && !isCategoriesReady.value);
const hasRequiredMissing = computed(() =>
  hasMissingRequiredTransactionFields({
    form: form.value,
    isMultiAccount: isMultiAccount.value,
    hasLinkedTransaction: !!linkedTransaction.value,
  }),
);

const canMutateCurrentTx = computed(() => canMutateTx(transaction.value, currentUser.value?.id));

// Lazy server-side write-access check, used only when the parent account isn't in the
// caller's local `accountsRecord` — typically when the row is visible via a tracker
// share but the account itself isn't shared with the caller. `useAccountAccess` can't
// decide that case (it has nothing to read), and the bulk list path intentionally
// skips `canEdit` to keep common reads cheap. Returns `null` until resolved.
const isAccountLocallyKnown = computed(() => {
  if (!transaction.value) return true;
  return !!accountsRecord.value[transaction.value.accountId];
});
const lazyCanEdit = ref<boolean | null>(null);
watch(
  transaction,
  async (tx) => {
    lazyCanEdit.value = null;
    if (!tx) return;
    if (isAccountLocallyKnown.value) return;
    try {
      const detail = await loadTransactionById({ id: tx.id });
      // Pessimistic default: only unlock the form when the server explicitly says
      // `canEdit: true`. A null detail (caller had no read claim) or a missing field
      // both fall through to read-only — submitting under uncertainty would 403.
      lazyCanEdit.value = detail?.canEdit === true;
    } catch (error) {
      // Form degrades to read-only on failure — the visible state change tells the
      // user the form is locked. Sentry capture surfaces transient failures (auth
      // expiry, server crash, network drop) so ops can distinguish them from a real
      // permission denial. A toast would be noisy on flaky networks.
      lazyCanEdit.value = false;
      captureException({ error, context: { source: 'lazyCanEditProbe', transactionId: tx.id } });
    }
  },
  { immediate: true },
);

// Read-only when the row is editable in principle (some claim) but the lazy check has
// either resolved to "no write" or is still in flight. While loading, we prefer the
// pessimistic "details" view so the user doesn't see an edit button flicker, then
// disappear. For account-locally-known txs we trust the synchronous local check.
const isReadOnly = computed(() => {
  if (!transaction.value) return false;
  if (isAccountLocallyKnown.value) return false;
  if (lazyCanEdit.value === null) return true;
  return !lazyCanEdit.value;
});
const isMutable = computed(() => canMutateCurrentTx.value && !isReadOnly.value);

const hasPrepopulated = ref(false);
let hydratedTransferPair: HydratedTransferPair | undefined;
const isFormFieldsDisabled = computed(() => isLoading.value || !hasPrepopulated.value || !isMutable.value);

const currentTxType = computed(() => form.value.type);

const isTransferTx = computed(() => currentTxType.value === FORM_TYPES.transfer);

const { data: userSettings } = useUserSettings();
// A shared account lists its owner's categories, which the caller's own settings don't describe.
const unlistedCategoryIds = computed(() =>
  isAccountSharedWithCaller.value || userSettings.value?.ui?.transactionForm?.filterCategoriesByType === false
    ? undefined
    : getUnlistedCategoryIds({
        categories: formattedCategories.value,
        incomeCategoryIds: userSettings.value?.incomeCategoryIds,
        isIncome: currentTxType.value === FORM_TYPES.income,
      }),
);

// The Loan pill only narrows the picker to loan accounts; the backend stamps transfer_to_loan from the destination's accountCategory.
const isLoanDestination = computed(() => isTransferTx.value && transferDestinationType.value === 'loan');

const loanDestinationAccounts = computed(() =>
  txTargetableAccountsActiveFirst.value.filter((item) => item.accountCategory === ACCOUNT_CATEGORIES.loan),
);

// Transfer kind is frozen on a live pair (backend rejects relabeling) – switching
// the pill mid-edit would 422. Lock it; unlink the transfer first to change destination type.
const isDestinationTypeLocked = computed(() => isTwoLegTransfer(transaction.value?.transferNature));

const {
  isTargetFieldVisible,
  isTargetAmountFieldDisabled,
  targetCurrency,
  fromAccountFieldDisabled,
  toAccountFieldDisabled,
  transferDestinationAccounts,
} = useTransferFormLogic({
  form,
  isTransferTx,
  isRecordExternal,
  isOppositeTxExternal,
  transaction: transaction.value,
  oppositeTransaction: oppositeTransaction.value,
  linkedTransaction,
  transferDestinationType,
});

// TODO:
// 1. Tx creation, validate that refAmount is less than refund refAmount. Use useFormValidation for
// that
// 2. When tx is opened, fetch refund, if there's any. For refund keep "Refund of", for base
// call it "Refunded by"
// 3. When editing, validate refAmount in the same way

const isEditableAsManual = computed(() =>
  isTxEditableAsManual({ transaction: transaction.value, isRecordExternal: isRecordExternal.value }),
);

const isAmountFieldDisabled = computed(() =>
  isTransactionSourceAmountDisabled({
    isEditableAsManual: isEditableAsManual.value,
    isTransferTx: isTransferTx.value,
    transactionType: transaction.value?.transactionType,
    sourceAccountId: form.value.account?.id,
    hasLinkedTransaction: !!linkedTransaction.value,
  }),
);

// Only the bank sync confirms a plan on a connected account, so edit mode keeps the
// toggle interactive solely for manual-account plans: turning it off books the money
// for real on save. Plans on accounts shared *with* the caller belong to the owner only.
const isSavedManualPlanTogglable = computed(
  () =>
    !isFormCreation.value &&
    Boolean(transaction.value?.isPlanned) &&
    transaction.value?.accountType === ACCOUNT_TYPES.system &&
    !isAccountSharedWithCaller.value,
);

// Loan and vehicle balances are recomputed by replaying transactions, and plans on
// accounts shared *with* the caller belong to the owner only.
const isPlannedToggleVisible = computed(() => {
  if (!isFormCreation.value) return isSavedManualPlanTogglable.value;
  if (isTransferTx.value) return false;
  if (isAccountSharedWithCaller.value) return false;
  // The toggle is what unlocks bank-connected accounts in the picker, so an empty picker
  // must not hide it. Only a user with no accounts at all has nothing to plan against.
  if (!allAccounts.value?.length) return false;
  const account = resolvedAccount.value;
  if (!account) return true;
  return !isDedicatedFlowAccountCategory(account.accountCategory);
});

const isPlannedBadgeVisible = computed(
  () => !isFormCreation.value && Boolean(form.value.isPlanned) && !isSavedManualPlanTogglable.value,
);

// Real transactions on a bank-connected account come from the sync, so the account picker
// only offers those once the row is a plan.
const isSelectedAccountConnected = computed(() => {
  const account = resolvedAccount.value;
  if (!account) return false;
  return isConnectedAccount({ account });
});

const nonTransferSourceAccounts = computed(() =>
  form.value.isPlanned ? plannedTargetableAccountsActiveFirst.value : txTargetableSourceAccountsActiveFirst.value,
);

const hasConnectedAccountsToOffer = computed(() =>
  plannedTargetableAccountsActiveFirst.value.some((account) => account.type !== ACCOUNT_TYPES.system),
);

// Turning the mode off strands both fields it had unlocked, so the tooltip warns before
// the click rather than explaining the empty account afterwards. In edit mode the toggle
// means "the money actually moved", which deserves its own wording.
const plannedTooltipOverride = computed(() => {
  if (!isFormCreation.value) return t('dialogs.manageTransaction.form.plannedConfirmTooltip');
  return isSelectedAccountConnected.value
    ? t('dialogs.manageTransaction.form.plannedConnectedAccountTooltip')
    : undefined;
});

watch(isPlannedToggleVisible, (isVisible) => {
  // Edit mode: visibility only shifts while shared-account access resolves; the saved
  // flag must survive that, so only creation-mode account switches reset it.
  if (!isFormCreation.value) return;
  if (isVisible || !form.value.isPlanned) return;
  form.value.isPlanned = false;
  addInfoNotification(t('dialogs.manageTransaction.form.plannedUnavailableNotification'));
});

// In edit mode `isPlanned` mirrors the saved row, so nothing here may touch it. The accounts
// store resolves the account after mount, and stamping the flag on an already-saved
// bank-synced row makes the update fail.
watch(isSelectedAccountConnected, (isConnected) => {
  if (!isFormCreation.value) return;
  if (!isConnected || !isPlannedToggleVisible.value) return;
  form.value.isPlanned = true;
});

// A future date is legitimate on a planned row, and plain rows in the wild already carry
// them, so only a date the user edits after unchecking gets validated.
const isDateUserTouched = ref(false);
const wasPlannedUnchecked = ref(false);
const usesLiveTransactionTime = computed(
  () => isFormCreation.value && !form.value.isPlanned && !isDateUserTouched.value && !props.prefill?.time,
);

// Turning the mode off (or losing it to a type switch) strands the two things it had
// unlocked: a connected account the picker no longer offers, and a future date. Clear both
// so the user re-picks deliberately instead of submitting a shape the backend rejects.
watch(
  () => form.value.isPlanned,
  (isPlanned, wasPlanned) => {
    if (isPlanned) return;
    if (wasPlanned) wasPlannedUnchecked.value = true;

    if (isSelectedAccountConnected.value) {
      form.value.account = null;
    }

    if (form.value.time && form.value.time.getTime() > Date.now()) {
      form.value.time = new Date();
    }
  },
);

// Keep planned-mode changes out of the numeric field's focus path. Turning a
// schedule off must never open the Android keyboard unexpectedly.
const setPlannedMode = (value: boolean) => {
  if (value && usesLiveTransactionTime.value) form.value.time = new Date();
  form.value.isPlanned = value;
  if (!value && isMobileView.value) {
    void nextTick().then(() => {
      requestAnimationFrame(() => {
        const focused = document.activeElement;
        if (focused instanceof HTMLInputElement && focused.inputMode === 'decimal') focused.blur();
      });
    });
  }
};

const isPastDateRequired = computed(
  () => wasPlannedUnchecked.value && isDateUserTouched.value && !form.value.isPlanned,
);

const isCurrenciesDifferent = computed(() => {
  if (!form.value.account || !form.value.toAccount) return false;

  return form.value.account.currencyCode !== form.value.toAccount.currencyCode;
});

const currencyCode = computed(() => form.value.account?.currencyCode ?? baseCurrency.value?.currencyCode);

const { formatAmountByCurrencyCode } = useFormatCurrency();
const {
  loanOverpayMax,
  isLoanOverpayCheckActive,
  wouldOverdrawLoanSource,
  isPreAnchorLoanPayment,
  prefillLoanTargetAmount,
  exchangeRates,
} = useTransferLoanPayment({
  form,
  accountsRecord,
  transaction,
  oppositeTransaction,
  isLoanDestination,
  isCurrenciesDifferent,
});

watch(transferDestinationType, (type, prev) => {
  if (type === 'portfolio') {
    form.value.toAccount = null;
    return;
  }
  // Auto-pick first loan on switch to 'loan' unless already selected (edit prepop runs first).
  // Clear toAccount on exit so a loan selection doesn't leak into the account picker.
  form.value.toPortfolio = null;
  form.value.portfolioCashAlreadyReflected = false;
  if (type === 'loan' && prev !== 'loan') {
    if (form.value.toAccount?.accountCategory !== ACCOUNT_CATEGORIES.loan) {
      form.value.toAccount = loanDestinationAccounts.value[0] ?? null;
    }
  } else if (prev === 'loan' && type !== 'loan') {
    form.value.toAccount = null;
  }
});

watch(
  () => [currentTxType.value, linkedTransaction.value],
  ([txType, isLinked], [prevTxType]) => {
    if (txType !== FORM_TYPES.transfer) {
      transferDestinationType.value = 'account';
      form.value.toPortfolio = null;
      form.value.portfolioCashAlreadyReflected = false;
    }
    if (transaction.value) {
      // If it's a transaction coming from props it means user currectly edits the form.
      // When switching between transfer type and others we need to keep consistent fields
      // fulfillment
      const { amount, transactionType, accountId, transferNature } = transaction.value;

      if (isLinked) {
        form.value.amount = amount;
        form.value.account = accountsRecord.value[accountId] ?? null;
      } else if (txType === FORM_TYPES.transfer) {
        if (transactionType === TRANSACTION_TYPES.income) {
          form.value.targetAmount = amount;
          form.value.amount = null;

          form.value.toAccount = accountsRecord.value[accountId] ?? null;
          form.value.account = null;

          if (transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) {
            form.value.account = OUT_OF_WALLET_ACCOUNT_MOCK;
          } else if (oppositeTransaction.value) {
            // Restore the source (expense) side from the opposite transaction so the
            // form keeps the previously known source values (e.g. when re-entering
            // transfer mode after toggling income → transfer for an external income tx).
            form.value.amount = oppositeTransaction.value.amount;
            form.value.account = accountsRecord.value[oppositeTransaction.value.accountId] ?? null;
          }
        }
      } else if (prevTxType === FORM_TYPES.transfer) {
        if (transactionType === TRANSACTION_TYPES.income) {
          form.value.amount = amount;
          form.value.targetAmount = null;

          form.value.account = accountsRecord.value[accountId] ?? null;
          form.value.toAccount = null;
        }
      }
    }
  },
);

// In transfer mode, when source and destination accounts share the same currency,
// mirror the missing side from the populated one. Covers the income → transfer
// edit flow where `amount` starts empty after the user picks a source account.
watch(
  () => [form.value.account?.currencyCode, form.value.toAccount?.currencyCode] as const,
  ([fromCurrency, toCurrency]) => {
    if (!isTransferTx.value) return;
    if (!fromCurrency || !toCurrency) return;
    if (fromCurrency !== toCurrency) return;

    if (form.value.amount == null && form.value.targetAmount != null) {
      form.value.amount = form.value.targetAmount;
    } else if (form.value.targetAmount == null && form.value.amount != null) {
      form.value.targetAmount = form.value.amount;
    }
  },
);

const {
  isFormValid,
  getFieldErrorMessage,
  touchField,
  amountErrorMessage,
  categoryErrorMessage,
  paymentTypeErrorMessage,
  targetAmountErrorMessage,
  timeErrorMessage,
  noteErrorMessage,
  externalUrlErrorMessage,
  externalReferenceErrorMessage,
  latitudeErrorMessage,
  longitudeErrorMessage,
} = useTransactionValidation({
  form,
  t,
  formatAmountByCurrencyCode,
  loanOverpayMax,
  isAmountFieldDisabled,
  isTargetFieldVisible,
  isTargetAmountFieldDisabled,
  isCurrenciesDifferent,
  isLoanOverpayCheckActive,
  isPreAnchorLoanPayment,
  isTransferTx,
  isLoanDestination,
  isEditableAsManual,
  isPastDateRequired,
});

const onAmountBlur = () => {
  touchField('form.amount');
  prefillLoanTargetAmount();
};

const { formatCurrencyLabel } = useCurrencyName();
const currencyOptionLabel = (item: CurrencyModel) =>
  formatCurrencyLabel({ code: item.code, fallbackName: item.currency });

const { isOriginalAmountSuggestVisible, suggestedOriginalAmount, applySuggestedOriginalAmount } =
  useOriginalAmountSuggestion({ form, isFormFieldsDisabled });

const onDateUpdate = (value: Date) => {
  isDateUserTouched.value = true;
  if (value.getTime() === form.value.time?.getTime()) return;
  form.value.time = value;
  touchField('form.time');
};

// Rates load async – fill the loan target once they arrive, but only if still empty so a manual entry isn't clobbered.
watch(exchangeRates, () => {
  if (form.value.targetAmount != null) return;
  prefillLoanTargetAmount();
});

const submit = ({ keepOpen = false }: { keepOpen?: boolean } = {}) => {
  if (isLoading.value || hasPersisted.value || isSubmitBlocked.value) return;
  touchField('form.amount');
  touchField('form.targetAmount');
  touchField('form.time');
  touchField('form.category');
  touchField('form.paymentType');
  touchField('form.note');
  touchField('form.externalUrl');
  touchField('form.externalReference');

  if (!isFormValid('form')) return;
  if (
    form.value.paymentLegs?.some((leg) =>
      isPaymentLegIncomplete({
        leg,
        mainCurrencyCode: form.value.account?.currencyCode,
      }),
    )
  ) {
    showLegErrors.value = true;
    return;
  }
  if (isRefundSharesOverAssigned.value) return;

  shouldKeepOpen = isCreateMoreAvailable.value && (keepOpen || Boolean(props.createMore));
  submitMutation.mutate({
    form: usesLiveTransactionTime.value ? { ...form.value, time: new Date() } : form.value,
    isFormCreation: isFormCreation.value,
    isTransferTx: isTransferTx.value,
    isCurrenciesDifferent: isCurrenciesDifferent.value,
    isOriginalRefundsOverriden: isOriginalRefundsOverriden.value,
    isRecordExternal: isRecordExternal.value,
    transaction: transaction.value,
    oppositeTransaction: oppositeTransaction.value,
    hydratedTransferPair:
      transferDestinationType.value === 'account' && !isRefundsLoadFailed.value ? hydratedTransferPair : undefined,
    linkedTransaction: linkedTransaction.value,
    pendingAttachments: pendingAttachments.value,
  });
};

const unlinkTransactions = () => {
  if (!transaction.value) return;
  unlinkMutation.mutate({
    transferIds: [transaction.value.transferId],
  });
};

const canDelete = computed(() =>
  canDeleteTransaction({
    transaction: transaction.value,
    oppositeTransaction: oppositeTransaction.value,
    accounts: accountsRecord.value,
    canMutate: isMutable.value,
  }),
);

const isMultiAccountPillDisabled = computed(
  () =>
    isFormFieldsDisabled.value ||
    (!isMultiAccount.value &&
      (Boolean(form.value.isPlanned) || hasSplits.value || isRefundLinked.value || isAccountSharedWithCaller.value)),
);
const sourceAccounts = computed(() =>
  isTransferTx.value ? txTargetableSourceAccountsActiveFirst.value : nonTransferSourceAccounts.value,
);
const showAccountHeader = computed(
  () => isMobileView.value || Boolean(form.value.account) || sourceAccounts.value.length > 0,
);
const sourceAccountLabel = computed(() => {
  if (isMultiAccount.value) return paymentLegsLabel.value;
  if (isTransferTx.value && !linkedTransaction.value) return t('dialogs.manageTransaction.form.fromAccountLabel');
  return t('dialogs.manageTransaction.form.accountLabel');
});
const paymentLegsLabel = computed(() =>
  currentTxType.value === FORM_TYPES.income
    ? t('dialogs.manageTransaction.form.paymentLegs.receivedIntoLabel')
    : t('dialogs.manageTransaction.form.paymentLegs.paidFromLabel'),
);
const paymentLegsHint = computed(() => {
  if (!isEditableAsManual.value) return t('dialogs.manageTransaction.form.paymentLegs.syncedHint');
  if (isSavedMultiAccount.value) return t('dialogs.manageTransaction.form.paymentLegs.editHint');
  return undefined;
});
const isDeleteBlockedByPayment = computed(
  () => !!transaction.value && isMutable.value && isPaymentTransaction({ transaction: transaction.value }),
);

const deleteTransactionHandler = () => {
  if (!canDelete.value) return;
  deleteMutation.mutate({
    transactionId: transaction.value!.id,
  });
};

const selectTransactionType = (type: FORM_TYPES, disabled = false) => {
  if (disabled || type === form.value.type) return;
  const pristineCreation = isFormCreation.value && initialFormFingerprint.value === trackedFormFingerprint();
  // A template pins a type, so a type change drops the pill but keeps what the user is
  // looking at: restoring the snapshot would undo the fields they came here to edit.
  if (templating.applied.value && type !== form.value.type) templating.detach();
  form.value.type = type;
  if (pristineCreation) {
    void nextTick(() => {
      initialFormFingerprint.value = trackedFormFingerprint();
    });
  }
};

// Stores element that was focused before modal was opened, to then focus it back
// when modal will be closed
const previouslyFocusedElement = ref(document.activeElement);

const [DefineMoreOptions, ReuseMoreOptions] = createReusableTemplate();
const [DefineDateField, ReuseDateField] = createReusableTemplate();
const [DefinePaymentType, ReusePaymentType] = createReusableTemplate();
const [DefinePayee, ReusePayee] = createReusableTemplate();
const [DefineQuickType, ReuseQuickType] = createReusableTemplate();
const [DefineAccountControls,ReuseAccountControls]=createReusableTemplate();
const [DefineCategoryControls,ReuseCategoryControls]=createReusableTemplate();
const [DefineEntryDialogs,ReuseEntryDialogs]=createReusableTemplate();
const [DefineConfirmations,ReuseConfirmations]=createReusableTemplate();
const [DefineMultiAccountPill, ReuseMultiAccountPill] = createReusableTemplate();

const { isEnabled: isOptionalFieldEnabled } = useOptionalFields();

// Snapshot: the host clears its prefill on close, while this content stays mounted through the exit animation.
const initialPrefill = props.prefill;

const isAttachmentsAvailable = computed(() => !!transaction.value?.id || !form.value.toPortfolio);
const isLocationFilled = computed(() => form.value.latitude != null || form.value.longitude != null);

const isRefundAvailable = computed(
  () => !isTransferTx.value && !isAccountSharedWithCaller.value && !isMultiAccount.value && !form.value.isPlanned,
);
const isRefundLinked = computed(() => !!(form.value.refundsTx?.length || form.value.refundedByTxs?.length));
// The field is hidden then, so a kept link would be submitted unseen and its errors could not be shown.
watch(isRefundAvailable, (isAvailable) => {
  if (isAvailable) return;
  const emptyValue = hasInAppRefundLinks.value ? null : undefined;
  if (form.value.refundsTx?.length) form.value.refundsTx = emptyValue;
  if (form.value.refundedByTxs?.length) form.value.refundedByTxs = emptyValue;
});
const refundFieldRef = ref<InstanceType<typeof MarkAsRefundField> | null>(null);

const moreOptionsRef = ref<HTMLElement | null>(null);
const { isAddDetailOpen, selectDetail, restoreDetailFocus, onReveal, revealOptionalField, cancelPendingReveal } =
  useDetailReveal({ isMobileView });

const {
  shown: shownFields,
  chips: addFieldChips,
  hide: hideOptionalField,
} = useFieldReveal({
  form,
  hasPendingAttachments: () => pendingAttachments.value.length > 0,
  isMobileView,
  isSavedTransaction: () => !!transaction.value?.id,
  isTransferTx,
  isLoanDestination,
  isAttachmentsAvailable,
  isRefundAvailable: () => isRefundAvailable.value && !isRefundsLoadFailed.value,
  isRefundLinked,
  isOptionalFieldEnabled,
  onLinkRefund: () => refundFieldRef.value!.open(),
  onReveal,
});

const {
  optionalFieldNames,
  pendingOptionalRemoval,
  isOptionalRemovalConfirmOpen,
  visibleExtraFields,
  requestedOptionalName,
  requestOptionalRemoval,
  confirmOptionalRemoval,
} = useOptionalFieldRemoval({ form, pendingAttachments, shownFields, hideOptionalField, isFormFieldsDisabled, t });

const {
  canUseClipboard,
  pasteExternalUrl,
  copyExternalUrl,
  clearExternalUrl,
  externalUrlHref,
  locationMapUrl,
  isLocating,
  useCurrentLocation,
  clearLocation,
  isMapPickerEnabled,
  isLocationPickerOpen,
  locationLabel,
  applyPickedLocation,
} = useTransactionDetails({
  form,
  isFormFieldsDisabled,
  t,
  addErrorNotification,
  addSuccessNotification,
});

// Hydrate the transaction and its saved refund links together. The draft takes its
// baseline when prepopulation completes, so neither request may finish the draft alone.
const { resolveDefaultAccount } = useAccountDropdownPrefs();
const prepopulateIfReady = () => {
  if (hasPrepopulated.value) return;
  // Wait for the first accounts fetch: the query serves `placeholderData: []` until then, and
  // latching on that empty list leaves the account permanently unresolved.
  if (!isAccountsFetched.value || !isInitialRefundsDataLoaded.value) return;
  if (!transaction.value) {
    const accounts = txTargetableSourceAccountsActiveFirst.value;
    // On an account page the open account wins over the favorite one.
    const pageAccount =
      route.name === ROUTES_NAMES.account ? accounts.find((account) => account.id === route.params.id) : undefined;
    form.value.account = pageAccount ?? resolveDefaultAccount({ accounts });
    Object.assign(form.value, initialPrefill);
    form.value.paymentType =
      initialPrefill?.paymentType ??
      resolveAccountPaymentType({ account: form.value.account, fallback: defaultPaymentType.value });
    form.value.paymentTypeUserTouched = !!initialPrefill?.paymentType;
    // Keeps the payee auto-fill from replacing a prefilled category.
    form.value.categoryUserTouched = !!initialPrefill?.category;
    // A prefilled category arrives with the tag list its source already settled on.
    if (!initialPrefill?.category) applyCategoryTags({ category: form.value.category });
  } else {
    if (!isCategoriesReady.value) return;
    const data = prepopulateForm({
      transaction: transaction.value,
      oppositeTransaction: oppositeTransaction.value,
      accounts: accountsRecord.value,
      categories: effectiveCategoriesMap.value,
      formattedCategories: effectiveFormattedCategories.value,
      systemCurrencies: systemCurrencies.value,
    });
    if (data) {
      form.value = { ...data, ...initialRefundsFormSlice.value };
      hydratedTransferPair = captureHydratedTransferPair({
        transaction: transaction.value,
        oppositeTransaction: oppositeTransaction.value,
        form: form.value,
      });
    }
  }
  // A loan destination switches the picker to the Loan pill so it matches the account.
  if (form.value.toAccount?.accountCategory === ACCOUNT_CATEGORIES.loan) {
    transferDestinationType.value = 'loan';
  }
  hasPrepopulated.value = true;
};

const prepopulatedBeforeMount = ref(false);
// Only the ordinary mobile creation flow, with the original readiness
// guards. Edit, route-account defaults and prefilled sessions keep the
// established hydration path. Avoid rendering placeholder values first.
onBeforeMount(() => {
  if (!isMobileView.value || !isFormCreation.value || props.prefill || route.name === ROUTES_NAMES.account) return;
  prepopulateIfReady();
  prepopulatedBeforeMount.value = hasPrepopulated.value;
});
onMounted(prepopulateIfReady);
watch([isCategoriesReady, isAccountsFetched, isInitialRefundsDataLoaded], prepopulateIfReady);

const amountFieldRef = ref<{focus:()=>void;select:()=>void} | null>(null);
const paymentLegsFieldRef = ref<InstanceType<typeof PaymentLegsField> | null>(null);
const editableAmountFieldRef = computed(() =>
  isMultiAccount.value ? paymentLegsFieldRef.value : amountFieldRef.value,
);

const paymentTotalAmount = computed(() =>
  sumPaymentRows({
    mainAmount: form.value.amount,
    legs: form.value.paymentLegs ?? [],
    mainCurrencyCode: form.value.account?.currencyCode,
  }),
);
const targetAmountFieldRef = ref<InstanceType<typeof FormattedAmountField> | null>(null);
const categoryFieldRef = ref<InstanceType<typeof CategorySelectField> | null>(null);

const templating = useTransactionTemplating({
  session: { form, transferDestinationType, linkedTransaction },
  isFormCreation,
  isReadOnly,
  isFormFieldsDisabled,
  isAccountsFetched,
  isCategoriesReady,
  isAccountSharedWithCaller,
  sourceAccounts: txTargetableSourceAccountsActiveFirst,
  // Templates pin the caller's own categories; the shared-account picker swaps to the owner's set.
  formattedCategories,
  currencyCode,
  resetAutoTagTracking,
  focusAmountField: () => {
    editableAmountFieldRef.value?.focus();
    editableAmountFieldRef.value?.select();
  },
  focusCategoryField: () => categoryFieldRef.value?.focus(),
  submit: () => submit(),
});

// Never submit a category from another owner. Restore the automatic default
// only when the writable account-detail route provided this shared account
// and its scoped categories succeeded; other invalid choices still clear.
useCreateCategoryReconciliation({
  categories: () => effectiveFormattedCategories.value,
  isReady: () => isCategoriesReady.value,
  isCreating: () => isFormCreation.value,
  currentCategory: () => form.value.category,
  containsCategory: (id) => Boolean(effectiveCategoriesMap.value[id]),
  canDefault: () => !isAccountSharedWithCaller.value || (isMutable.value && sharedAccountCategories.isSuccess.value),
  replaceInvalidDefault: () =>
    isAccountSharedWithCaller.value &&
    route.name === ROUTES_NAMES.account &&
    route.params.id === resolvedAccountId.value,
  isCategoryExplicit: () => Boolean(form.value.categoryUserTouched || templating.applied.value),
  setCategory: (category) => {
    form.value.category = category;
    applyCategoryTags({ category });
  },
});

// A default category the current type doesn't list would sit selected yet missing from the picker.
watch(
  unlistedCategoryIds,
  (unlistedIds) => {
    if (!isFormCreation.value || form.value.categoryUserTouched || templating.applied.value) return;
    const selected = form.value.category;
    if (!unlistedIds || !selected || !unlistedIds.has(selected.id)) return;
    form.value.category =
      flattenCategories({ categories: formattedCategories.value }).find((category) => !unlistedIds.has(category.id)) ??
      null;
    applyCategoryTags({ category: form.value.category });
  },
  { immediate: true },
);

const isDuplicateVisible = computed(
  () =>
    !isFormCreation.value &&
    isMutable.value &&
    hasPrepopulated.value &&
    canDuplicateTransaction({
      transferNature: transaction.value?.transferNature,
      form: form.value,
      transferDestinationType: transferDestinationType.value,
      hasLockedLeg: !!linkedTransaction.value || isRecordExternal.value || isOppositeTxExternal.value,
      hasOppositeTransaction: !!oppositeTransaction.value,
      sourceAccounts: txTargetableSourceAccountsActiveFirst.value,
      plannedAccounts: plannedTargetableAccountsActiveFirst.value,
      destinationAccounts: transferDestinationAccounts.value,
    }),
);

const isDuplicateConfirmOpen = ref(false);
const duplicate = () => {
  if (isFormFieldsDisabled.value) return;
  const prefill = formToDuplicatePrefill({ form: form.value, now: new Date() });
  isHandedOffToNextEntry = true;
  closeModal();
  // Lets the host start closing this dialog first, so the two don't fight over scroll lock and focus.
  nextTick(() => openCreateTransactionDialog({ prefill }));
};

// On document so keys pressed inside portaled pickers count, and the browser's bookmark shortcut never fires here.
useEventListener(document, 'keydown', (event: KeyboardEvent) => {
  const isDuplicateHotkey =
    event.code === 'KeyD' && (event.metaKey || event.ctrlKey) && !event.shiftKey && !event.altKey;
  if (!isDuplicateHotkey || isFormCreation.value) return;
  event.preventDefault();
  if (isDuplicateVisible.value) isDuplicateConfirmOpen.value = true;
});

const onKeydown = (event: KeyboardEvent) => {
  const isCreateMoreHotkey = event.key === 'Enter' && (event.metaKey || event.ctrlKey) && event.shiftKey;
  if (isCreateMoreHotkey && isCreateMoreAvailable.value) {
    event.preventDefault();
    if (!isFormFieldsDisabled.value) submit({ keepOpen: true });
    return;
  }
  templating.onKeydown(event);
};

const { trackedFormFingerprint, initialFormFingerprint, isEditUnchanged, hasUnsavedChanges, isSaving } =
  useTransactionDraftState({
    form,
    transferDestinationType,
    linkedTransaction,
    pendingAttachments,
    hasPrepopulated,
    isFormCreation,
    isReadOnly,
    hasPersisted,
    isLoading,
  });
// These child dialogs have no authority until first requested. Keep them mounted
// after the first open so exit, focus restoration and draft state remain unchanged.
const splitVisited=ref(false);
const templateVisited=ref(false);
watch(isSplitDialogOpen,open=>{if(open)splitVisited.value=true});
watch(templating.editor.isOpen,open=>{if(open)templateVisited.value=true});

// Keep each confirmation's first-open authority in the existing state.
// Once opened, leave its primitive mounted through exit and subsequent opens.
const mountOnFirstOpen = (open: Readonly<{ value: boolean }>) => {
  const visited = ref(open.value);
  watch(() => open.value, (value) => {
    if (value) visited.value = true;
  }, { flush: 'sync' });
  return visited;
};
const templateApplyVisited = mountOnFirstOpen(templating.isApplyConfirmOpen);
const duplicateConfirmVisited = mountOnFirstOpen(isDuplicateConfirmOpen);
const multiAccountConfirmVisited = mountOnFirstOpen(confirmDisableMultiAccountOpen);
const optionalRemovalConfirmVisited = mountOnFirstOpen(isOptionalRemovalConfirmOpen);

defineExpose({
  focusAmount: () => (isAmountFieldDisabled.value ? targetAmountFieldRef.value : editableAmountFieldRef.value)?.focus(),
  hasUnsavedChanges,
  isSaving,
});

onUnmounted(() => {
  // The next entry's content (Create more remount or the duplicate's Add dialog) takes over focus.
  if (isHandedOffToNextEntry) return;
  // A remounted entry captured document.body or a detached node; Reka returns focus to the trigger then.
  const element = previouslyFocusedElement.value;
  if (element && element !== document.body && element.isConnected) (element as HTMLElement).focus();
});
</script>

<template>
  <DefineDateField>
    <div class="ml-auto min-w-0">
      <DateField
        :model-value="form.time"
        :disabled="isFormFieldsDisabled || !isEditableAsManual"
        :label="$t('dialogs.manageTransaction.form.datetimeLabel')"
        animate-error
        :error-message="timeErrorMessage"
        :live-on-open="usesLiveTransactionTime"
        :calendar-options="{ maxDate: form.isPlanned ? undefined : new Date() }"
        @update:model-value="onDateUpdate"
      >
        <template #trigger="{ disabled }">
          <Button
            type="button"
            variant="ghost"
            size="sm"
            class="text-muted-foreground h-auto min-h-11 max-w-full gap-1.5 px-2 text-xs"
            :disabled="disabled"
            data-testid="date-field-calendar-trigger"
          >
            <CalendarClockIcon class="size-4 shrink-0" aria-hidden="true" />
            <TransactionTimeLabel :value="form.time" :live="usesLiveTransactionTime" :compact="isMobileView" />
          </Button>
        </template>
      </DateField>
    </div>
  </DefineDateField>

  <DefineQuickType>
          <div class="nx-entry-type bg-dialog sticky top-0 z-10 pt-1 pb-2" data-transaction-sticky-header :data-nx-stage="isMobileView && isFormCreation ? 2 : 1">
            <type-selector
              :selected-transaction-type="currentTxType"
              :transaction="transaction"
              :account="transaction ? accountsRecord[transaction.accountId] : undefined"
              :disabled="isFormFieldsDisabled"
              :is-transfer-disabled="Boolean(form.isPlanned) || isMultiAccount"
              :transfer-disabled-reason="
                form.isPlanned
                  ? $t('dialogs.manageTransaction.typeSelector.transferDisabledPlanned')
                  : $t('dialogs.manageTransaction.typeSelector.transferDisabledMultiAccount')
              "
              :is-type-locked="isSavedMultiAccount || hasLinkedPaymentLegs"
              class="mb-2"
              @change-tx-type="selectTransactionType"
            />
            <div class="lajur-transaction-mode-copy nx-entry-mode-help relative grid min-h-[2lh] text-xs leading-relaxed">
              <Transition name="lajur-form-copy">
                <p
                  :key="currentTxType"
                  class="text-muted-foreground col-start-1 row-start-1 flex items-start gap-1.5 px-0.5"
                  data-testid="transaction-mode-help"
                  role="note"
                >
                  <InfoIcon class="mt-0.5 size-3.5 shrink-0" />
                  {{
                    $t(
                      currentTxType === FORM_TYPES.expense
                        ? 'dialogs.manageTransaction.typeSelector.expenseHint'
                        : currentTxType === FORM_TYPES.income
                          ? 'dialogs.manageTransaction.typeSelector.incomeHint'
                          : 'dialogs.manageTransaction.typeSelector.transferHint',
                    )
                  }}
                </p>
              </Transition>
            </div>
          </div>
  </DefineQuickType>

  <DefinePayee>
                    <form-row>
                      <payee-select-field
                        v-model="form.payeeId"
                        manage-payees
                        :historical-name="transaction?.payeeNameSnapshot"
                        :label="
                          $t(
                            currentTxType === FORM_TYPES.income
                              ? 'dialogs.manageTransaction.form.incomePayeeLabel'
                              : 'dialogs.manageTransaction.form.expensePayeeLabel',
                          )
                        "
                        :disabled="isFormFieldsDisabled"
                        :account-id="resolvedAccountId"
                        :owner-scoped="isAccountSharedWithCaller"
                        @payee-selected="handlePayeeSelected"
                      />
                    </form-row>
  </DefinePayee>

  <DefinePaymentType>
    <FormRow v-if="!isLoanDestination && !isTransferTx">
      <PaymentMethodDialog
        v-model="form.paymentType"
        :required="isEditableAsManual"
        animate-error
        :error-message="paymentTypeErrorMessage"
        :label="
          currentTxType === FORM_TYPES.income
            ? $t('dialogs.manageTransaction.form.paymentReceiveLabel')
            : $t('dialogs.manageTransaction.form.paymentTypeLabel')
        "
        :disabled="isFormFieldsDisabled || !isEditableAsManual"
        @update:model-value="form.paymentTypeUserTouched = true"
      />
    </FormRow>
  </DefinePaymentType>

  <DefineMultiAccountPill>
    <LabelPill
      data-test="multi-account-toggle"
      :active="isMultiAccount"
      :aria-pressed="isMultiAccount"
      :disabled="isMultiAccountPillDisabled"
      :aria-label="$t('dialogs.manageTransaction.form.paymentLegs.severalAccountsPill')"
      @click="toggleMultiAccount"
    >
      <LayersIcon class="size-3.5" />
      {{ $t('dialogs.manageTransaction.form.paymentLegs.severalAccountsPill') }}
    </LabelPill>
  </DefineMultiAccountPill>

  <!-- Define reusable template for "More Options" section (payment type, note, refund) -->
  <DefineMoreOptions>
    <div ref="moreOptionsRef">
      <p v-if="!isMobileView" class="text-muted-foreground mb-3 text-xs font-medium tracking-[0.16em] uppercase">
        {{ $t('dialogs.manageTransaction.form.moreOptionsButton') }}
      </p>
      <ReusePaymentType v-if="!isMobileView" />
      <FormRow>
        <TextareaField
          v-model="form.note"
          :rows="1"
          :max-rows="3"
          :placeholder="$t('dialogs.manageTransaction.form.notePlaceholder')"
          :disabled="isFormFieldsDisabled"
          :label="$t('dialogs.manageTransaction.form.noteLabel')"
          animate-error
          :error-message="noteErrorMessage"
          @focusout="touchField('form.note')"
        />
      </FormRow>
      <Transition name="lajur-flow-row" @after-enter="revealOptionalField">
        <div v-if="!isLoanDestination && shownFields.tags" class="lajur-flow-row">
          <div>
            <FormRow data-optional-field="tags">
              <TagSelectField
                v-model="form.tagIds"
                :label="$t('dialogs.manageTransaction.form.tagsLabel')"
                :disabled="isFormFieldsDisabled"
              >
                <template #label-right>
                  <OptionalRemoveButton
                    :label="t(optionalFieldNames.tags)"
                    :disabled="isFormFieldsDisabled"
                    @remove="requestOptionalRemoval('tags')"
                  />
                </template>
              </TagSelectField>
            </FormRow>
          </div>
        </div>
      </Transition>
      <Transition name="lajur-flow-row" @after-enter="revealOptionalField">
        <div v-if="isAttachmentsAvailable && shownFields.attachments" class="lajur-flow-row">
          <div>
            <div data-optional-field="attachments">
              <div class="-mb-1 flex justify-end">
                <OptionalRemoveButton
                  :label="t(optionalFieldNames.attachments)"
                  :disabled="isFormFieldsDisabled"
                  @remove="requestOptionalRemoval('attachments')"
                />
              </div>
              <AttachmentsSection
                v-model:pending="pendingAttachments"
                :transaction-id="transaction?.id"
                :mirror-transaction-id="isTransferTx ? oppositeTransaction?.id : undefined"
                :disabled="isFormFieldsDisabled"
              />
            </div>
          </div>
        </div>
      </Transition>
      <Transition name="lajur-flow-row" @after-enter="revealOptionalField">
        <div v-if="shownFields.externalUrl" class="lajur-flow-row">
          <div>
            <FormRow data-optional-field="externalUrl">
              <InputField
                v-model="form.externalUrl"
                type="url"
                :placeholder="$t('dialogs.manageTransaction.form.externalUrlPlaceholder')"
                :disabled="isFormFieldsDisabled"
                :label="$t('dialogs.manageTransaction.form.externalUrlLabel')"
                error-placement="animated"
                :error-message="externalUrlErrorMessage"
                @blur="touchField('form.externalUrl')"
                non-label-wrapper
                trailing-icon-css-class="gap-0.5 px-1.5"
                class="w-full [&_input]:w-full [&_input]:pr-20"
              >
                <template #iconTrailing>
                  <Transition mode="out-in" name="kasana-feedback">
                    <div v-if="!form.externalUrl?.trim()" key="paste" class="flex items-center">
                      <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.externalUrlPaste')">
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon-sm"
                          :disabled="isFormFieldsDisabled || !canUseClipboard"
                          :aria-label="$t('dialogs.manageTransaction.form.externalUrlPaste')"
                          @click="pasteExternalUrl"
                        >
                          <ClipboardPasteIcon class="size-4" />
                        </Button>
                      </DesktopOnlyTooltip>
                    </div>
                    <div v-else key="actions" class="flex items-center gap-0.5">
                      <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.externalUrlCopy')">
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon-sm"
                          :disabled="!canUseClipboard"
                          :aria-label="$t('dialogs.manageTransaction.form.externalUrlCopy')"
                          @click="copyExternalUrl"
                        >
                          <CopyIcon class="size-4" />
                        </Button>
                      </DesktopOnlyTooltip>
                      <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.externalUrlClear')">
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon-sm"
                          :disabled="isFormFieldsDisabled"
                          :aria-label="$t('dialogs.manageTransaction.form.externalUrlClear')"
                          @click="clearExternalUrl"
                        >
                          <XIcon class="size-4" />
                        </Button>
                      </DesktopOnlyTooltip>
                    </div>
                  </Transition>
                </template>
                <template #label-right>
                  <OptionalRemoveButton
                    :label="t(optionalFieldNames.externalUrl)"
                    :disabled="isFormFieldsDisabled"
                    @remove="requestOptionalRemoval('externalUrl')"
                  />
                </template>
                <template v-if="externalUrlHref" #label-after>
                  <DesktopOnlyTooltip :content="$t('common.transactions.record.externalLinkTooltip')">
                    <a
                      :href="externalUrlHref"
                      target="_blank"
                      rel="noopener noreferrer"
                      :aria-label="$t('common.transactions.record.externalLinkTooltip')"
                      class="hover:text-foreground flex size-5 items-center justify-center"
                    >
                      <ExternalLinkIcon class="size-3.5" />
                    </a>
                  </DesktopOnlyTooltip>
                </template>
              </InputField>
            </FormRow>
          </div>
        </div>
      </Transition>
      <Transition name="lajur-flow-row" @after-enter="revealOptionalField">
        <div v-if="shownFields.externalReference" class="lajur-flow-row">
          <div>
            <FormRow data-optional-field="externalReference">
              <InputField
                v-model="form.externalReference"
                :placeholder="$t('dialogs.manageTransaction.form.externalReferencePlaceholder')"
                :disabled="isFormFieldsDisabled"
                :label="$t('dialogs.manageTransaction.form.externalReferenceLabel')"
                error-placement="animated"
                :error-message="externalReferenceErrorMessage"
                @blur="touchField('form.externalReference')"
                non-label-wrapper
              >
                <template #label-right>
                  <OptionalRemoveButton
                    :label="t(optionalFieldNames.externalReference)"
                    :disabled="isFormFieldsDisabled"
                    @remove="requestOptionalRemoval('externalReference')"
                  />
                </template>
              </InputField>
            </FormRow>
          </div>
        </div>
      </Transition>
      <Transition name="lajur-flow-row" @after-enter="revealOptionalField">
        <div v-if="shownFields.location" class="lajur-flow-row">
          <div>
            <FormRow data-optional-field="location">
              <FieldLabel :label="$t('dialogs.manageTransaction.form.location.label')" only-template>
                <template v-if="locationMapUrl" #label-after>
                  <DesktopOnlyTooltip :content="$t('common.transactions.record.locationTooltip')">
                    <a
                      :href="locationMapUrl"
                      target="_blank"
                      rel="noopener noreferrer"
                      :aria-label="$t('common.transactions.record.locationTooltip')"
                      class="hover:text-foreground flex size-5 items-center justify-center"
                    >
                      <MapPinIcon class="size-3.5" />
                    </a>
                  </DesktopOnlyTooltip>
                </template>
                <template #label-right>
                  <div class="flex items-center gap-1">
                    <OptionalRemoveButton
                      :label="t(optionalFieldNames.location)"
                      :disabled="isFormFieldsDisabled"
                      @remove="requestOptionalRemoval('location')"
                    />
                    <Button
                      type="button"
                      variant="ghost-primary"
                      size="sm"
                      class="h-6 px-2 text-xs"
                      :disabled="isFormFieldsDisabled || isLocating"
                      @click="useCurrentLocation"
                    >
                      <LocateIcon class="size-3.5" />
                      {{ $t('dialogs.manageTransaction.form.location.useCurrent') }}
                    </Button>
                    <DesktopOnlyTooltip
                      v-if="isLocationFilled"
                      :content="$t('dialogs.manageTransaction.form.location.clear')"
                    >
                      <Button
                        type="button"
                        variant="ghost"
                        size="icon-sm"
                        class="size-6"
                        :disabled="isFormFieldsDisabled"
                        :aria-label="$t('dialogs.manageTransaction.form.location.clear')"
                        @click="clearLocation"
                      >
                        <XIcon class="size-3.5" />
                      </Button>
                    </DesktopOnlyTooltip>
                  </div>
                </template>
                <div class="grid grid-cols-[1fr_1fr_auto] gap-2">
                  <InputField
                    v-model="form.latitude"
                    type="number"
                    :placeholder="$t('dialogs.manageTransaction.form.location.latitudePlaceholder')"
                    :aria-label="$t('dialogs.manageTransaction.form.location.latitudePlaceholder')"
                    :disabled="isFormFieldsDisabled"
                    error-placement="animated"
                    :error-message="latitudeErrorMessage"
                    @blur="touchField('form.latitude')"
                  />
                  <InputField
                    v-model="form.longitude"
                    type="number"
                    :placeholder="$t('dialogs.manageTransaction.form.location.longitudePlaceholder')"
                    :aria-label="$t('dialogs.manageTransaction.form.location.longitudePlaceholder')"
                    :disabled="isFormFieldsDisabled"
                    error-placement="animated"
                    :error-message="longitudeErrorMessage"
                    @blur="touchField('form.longitude')"
                  />
                  <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.location.pickOnMap')">
                    <Button
                      type="button"
                      variant="secondary"
                      size="icon"
                      class="size-10 shrink-0 md:size-9"
                      :disabled="isFormFieldsDisabled"
                      :aria-label="$t('dialogs.manageTransaction.form.location.pickOnMap')"
                      @click="isLocationPickerOpen = true"
                    >
                      <MapIcon class="size-4" />
                    </Button>
                  </DesktopOnlyTooltip>
                </div>
                <div v-if="locationLabel" class="text-muted-foreground mt-1.5 flex items-center gap-1 text-xs">
                  <MapPinIcon class="size-3 shrink-0" />
                  <span class="truncate">{{ locationLabel }}</span>
                </div>
              </FieldLabel>
            </FormRow>
          </div>
        </div>
      </Transition>
      <LocationPickerDialog
        v-if="shownFields.location"
        v-model:open="isLocationPickerOpen"
        :latitude="form.latitude"
        :longitude="form.longitude"
        @select="applyPickedLocation"
      />
      <Transition name="lajur-flow-row" @after-enter="revealOptionalField">
        <div v-if="!isTransferTx && shownFields.originalAmount" class="lajur-flow-row">
          <div>
            <FormRow data-optional-field="originalAmount">
              <AmountWithCurrencyField
                v-model:amount="form.originalAmount"
                v-model:currency="form.originalCurrency"
                :currencies="systemCurrencies"
                :option-label="currencyOptionLabel"
                :label="$t('dialogs.manageTransaction.form.originalAmountLabel')"
                :disabled="isFormFieldsDisabled"
                :suggest-visible="isOriginalAmountSuggestVisible"
                :suggested-amount="suggestedOriginalAmount"
                :suggested-date="form.time"
                @apply-suggestion="applySuggestedOriginalAmount"
              >
                <template #label-right>
                  <OptionalRemoveButton
                    :label="t(optionalFieldNames.originalAmount)"
                    :disabled="isFormFieldsDisabled"
                    @remove="requestOptionalRemoval('originalAmount')"
                  />
                </template>
              </AmountWithCurrencyField>
            </FormRow>
          </div>
        </div>
      </Transition>
      <!-- Refund linking on accounts shared *with* the caller isn't supported by the
           backend yet — hide the field rather than offering a button that errors on
           submit. Owner-side shares (`share.isOwner === true`) keep full access. -->
      <div
        v-if="isRefundAvailable"
        :class="cn((isRefundLinked || isRefundsLoadFailed || hasExternalRefundLink) && 'mb-3.5')"
      >
        <MarkAsRefundField
          ref="refundFieldRef"
          v-model:refunds="form.refundsTx"
          v-model:refunded-by="form.refundedByTxs"
          :transaction-id="transaction?.id"
          :is-record-creation="isFormCreation"
          :transaction-type="refundTransactionsTypeBasedOnFormType"
          :disabled="isFormFieldsDisabled || isRefundsLoadFailed"
          :is-load-failed="isRefundsLoadFailed"
          :has-external-link="hasExternalRefundLink"
          :is-there-original-refunds="hasInAppRefundLinks"
          :current-amount="form.amount ? Number(form.amount) : null"
          :current-currency-code="form.account?.currencyCode"
          :current-account-id="form.account?.id"
          :current-time="form.time"
          :saved-refund-shares="savedRefundShares"
          :is-over-assigned="isRefundSharesOverAssigned"
        />
      </div>
      <Popover v-if="addFieldChips.length" v-model:open="isAddDetailOpen" modal>
        <PopoverTrigger as-child>
          <Button
            type="button"
            variant="outline"
            size="sm"
            class="bg-muted/30 mt-1 min-h-11 w-full justify-start gap-2"
          >
            <PlusIcon class="text-muted-foreground size-4" aria-hidden="true" />
            <span>{{ $t('dialogs.manageTransaction.form.addFieldsLabel') }}</span>
            <span v-if="visibleExtraFields" class="text-muted-foreground ml-auto text-xs tabular-nums">
              {{ $t('dialogs.manageTransaction.form.activeExtraFields', visibleExtraFields) }}
            </span>
          </Button>
        </PopoverTrigger>
        <PopoverContent
          dim-backdrop
          align="start"
          class="max-h-[min(55dvh,24rem)] w-max max-w-[calc(100vw-2rem)] overflow-y-auto p-1"
          :aria-label="$t('dialogs.manageTransaction.form.addFieldsLabel')"
          @close-auto-focus="restoreDetailFocus"
        >
          <Button
            v-for="chip in addFieldChips"
            :key="chip.key"
            type="button"
            variant="ghost"
            size="sm"
            class="min-h-11 w-full justify-start gap-2 text-left whitespace-normal"
            :disabled="isFormFieldsDisabled"
            @click="selectDetail(chip.onClick)"
          >
            <component :is="chip.icon" class="text-muted-foreground size-4 shrink-0" aria-hidden="true" />
            <span class="min-w-0 break-words">{{ $t(chip.labelKey) }}</span>
          </Button>
        </PopoverContent>
      </Popover>
    </div>
  </DefineMoreOptions>

  <DefineAccountControls>
            <LayoutCollapse :open="showAccountHeader">
              <div class="mb-1 flex min-h-8 items-center justify-between gap-2">
                <span class="nx-account-label text-muted-foreground text-sm font-medium">
                  {{ sourceAccountLabel }}
                </span>
                <Transition name="kasana-feedback">
                  <span v-if="!isTransferTx && !(isMobileView && isFormCreation && !isReadOnly)"><ReuseMultiAccountPill /></span>
                </Transition>
              </div>
            </LayoutCollapse>
            <LayoutCollapse :open="!isTransferTx && isMultiAccount">
              <PaymentLegsField
                v-if="hasUsedMultiAccount || isMultiAccount"
                ref="paymentLegsFieldRef"
                v-model:account="form.account"
                v-model:amount="form.amount"
                :legs="form.paymentLegs ?? lastPaymentLegs"
                :label="showAccountHeader ? undefined : paymentLegsLabel"
                :main-accounts="nonTransferSourceAccounts"
                :leg-accounts="txTargetableSourceAccountsActiveFirst"
                :currency-code="currencyCode"
                :transaction-type="
                  currentTxType === FORM_TYPES.income ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense
                "
                :time="form.time"
                :main-transaction-id="transaction?.id"
                :disabled="isFormFieldsDisabled"
                :is-main-locked="!isEditableAsManual"
                :hint="paymentLegsHint"
                :main-amount-error="amountErrorMessage"
                :show-leg-errors="showLegErrors"
                @update:legs="setPaymentLegs"
                @main-amount-blur="onAmountBlur"
              />
            </LayoutCollapse>

            <LayoutCollapse :open="!isMultiAccount || isTransferTx">
              <account-field
                v-model:account="form.account"
                v-model:to-account="form.toAccount"
                v-model:to-portfolio="form.toPortfolio"
                v-model:destination-type="transferDestinationType"
                :disabled="isFormFieldsDisabled"
                :is-transfer-transaction="isTransferTx"
                :hide-account-heading="showAccountHeader"
                :is-transaction-linking="!!linkedTransaction"
                :transaction-type="transaction?.transactionType || TRANSACTION_TYPES.expense"
                :accounts="sourceAccounts"
                :from-account-disabled="fromAccountFieldDisabled"
                :to-account-disabled="toAccountFieldDisabled"
                :destination-type-disabled="isDestinationTypeLocked"
                :show-target-amount="isTargetFieldVisible"
                :filtered-accounts="transferDestinationAccounts"
                :portfolios="portfolios ?? []"
                :loan-accounts="loanDestinationAccounts"
              >
                <template v-if="(isPlannedToggleVisible || isPlannedBadgeVisible) && !(isMobileView && isFormCreation && !isReadOnly)" #account-field-right>
                  <PlannedToggle
                    variant="addon"
                    :model-value="Boolean(form.isPlanned)"
                    :readonly="isPlannedBadgeVisible"
                    :disabled="isFormFieldsDisabled"
                    :tooltip-override="isPlannedBadgeVisible ? undefined : plannedTooltipOverride"
                    @update:model-value="setPlannedMode"
                  />
                </template>

                <!-- The zero-accounts fallback renders an input-field, which has no field-right
                   slot — the toggle stays in its label row (and toggling planned there is the
                   path that unlocks connected accounts). -->
                <template v-if="(isPlannedToggleVisible || isPlannedBadgeVisible) && !(isMobileView && isFormCreation && !isReadOnly)" #account-label-right>
                  <PlannedToggle
                    :model-value="Boolean(form.isPlanned)"
                    :readonly="isPlannedBadgeVisible"
                    :disabled="isFormFieldsDisabled"
                    :tooltip-override="isPlannedBadgeVisible ? undefined : plannedTooltipOverride"
                    @update:model-value="setPlannedMode"
                  />
                </template>

                <template #account-hint>
                  <LayoutCollapse :open="isFormCreation && Boolean(form.isPlanned)">
                    <div class="grid gap-1 px-1 pt-2" role="status" data-testid="transaction-account-planned-help">
                      <PlannedUnlockHint>
                        {{ $t('dialogs.manageTransaction.form.plannedDatesUnlockedHint') }}
                      </PlannedUnlockHint>
                      <PlannedUnlockHint v-if="hasConnectedAccountsToOffer">
                        {{ $t('dialogs.manageTransaction.form.plannedAccountsUnlockedHint') }}
                      </PlannedUnlockHint>
                    </div>
                  </LayoutCollapse>
                </template>

                <template #account-target-amount>
                  <div v-if="isTargetFieldVisible && transferDestinationType === 'account'" class="min-w-0">
                    <div class="min-w-0">
                      <div class="mb-1 flex items-center gap-1.5">
                        <span class="text-muted-foreground text-xs">{{
                          $t('dialogs.manageTransaction.form.targetAmountLabel')
                        }}</span>
                        <HintIcon :content="$t('dialogs.manageTransaction.form.targetAmountHelp')" />
                      </div>
                      <FormattedAmountField
                        ref="targetAmountFieldRef"
                        v-model="form.targetAmount"
                        :currency-code="targetCurrency?.currency?.code"
                        :disabled="isFormFieldsDisabled || isTargetAmountFieldDisabled"
                        animate-error
                        :error-message="targetAmountErrorMessage"
                        @blur="touchField('form.targetAmount')"
                      >
                        <template #iconTrailing>
                          <CurrencyChip
                            v-if="targetCurrency?.currency?.code && targetCurrency.currency.code !== 'IDR'"
                            :code="targetCurrency.currency.code"
                          />
                        </template>
                      </FormattedAmountField>
                    </div>
                  </div>
                </template>
                <template #destination-bottom>
                  <div
                    v-if="isTransferTx && form.toPortfolio && !isFormCreation && !linkedTransaction"
                    class="flex items-center gap-2"
                  >
                    <label class="flex cursor-pointer items-center gap-3">
                      <Checkbox v-model="form.portfolioCashAlreadyReflected" :disabled="isFormFieldsDisabled" />
                      <span class="text-sm leading-none font-medium">
                        {{ $t('dialogs.manageTransaction.form.portfolioCashAlreadyReflectedLabel') }}
                      </span>
                    </label>
                    <HintIcon :content="$t('dialogs.manageTransaction.form.portfolioCashAlreadyReflectedHint')" />
                  </div>

                  <template v-if="isTargetFieldVisible && transferDestinationType !== 'account'">
                    <form-row>
                      <div class="mb-1 flex items-center gap-1.5">
                        <span class="text-muted-foreground text-xs">{{
                          $t('dialogs.manageTransaction.form.targetAmountLabel')
                        }}</span>
                        <HintIcon :content="$t('dialogs.manageTransaction.form.targetAmountHelp')" />
                      </div>
                      <FormattedAmountField
                        ref="targetAmountFieldRef"
                        v-model="form.targetAmount"
                        :currency-code="targetCurrency?.currency?.code"
                        :disabled="isFormFieldsDisabled || isTargetAmountFieldDisabled"
                        animate-error
                        :error-message="targetAmountErrorMessage"
                        @blur="touchField('form.targetAmount')"
                      >
                        <template #iconTrailing>
                          <CurrencyChip
                            v-if="targetCurrency?.currency?.code && targetCurrency.currency.code !== 'IDR'"
                            :code="targetCurrency.currency.code"
                          />
                        </template>
                      </FormattedAmountField>
                    </form-row>
                  </template>

                  <!-- Transfer linking on accounts shared *with* the caller isn't supported by
                   the backend yet – hide the linker for recipients rather than letting
                   them trigger a confusing server error. Loan payments never link two
                   pre-existing legs (single source → one loan), so it's irrelevant here. -->
                  <LinkTransactionSection
                    v-if="transferDestinationType === 'account' && !isAccountSharedWithCaller"
                    v-model:linked-transaction="linkedTransaction"
                    :is-transfer-tx="isTransferTx"
                    :is-form-creation="isFormCreation"
                    :opposite-transaction="oppositeTransaction"
                    :transaction-type="transaction?.transactionType"
                    :disabled="isFormFieldsDisabled"
                    :origin-transaction-id="transaction?.id"
                    :origin-amount="form.amount ? Number(form.amount) : null"
                    :origin-account-id="form.account?.id"
                    @unlink="unlinkTransactions"
                  />
                </template>
              </account-field>
            </LayoutCollapse>

            <!-- Picking a transaction to link collapses account-field to its single-account
               branch (no destination panel), so the pending linked leg gets its own panel. -->
            <Transition name="lajur-flow-row">
              <div v-if="isTransferTx && linkedTransaction" class="lajur-flow-row">
                <div>
                  <form-row>
                    <DestinationPanel :label="$t('dialogs.manageTransaction.form.destinationGroupLabel')">
                      <LinkTransactionSection
                        v-model:linked-transaction="linkedTransaction"
                        :is-transfer-tx="isTransferTx"
                        :is-form-creation="isFormCreation"
                        :opposite-transaction="oppositeTransaction"
                        :transaction-type="transaction?.transactionType"
                        :disabled="isFormFieldsDisabled"
                        :origin-transaction-id="transaction?.id"
                        :origin-amount="form.amount ? Number(form.amount) : null"
                        :origin-account-id="form.account?.id"
                        @unlink="unlinkTransactions"
                      />
                    </DestinationPanel>
                  </form-row>
                </div>
              </div>
            </Transition>

  </DefineAccountControls>
  <DefineCategoryControls>
            <Transition name="lajur-flow-row">
              <div v-if="!isTransferTx" class="lajur-flow-row">
                <div>
                  <form-row>
                    <category-select-field
                      ref="categoryFieldRef"
                      v-model="form.category"
                      :label="$t('dialogs.manageTransaction.form.categoryLabel')"
                      :placeholder="$t('dialogs.manageTransaction.form.selectCategoryPlaceholder')"
                      :values="effectiveFormattedCategories"
                      :clearable="false"
                      :unlisted-ids="unlistedCategoryIds"
                      animate-error
                      :error-message="categoryErrorMessage"
                      :categories-map="isAccountSharedWithCaller ? effectiveCategoriesMap : undefined"
                      :shared-owner-username="isAccountSharedWithCaller ? accountShare?.owner.username : undefined"
                      label-key="name"
                      :disabled="isFormFieldsDisabled"
                      @update:model-value="handleCategoryPicked"
                    >
                      <template v-if="!(isMobileView && isFormCreation && !isReadOnly)" #field-right>
                        <LabelPill
                          data-test="split-toggle"
                          variant="addon"
                          :active="hasSplits"
                          :disabled="isFormFieldsDisabled || isMultiAccount"
                          :aria-label="$t('dialogs.manageTransaction.form.splitPillLabel')"
                          :title="$t('dialogs.manageTransaction.form.splitPillLabel')"
                          :aria-pressed="Boolean(hasSplits)"
                          aria-haspopup="dialog"
                          class="w-11 shrink-0 justify-center px-0"
                          @click="isSplitDialogOpen = true"
                        >
                          <SplitIcon class="size-3.5 shrink-0" aria-hidden="true" />
                        </LabelPill>
                      </template>
                    </category-select-field>

                    <p v-if="isMultiAccount" class="text-muted-foreground mt-1 px-1 text-xs">
                      {{ $t('dialogs.manageTransaction.form.paymentLegs.splitUnavailableHint') }}
                    </p>

                    <p v-if="templating.isCategoryDeleted.value" class="text-warning-text mt-1 px-1 text-xs">
                      {{ $t('dialogs.manageTransaction.templates.categoryDeletedHint') }}
                    </p>

                    <Button
                      v-if="hasSplits"
                      type="button"
                      variant="ghost"
                      class="border-border bg-muted/30 hover:bg-muted/50 mt-2 h-auto w-full justify-between gap-2 rounded-lg border px-2.5 py-1.5 text-xs font-normal transition-colors"
                      :disabled="isFormFieldsDisabled"
                      @click="isSplitDialogOpen = true"
                    >
                      <span class="flex items-center gap-1.5">
                        <SplitIcon class="text-muted-foreground size-3.5" />
                        <span class="font-medium">
                          {{
                            $t('dialogs.manageTransaction.form.splitInfo', { count: (form.splits?.length ?? 0) + 1 })
                          }}
                        </span>
                      </span>
                      <span class="text-muted-foreground flex items-center gap-1.5 tabular-nums">
                        {{ formatUIAmount(splitsTotal, { currency: currencyCode }) }}
                        <span aria-hidden="true">·</span>
                        {{ $t('dialogs.manageTransaction.form.editSplit') }}
                      </span>
                    </Button>
                  </form-row>
                </div>
              </div>
            </Transition>
  </DefineCategoryControls>
  <DefineEntryDialogs>
            <template v-if="!isTransferTx">
              <!-- Split Dialog -->
              <SplitDialog
                v-if="splitVisited || isSplitDialogOpen"
                v-model:open="isSplitDialogOpen"
                v-model="form.splits"
                :total-amount="form.amount ? Number(form.amount) : null"
                :currency-code="currencyCode"
                :main-category="form.category"
                :categories="effectiveFormattedCategories"
              />

              <TemplateFormDialog
                v-if="templateVisited || templating.editor.isOpen.value"
                v-model:open="templating.editor.isOpen.value"
                :mode="templating.editor.mode.value"
                :template="templating.editor.target.value"
                :initial="templating.editor.initial.value"
                :existing-names="templating.editor.existingNames.value"
                :sources="templating.templateSources.value"
                @saved="templating.editor.onSaved"
                @deleted="templating.editor.onDeleted"
              />

              <ResponsiveAlertDialog
                v-if="templateApplyVisited"
                v-model:open="templating.isApplyConfirmOpen.value"
                :confirm-label="$t('dialogs.manageTransaction.templates.use')"
                @confirm="templating.confirmApply"
              >
                <template #title>{{ $t('dialogs.manageTransaction.templates.applyConfirmTitle') }}</template>
                <template #description>
                  {{ $t('dialogs.manageTransaction.templates.applyConfirmDescription') }}
                </template>
              </ResponsiveAlertDialog>
            </template>

  </DefineEntryDialogs>
  <DefineConfirmations>
      <ResponsiveAlertDialog
        v-if="canDelete"
        v-model:open="isDeleteConfirmOpen"
        :confirm-label="$t('dialogs.manageTransaction.form.deleteButton')"
        confirm-variant="destructive"
        :confirm-disabled="isFormFieldsDisabled"
        @confirm="deleteTransactionHandler"
      >
        <template #title>{{ $t('dialogs.manageTransaction.form.deleteConfirmTitle') }}</template>
        <template #description>{{ $t('dialogs.manageTransaction.form.deleteConfirmDescription') }}</template>
      </ResponsiveAlertDialog>
      <ResponsiveAlertDialog
        v-if="duplicateConfirmVisited"
        v-model:open="isDuplicateConfirmOpen"
        :confirm-label="$t('dialogs.manageTransaction.form.duplicateConfirmAction')"
        @confirm="duplicate"
      >
        <template #title>{{ $t('dialogs.manageTransaction.form.duplicateConfirmTitle') }}</template>
        <template #description>{{ $t('dialogs.manageTransaction.form.duplicateConfirmDescription') }}</template>
      </ResponsiveAlertDialog>
      <ResponsiveAlertDialog
        v-if="multiAccountConfirmVisited"
        v-model:open="confirmDisableMultiAccountOpen"
        :confirm-label="$t('dialogs.manageTransaction.form.paymentLegs.disableConfirmAction')"
        confirm-variant="destructive"
        @confirm="disableMultiAccount"
      >
        <template #title>{{ $t('dialogs.manageTransaction.form.paymentLegs.disableConfirmTitle') }}</template>
        <template #description>{{
          $t('dialogs.manageTransaction.form.paymentLegs.disableConfirmDescription')
        }}</template>
      </ResponsiveAlertDialog>
      <ResponsiveAlertDialog
        v-if="optionalRemovalConfirmVisited"
        v-model:open="isOptionalRemovalConfirmOpen"
        :confirm-label="$t('kasana.optionalFields.remove')"
        confirm-variant="destructive"
        @confirm="confirmOptionalRemoval"
        @cancel="pendingOptionalRemoval = null"
      >
        <template #title>{{ $t('kasana.optionalFields.confirmTitle', { name: requestedOptionalName }) }}</template>
        <template #description>{{ $t('kasana.optionalFields.confirmDescription') }}</template>
      </ResponsiveAlertDialog>

  </DefineConfirmations>

  <PortfolioLinkedView v-if="isPortfolioLinkedView" :transaction="$props.transaction!" @close-modal="closeModal" />
  <VentureLinkedView v-else-if="isVentureLinkedView" :transaction="$props.transaction!" @close-modal="closeModal" />
  <VehicleLinkedView v-else-if="isVehicleLinkedView" :transaction="$props.transaction!" @close-modal="closeModal" />

  <EntryCanvas v-else-if="isMobileView && isFormCreation && !isReadOnly"
    :close-label="$t('dialogs.manageTransaction.form.closeButton')"
    :transfer="isTransferTx" :wide-account="isMultiAccount || Boolean(form.isPlanned)" :wide-category="Boolean(hasSplits)" :payment-visible="!isLoanDestination&&!isTransferTx"
    :details-open="mobileDetailsOpen || Boolean(noteErrorMessage || externalUrlErrorMessage || externalReferenceErrorMessage)"
    :details-filled="Boolean(form.note || form.payeeId || form.isPlanned || isMultiAccount || hasSplits || visibleExtraFields)"
    details-label="Detail tambahan" @toggle-details="mobileDetailsOpen=!mobileDetailsOpen" @close="requestCloseModal" @interaction="cancelPendingReveal" @keydown="onKeydown">
    <template #title><DialogTitle tabindex="-1" data-transaction-heading>{{ $t('dialogs.manageTransaction.addTitle') }}</DialogTitle><p role="status" class="sr-only">{{templating.announcement.value}}</p></template>
    <template #template><div v-if="templating.isVisible.value" data-testid="transaction-templates-control"><TemplatesDrawer v-bind="templating.listProps.value" v-on="templating.listHandlers"/></div></template>
    <template #amount><EntryAmount ref="amountFieldRef" :model-value="isMultiAccount ? Number(paymentTotalAmount) : form.amount" :currency-code="currencyCode" :label="$t('dialogs.manageTransaction.form.amountLabel')" :disabled="isMultiAccount || isFormFieldsDisabled || isAmountFieldDisabled" animate-error :error-message="isMultiAccount ? undefined : amountErrorMessage" :autofocus="!hasUsedMultiAccount && !prepopulatedBeforeMount" @update:model-value="form.amount=$event" @blur="onAmountBlur"/></template>
    <template #date><ReuseDateField/></template>
    <template #type><EntryTypePicker :selected-transaction-type="currentTxType" :transaction="transaction" :account="transaction ? accountsRecord[transaction.accountId] : undefined" :disabled="isFormFieldsDisabled" :is-transfer-disabled="Boolean(form.isPlanned)||isMultiAccount" :transfer-disabled-reason="form.isPlanned?$t('dialogs.manageTransaction.typeSelector.transferDisabledPlanned'):$t('dialogs.manageTransaction.typeSelector.transferDisabledMultiAccount')" :is-type-locked="isSavedMultiAccount||hasLinkedPaymentLegs" @change-tx-type="selectTransactionType"/></template>
    <template #warnings><p v-if="isPreAnchorLoanPayment" class="text-muted-foreground text-xs">{{ $t('dialogs.loanPayment.preAnchorHint') }}</p><p v-if="wouldOverdrawLoanSource" class="text-warning-text text-xs">{{ $t('dialogs.loanPayment.overdrawWarning',{account:form.account?.name??''}) }}</p></template>
    <template #account><ReuseAccountControls/></template>
    <template #category><ReuseCategoryControls/></template>
    <template #payment><ReusePaymentType/></template>
    <template #quick-actions><template v-if="!isTransferTx"><ReuseMultiAccountPill/><PlannedToggle v-if="isPlannedToggleVisible || isPlannedBadgeVisible" :model-value="Boolean(form.isPlanned)" :readonly="isPlannedBadgeVisible" :disabled="isFormFieldsDisabled" :tooltip-override="plannedTooltipOverride" @update:model-value="setPlannedMode"/><LabelPill :active="hasSplits" :disabled="isFormFieldsDisabled || isMultiAccount" :aria-label="$t('dialogs.manageTransaction.form.splitPillLabel')" :aria-pressed="Boolean(hasSplits)" data-test="split-toggle" aria-haspopup="dialog" @click="isSplitDialogOpen=true"><SplitIcon class="size-3.5" aria-hidden="true"/> Split</LabelPill></template></template>
    <template #dialogs><ReuseEntryDialogs/><ReuseConfirmations/></template>
    <template #details><LayoutCollapse lazy :open="mobileDetailsOpen || Boolean(noteErrorMessage || externalUrlErrorMessage || externalReferenceErrorMessage)"><ReusePayee v-if="!isTransferTx"/><ReuseMoreOptions/></LayoutCollapse></template>
    <template #footer>
      <div v-if="isCreateMoreAvailable" class="clean-create-more"><label class="flex items-center gap-2"><Switch :model-value="createMore" :disabled="isFormFieldsDisabled" @update:model-value="value=>emit('update:createMore',Boolean(value))"/><span>{{ $t('dialogs.manageTransaction.form.createMore.label') }}</span></label><HintIcon :title="$t('dialogs.manageTransaction.form.createMore.label')" :content="$t('dialogs.manageTransaction.form.createMoreHint')"/></div>
      <button type="button" class="clean-submit" :aria-label="$t('dialogs.manageTransaction.form.createAriaLabel')" :disabled="isFormFieldsDisabled || isSubmitBlocked || isEditUnchanged" :aria-disabled="hasRequiredMissing?'true':undefined" :title="hasRequiredMissing?$t('dialogs.manageTransaction.form.requiredSubmitHelp'):undefined" @click="submit()">{{isLoading?$t('dialogs.manageTransaction.form.loadingButton'):$t('dialogs.manageTransaction.form.createButton')}}</button>
    </template>
  </EntryCanvas>

  <!-- Legacy desktop/edit presentation remains a fallback. -->
  <div
    v-else
    class="nx-entry-editor grid min-h-0 grid-rows-[auto_auto_minmax(0,1fr)_auto] overflow-hidden rounded-t-xl" :data-nx-mobile="isMobileView" :data-nx-create="isFormCreation"
    @keydown="onKeydown"
  >
    <p role="status" class="sr-only">{{ templating.announcement.value }}</p>
    <!-- Striped while planned, so the mode stays readable once the toggle scrolls away. -->
    <div
      :data-planned="Boolean(form.isPlanned)"
      :class="[
        'nx-entry-mode-line h-3 rounded-t-lg transition-[background-color] duration-200 ease-out',
        currentTxType === FORM_TYPES.income && 'bg-app-income-color',
        currentTxType === FORM_TYPES.expense && 'bg-app-expense-color',
        currentTxType === FORM_TYPES.transfer && 'bg-app-transfer-color',
        form.isPlanned &&
          'bg-[repeating-linear-gradient(115deg,transparent_0_7px,var(--planned-stripe)_7px_14px)] bg-size-[14px_14px]',
      ]"
    />
    <div class="nx-entry-header mb-2 flex items-center justify-between px-6 py-2.5" data-nx-stage="0">
      <div class="nx-entry-heading-group flex min-w-0 items-center">
        <DialogTitle class="min-w-0" tabindex="-1" data-transaction-heading>
          <span class="text-xl">
            {{
              isReadOnly
                ? $t('dialogs.manageTransaction.detailsTitle')
                : isFormCreation
                  ? $t('dialogs.manageTransaction.addTitle')
                  : $t('dialogs.manageTransaction.editTitle')
            }}
          </span>
        </DialogTitle>

        <div
          v-if="isFormCreation && !isReadOnly"
          class="grid min-w-0 transition-[grid-template-columns,opacity,translate] duration-200 ease-out motion-reduce:transition-none"
          data-testid="transaction-templates-control"
          :class="templating.isVisible.value ? 'grid-cols-[1fr]' : '-translate-x-1 grid-cols-[0fr] opacity-0'"
          :inert="!templating.isVisible.value"
          :aria-hidden="!templating.isVisible.value || undefined"
        >
          <div class="min-w-0 overflow-hidden">
            <div class="pl-2">
              <TemplatesDrawer v-if="isMobileView" v-bind="templating.listProps.value" v-on="templating.listHandlers" />
              <TemplatesPanel v-else v-bind="templating.listProps.value" v-on="templating.listHandlers" />
            </div>
          </div>
        </div>
      </div>

      <!-- Read-only mobile forms can open without a footer. -->
      <Button
        v-if="isMobileView"
        type="button"
        variant="ghost"
        size="icon"
        class="nx-entry-close shrink-0"
        :aria-label="$t('dialogs.manageTransaction.form.closeButton')"
        @click="requestCloseModal"
      >
        <XIcon class="size-5" />
      </Button>
      <Button v-else-if="!isMobileView" type="button" variant="ghost" @click="requestCloseModal">
        {{ $t('dialogs.manageTransaction.form.closeButton') }}
      </Button>
    </div>
    <div
      data-vaul-no-drag
      class="lajur-transaction-scroll min-h-0 flex-1 overflow-y-auto md:overflow-hidden"
      @pointerdown="cancelPendingReveal"
      @wheel.passive="cancelPendingReveal"
    >
      <div class="relative grid grid-cols-1 md:h-full md:min-h-0 md:grid-cols-[450px_minmax(0,1fr)]">
        <div class="nx-quick-body min-h-0 px-6 pb-6 md:overflow-y-auto md:overscroll-contain">
          <ReuseQuickType v-if="!isMobileView || !isFormCreation" />
          <div class="nx-quick-flow">
            <section class="nx-entry-amount" data-testid="transaction-amount-date-stack" :data-nx-stage="isMobileView && isFormCreation ? 1 : 2">
              <form-row>
                <FormattedAmountField
                  ref="amountFieldRef"
                  :model-value="isMultiAccount ? Number(paymentTotalAmount) : form.amount"
                  :currency-code="currencyCode"
                  :label="$t('dialogs.manageTransaction.form.amountLabel')"
                  class="nx-entry-number"
                  :centered="isMobileView && isFormCreation"
                  :disabled="isMultiAccount || isFormFieldsDisabled || isAmountFieldDisabled"
                  animate-error
                  :error-message="isMultiAccount ? undefined : amountErrorMessage"
                  :autofocus="!hasUsedMultiAccount"
                  :title="
                    isMultiAccount ? $t('dialogs.manageTransaction.form.paymentLegs.amountLockedHint') : undefined
                  "
                  @update:model-value="form.amount = $event"
                  @blur="onAmountBlur"
                >
                  <template v-if="!isMobileView || !isFormCreation" #label-right><ReuseDateField /></template>
                  <template #iconTrailing>
                    <CurrencyChip v-if="currencyCode && currencyCode !== 'IDR'" :code="currencyCode" />
                  </template>
                </FormattedAmountField>
              </form-row>
              <div v-if="isMobileView && isFormCreation" class="nx-quick-date"><ReuseDateField /></div>
            </section>
            <ReuseQuickType v-if="isMobileView && isFormCreation" />

            <p v-if="isPreAnchorLoanPayment" class="text-muted-foreground px-1 text-xs">
              {{ $t('dialogs.loanPayment.preAnchorHint') }}
            </p>
            <p v-if="wouldOverdrawLoanSource" class="text-warning-text -mt-1 px-1 text-xs">
              {{ $t('dialogs.loanPayment.overdrawWarning', { account: form.account?.name ?? '' }) }}
            </p>

            <div class="nx-entry-fields" data-nx-stage="3">
            <section class="nx-entry-tile nx-entry-account" data-nx-part="0">
            <ReuseAccountControls/>
            </section>
            <div class="nx-entry-tile nx-entry-category" v-if="!isTransferTx" data-nx-part="1"><ReuseCategoryControls/></div>
            <ReuseEntryDialogs/>
            <Transition name="lajur-flow-row">
              <div v-if="!isTransferTx" class="lajur-flow-row nx-entry-parties" data-nx-part="2">
                <div>
                  <div
                    :class="
                      isMobileView &&
                      isFormCreation ? 'nx-entry-pair nx-quick-payment' : 'nx-entry-pair grid grid-cols-2 gap-2'
                    "
                  >
                    <ReusePayee v-if="!isMobileView || !isFormCreation" />
                    <ReusePaymentType v-if="isMobileView" />
                  </div>
                </div>
              </div>
            </Transition>

            </div>
            <section v-if="isMobileView" class="nx-entry-extras" data-nx-stage="4">
              <button v-if="isFormCreation" type="button" class="nx-entry-disclosure" :aria-expanded="mobileDetailsOpen || Boolean(noteErrorMessage || externalUrlErrorMessage || externalReferenceErrorMessage)" @click="mobileDetailsOpen=!mobileDetailsOpen"><span><PlusIcon :size="16" :stroke-width="1.15"/> Detail tambahan <span v-if="form.note || form.payeeId || visibleExtraFields" class="nx-detail-present" aria-label="Detail terisi"/></span><ChevronDownIcon :size="16" :class="mobileDetailsOpen&&'rotate-180'"/></button>
              <LayoutCollapse :open="!isFormCreation || mobileDetailsOpen || Boolean(noteErrorMessage || externalUrlErrorMessage || externalReferenceErrorMessage)"><ReusePayee v-if="isFormCreation && !isTransferTx" /><ReuseMoreOptions /></LayoutCollapse>
            </section>
          </div>
        </div>

        <div
          v-if="!isMobileView"
          class="bg-muted border-border min-h-0 overflow-y-auto overscroll-contain border-l px-5 py-5 [--color-input-background:var(--card)] dark:bg-black/20 dark:[--color-input-background:var(--input-background)]"
        >
          <ReuseMoreOptions />
        </div>
      </div>
    </div>

    <div
      v-if="!isReadOnly || canDelete"
      class="nx-entry-footer border-border bg-dialog flex shrink-0 flex-wrap items-center gap-2 border-t px-4 py-3 md:gap-3 md:px-6" data-nx-stage="5"
    >
      <Button v-if="isMobileView && !isFormCreation" type="button" variant="ghost" class="min-h-11" @click="requestCloseModal">
        {{ $t('common.actions.cancel') }}
      </Button>
      <Button
        v-if="canDelete"
        class="min-w-25"
        :disabled="isFormFieldsDisabled"
        :aria-label="$t('dialogs.manageTransaction.form.deleteAriaLabel')"
        variant="destructive"
        @click="isDeleteConfirmOpen = true"
      >
        <Trash2Icon class="size-4" />
        {{ $t('dialogs.manageTransaction.form.deleteButton') }}
      </Button>
      <p v-else-if="isDeleteBlockedByPayment" class="text-muted-foreground text-sm">
        {{ $t('dialogs.manageTransaction.form.deleteBlockedByPayment') }}
      </p>
      <ReuseConfirmations/>
      <div class="ml-auto flex flex-wrap items-center justify-end gap-2">
        <DesktopOnlyTooltip
          v-if="isDuplicateVisible"
          :content="$t('dialogs.manageTransaction.form.duplicateButton')"
          :disabled="!isMobileView"
        >
          <Button
            variant="outline"
            :size="isMobileView ? 'icon' : 'default'"
            :aria-label="$t('dialogs.manageTransaction.form.duplicateButton')"
            :disabled="isFormFieldsDisabled"
            @click="isDuplicateConfirmOpen = true"
          >
            <CopyIcon class="size-4" />
            <template v-if="!isMobileView">
              {{ $t('dialogs.manageTransaction.form.duplicateButton') }}
              <kbd
                aria-hidden="true"
                class="text-muted-foreground inline-flex items-center gap-0.5 text-xs font-medium"
              >
                <CommandIcon v-if="isMac" class="size-3" />
                <template v-else>Ctrl</template>
                D
              </kbd>
            </template>
          </Button>
        </DesktopOnlyTooltip>
        <div v-if="isCreateMoreAvailable" class="nx-create-more flex items-center gap-1">
          <label
            :class="cn('flex items-center gap-2 text-sm whitespace-nowrap', !isFormFieldsDisabled && 'cursor-pointer')"
          >
            <Switch
              :model-value="createMore"
              :disabled="isFormFieldsDisabled"
              @update:model-value="(value: boolean) => emit('update:createMore', value)"
            />
            <span class="leading-none">{{ $t('dialogs.manageTransaction.form.createMore.label') }}</span>
          </label>
          <HintIcon
            :title="$t('dialogs.manageTransaction.form.createMore.label')"
            :content="$t('dialogs.manageTransaction.form.createMoreHint')"
          />
        </div>
        <Button
          v-if="!isReadOnly"
          class="nx-entry-submit min-h-11 min-w-19 md:min-w-30"
          :aria-label="
            isFormCreation
              ? $t('dialogs.manageTransaction.form.createAriaLabel')
              : $t('dialogs.manageTransaction.form.editAriaLabel')
          "
          :disabled="isFormFieldsDisabled || isSubmitBlocked || isEditUnchanged"
          :aria-disabled="hasRequiredMissing ? 'true' : undefined"
          :class="(hasRequiredMissing || isEditUnchanged) && 'opacity-55 saturate-40 hover:opacity-80'"
          :title="hasRequiredMissing ? $t('dialogs.manageTransaction.form.requiredSubmitHelp') : undefined"
          @click="submit()"
        >
          {{
            isLoading
              ? $t('dialogs.manageTransaction.form.loadingButton')
              : isFormCreation
                ? $t('dialogs.manageTransaction.form.createButton')
                : $t('dialogs.manageTransaction.form.editButton')
          }}
          <kbd
            v-if="!isMobileView"
            aria-hidden="true"
            class="text-primary-foreground/70 inline-flex items-center gap-0.5 text-xs font-medium"
          >
            <CommandIcon v-if="isMac" class="size-3" />
            <template v-else>Ctrl</template>
            <CornerDownLeftIcon class="size-3" />
          </kbd>
        </Button>
      </div>
    </div>
  </div>
</template>
