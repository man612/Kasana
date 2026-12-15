import { toLogoSelection } from '@/components/common/logo-selection';
import { isHttpUrl } from '@/common/utils/external-url';
import { buildMapUrl } from '@/common/utils/map-url';
import { useOppositeTxRecord } from '@/composable/data-queries/opposite-tx-record';
import type { BulkUnselectableReason } from '@/composable/transaction-selection';
import { useTransactionPortfolioLink } from '@/composable/data-queries/portfolio-transfers';
import { useTransactionVentureLink } from '@/composable/data-queries/venture/events';
import {
  getPaymentMainCurrencyCode,
  getPaymentRowAmounts,
  isAccountScopedPaymentRow,
} from '@/components/dialogs/manage-transaction/utils/payment-legs';
import { formatUIAmount } from '@/js/helpers';
import { useAccountsStore } from '@/stores/accounts';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useUserStore } from '@/stores/user';
import {
  isTwoLegTransfer,
  ACCOUNT_CATEGORIES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  TransactionModel,
} from '@bt/shared/types';
import { formatTransactionRowTime } from './transaction-row-time';
import {
  BriefcaseIcon,
  RocketIcon,
} from '@lucide/vue';
import { usePrimaryTouch } from '@/composable/use-primary-touch';
import { storeToRefs } from 'pinia';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import type { TagsIndicatorVariant } from '@/components/common/tags-indicator.vue';


export interface TransactionRowProps {
    tx: TransactionModel;
    asButton?: boolean;
    showCheckbox?: boolean;
    isSelected?: boolean;
    isSelectable?: boolean;
    /** Shown as an explainer tooltip in place of the checkbox when not selectable. */
    unselectableReason?: BulkUnselectableReason | null;
    /** Free-form text for the same tooltip; takes precedence over `unselectableReason`. */
    unselectableHint?: string;
    index?: number;
    /** Single-line row: the note renders inline, amount and date share one line. */
    compact?: boolean;
    showDivider?: boolean;
    /** Set where a parent already shows the date, e.g. a single-day group. */
    hideDate?: boolean;
    showTime?: boolean;
    showDateWithTime?: boolean;
    /** Set where planned rows already sit under their own collapsible header. */
    hidePlannedMarker?: boolean;
    hideRefundMarker?: boolean;
    tagsVariant?: TagsIndicatorVariant;
    /** Badges the category circle with the account logo, so it applies to category-circle rows only. */
    showAccount?: boolean;
    /** Marks a row smart tracking linked; the reason shows in its tooltip. */
    aiMatchReason?: string;
    /**
     * Opposite transfer leg known up front, e.g. a trashed leg the API no longer returns.
     * `undefined` fetches it; `null` means there is none.
     */
    oppositeTx?: TransactionModel | null;
  }
export const transactionRowDefaults = {
    asButton: true,
    showCheckbox: false,
    isSelected: false,
    isSelectable: true,
    unselectableReason: null,
    index: 0,
    compact: false,
  };
export type TransactionRowEvents = {
  'record-click': [[value: TransactionModel, oppositeTx: TransactionModel | undefined]];
  'selection-change': [{ value: boolean; id: string; index: number }];
};
type RowEmit = { (event: "record-click", ...args: TransactionRowEvents["record-click"]): void; (event: "selection-change", ...args: TransactionRowEvents["selection-change"]): void };
export function useTransactionRowPresentation(props: Readonly<TransactionRowProps> & {index:number}, emit:RowEmit, stableNature=false){
const {t}=useI18n();
const isTouch=stableNature ? computed(()=>false) : usePrimaryTouch();
const { categoriesMap } = storeToRefs(useCategoriesStore());
const accountsStore = useAccountsStore();
const { accountsRecord } = storeToRefs(accountsStore);
const { user: currentUser } = storeToRefs(useUserStore());



// Track props.tx reactively rather than snapshotting it: a list row can be reused
// (kept by :key) while its tx is swapped — e.g. transfer_out_wallet → common_transfer
// after linking. A reactive(props.tx) snapshot would freeze the original object and
// never pick up the new transferId, leaving the opposite leg unresolved.
const transaction = computed(() => props.tx);
const isTransferTransaction = computed(
  () =>
    isTwoLegTransfer(transaction.value.transferNature) ||
    transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet,
);

// Only the keyed clean Journal content opts into this invariant: a change
// of transaction identity/nature remounts that content. Legacy callers retain
// the fully reactive observers, including changes of nature in-place.
const { data: fetchedOppositeTx, isLoading: isLoadingOpposite } =
  !stableNature || isTransferTransaction.value
    ? useOppositeTxRecord(() => props.tx, { enabled: () => props.oppositeTx === undefined })
    : {data:computed(()=>undefined),isLoading:computed(()=>false)};
const oppositeTransferTransaction = computed(() =>
  props.oppositeTx === undefined ? fetchedOppositeTx.value : props.oppositeTx,
);

const isPortfolioLinked = computed(
  () => transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio,
);
const portfolioLinkId = computed(() => (isPortfolioLinked.value ? transaction.value.id : undefined));
const { data: portfolioLinkData, isLoading: isLoadingPortfolioLink } =
  !stableNature || isPortfolioLinked.value
    ? useTransactionPortfolioLink(portfolioLinkId)
    : {data:computed(()=>undefined),isLoading:computed(()=>false)};
const portfolioName = computed(() => portfolioLinkData.value?.portfolioName ?? '');
const isPortfolioDeleted = computed(() => portfolioLinkData.value?.isPortfolioDeleted ?? false);

const { data: ventureLinkData, isLoading: isLoadingVentureLink } =
  !stableNature || transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_venture
    ? useTransactionVentureLink(transaction)
    : {data:computed(()=>undefined),isLoading:computed(()=>false)};

const linkTarget = computed(() => {
  if (isPortfolioLinked.value) {
    return {
      icon: BriefcaseIcon,
      logoSelection: toLogoSelection(portfolioLinkData.value ?? {}),
      name: portfolioName.value,
      isDeleted: isPortfolioDeleted.value,
      isLoading: isLoadingPortfolioLink.value,
      flowsToAccount: false,
    };
  }
  if (transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_venture) {
    return {
      icon: RocketIcon,
      logoSelection: toLogoSelection(ventureLinkData.value ?? {}),
      name: ventureLinkData.value?.dealName ?? '',
      isDeleted: ventureLinkData.value?.isDealDeleted ?? false,
      isLoading: isLoadingVentureLink.value,
      // Distributions and exits pay out of the deal into the account.
      flowsToAccount: transaction.value.transactionType === TRANSACTION_TYPES.income,
    };
  }
  return null;
});

// Show grouped transfer display when we have both sides
const shouldShowGroupedTransfer = computed(() => {
  return (
    isTransferTransaction.value &&
    isTwoLegTransfer(transaction.value.transferNature) &&
    oppositeTransferTransaction.value
  );
});

const isCashMovement = computed(() => !isTransferTransaction.value && !linkTarget.value && !isBalanceCorrection.value);

const isLoadingGroupedTransfer = computed(() => {
  return isTransferTransaction.value && isTwoLegTransfer(transaction.value.transferNature) && isLoadingOpposite.value;
});

const category = computed(() => categoriesMap.value[transaction.value.categoryId]);
const externalLinkHref = computed(() =>
  transaction.value.externalUrl && isHttpUrl(transaction.value.externalUrl) ? transaction.value.externalUrl : null,
);
const locationMapUrl = computed(() => (transaction.value.location ? buildMapUrl(transaction.value.location) : null));
const accountFrom = computed(() => accountsRecord.value[transaction.value.accountId]);

// Tracker-scoped fetches enrich each tx with `addedBy = { id, username }` describing who
// attached the row to the tracker (recipient via metadata.addedByUserId, else the tracker
// owner). The icon is only meaningful when the attacher is someone other than the
// viewer — otherwise it reads "Added by yourself", which is noise.
const addedByTooltip = computed(() => {
  const addedBy = transaction.value.addedBy;
  if (!addedBy || addedBy.id === currentUser.value?.id) return undefined;
  return t('common.transactions.record.addedByTooltip', { handle: `@${addedBy.username}` });
});
const accountTo = computed(() =>
  oppositeTransferTransaction.value ? accountsRecord.value[oppositeTransferTransaction.value.accountId] : undefined,
);

// A two-leg row can hold either leg — lists scoped to the destination (e.g. loan
// payments) hand us the income leg. Resolve legs by transaction type rather than
// assuming the row is the expense side.
const ownLegIsIncome = computed(() => transaction.value.transactionType === TRANSACTION_TYPES.income);
const transferSourceLeg = computed(() =>
  ownLegIsIncome.value ? oppositeTransferTransaction.value : transaction.value,
);
const transferDestinationLeg = computed(() =>
  ownLegIsIncome.value ? transaction.value : oppositeTransferTransaction.value,
);
const transferFromAccount = computed(() =>
  transferSourceLeg.value ? accountsRecord.value[transferSourceLeg.value.accountId] : undefined,
);
const transferToAccount = computed(() =>
  transferDestinationLeg.value ? accountsRecord.value[transferDestinationLeg.value.accountId] : undefined,
);

const isLoanDestination = computed(
  () => transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
);
const isVehicleAdjustment = computed(
  () =>
    transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet &&
    accountFrom.value?.accountCategory === ACCOUNT_CATEGORIES.vehicle,
);
const isBalanceCorrection = computed(() => isVehicleAdjustment.value || Boolean(transaction.value.isBalanceAdjustment));
const isSameAmountTransfer = computed(
  () =>
    transferSourceLeg.value?.currencyCode === transferDestinationLeg.value?.currencyCode &&
    transferSourceLeg.value?.amount === transferDestinationLeg.value?.amount,
);
const formattedTransferAmount = computed(() =>
  isSameAmountTransfer.value && transferDestinationLeg.value
    ? formatUIAmount(Math.abs(transferDestinationLeg.value.amount), {
        currency: transferDestinationLeg.value.currencyCode,
      })
    : formattedIncomeAmount.value,
);

// Accounts can be undefined when hidden from the caller — e.g. a recipient viewing a
// transfer on a shared account whose other side lives in an unshared private account of
// the owner. Fall back to a labeled placeholder rather than rendering "undefined".
const transferFromLabel = computed(() => accountFrom.value?.name ?? t('common.transactions.record.hiddenAccount'));
const transferToLabel = computed(() => {
  if (transaction.value.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) {
    return t('common.outOfWallet');
  }
  return accountTo.value?.name ?? t('common.transactions.record.hiddenAccount');
});

const rowAccount = computed(() =>
  shouldShowGroupedTransfer.value ? (transferFromAccount.value ?? accountFrom.value) : accountFrom.value,
);
const rowTimeLabel = computed(() =>
  props.showTime
    ? formatTransactionRowTime({ value: transaction.value.time, hideDate: props.hideDate, showTime: true })
    : '',
);
const rowDateLabel = computed(() =>
  !props.showTime || props.showDateWithTime
    ? formatTransactionRowTime({ value: transaction.value.time, hideDate: props.hideDate })
    : '',
);

const transactionEmit = () => {
  emit('record-click', [transaction.value, oppositeTransferTransaction.value ?? undefined]);
};

// Computed with get/set for v-model binding
const disableLeavingCheckbox = (element: Element) => {
  if (element instanceof HTMLElement) element.inert = true;
};

const checkedModel = computed({
  get: () => props.isSelected,
  set: (value: boolean | 'indeterminate') => {
    if (!props.isSelectable) return;
    emit('selection-change', {
      value: value === true,
      id: transaction.value.id,
      index: props.index,
    });
  },
});

const formattedAmount = computed(() => {
  let { amount } = getPaymentRowAmounts({ transaction: transaction.value });

  if (transaction.value.transactionType === TRANSACTION_TYPES.expense) {
    amount *= -1;
  }

  return formatUIAmount(amount, {
    currency: props.tx.currencyCode,
  });
});

// A part shown on its own account, in a currency other than the payment's.
const formattedPaymentShare = computed(() => {
  const own = transaction.value.paymentParts?.find((part) => part.transactionId === transaction.value.id);
  const mainCurrencyCode = getPaymentMainCurrencyCode({ transaction: transaction.value });
  if (!own || !isAccountScopedPaymentRow({ transaction: transaction.value }) || own.currencyCode === mainCurrencyCode)
    return '';
  return formatUIAmount(own.paymentAmount, { currency: mainCurrencyCode });
});

const formattedExpenseAmount = computed(() => {
  const leg = transferSourceLeg.value;
  if (!leg) return '';
  return formatUIAmount(-leg.amount, {
    currency: leg.currencyCode,
  });
});

const formattedIncomeAmount = computed(() => {
  const leg = transferDestinationLeg.value;
  if (!leg) return '';
  return formatUIAmount(leg.amount, {
    currency: leg.currencyCode,
  });
});

const rowAmount = computed(() => {
  if (shouldShowGroupedTransfer.value) return formattedTransferAmount.value;
  return formattedAmount.value;
});

const rowCaption = computed(() => {
  if (isVehicleAdjustment.value) return t('dialogs.manageTransaction.vehicleLinked.title');
  if (transaction.value.isBalanceAdjustment) return t('pages.account.header.adjustBalance');
  if (shouldShowGroupedTransfer.value) {
    if (!isSameAmountTransfer.value) return formattedExpenseAmount.value;
    if (isLoanDestination.value) return t('dialogs.loanPayment.title');
  }
  if (formattedPaymentShare.value) return `≈ ${formattedPaymentShare.value}`;
  return transaction.value.note || transaction.value.payeeNameSnapshot;
});
return {t,isTouch,transaction,isTransferTransaction,linkTarget,shouldShowGroupedTransfer,isCashMovement,isLoadingGroupedTransfer,category,externalLinkHref,locationMapUrl,accountFrom,addedByTooltip,accountTo,ownLegIsIncome,transferFromAccount,transferToAccount,isBalanceCorrection,transferFromLabel,transferToLabel,rowAccount,rowTimeLabel,rowDateLabel,transactionEmit,disableLeavingCheckbox,checkedModel,rowAmount,rowCaption};
}
