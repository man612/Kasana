import type { SubscriptionListItem } from '@/api/subscriptions';
import { isGroupRow, useTransactionsDisplay } from '@/components/transactions-list/use-transactions-display';
import {
  SUBSCRIPTION_PERIOD_STATUSES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionModel,
  type UserCurrencyModel,
} from '@bt/shared/types';
import { differenceInCalendarDays, isAfter, parseISO } from 'date-fns';
import { computed, type Ref } from 'vue';

// Days ahead threshold for "upcoming" payments shown in the widget.
const UPCOMING_DAYS_WINDOW = 3;
const MAX_DISPLAY = 20;

interface LatestRecordsProjectionOptions {
  transactions: Readonly<Ref<TransactionModel[] | undefined>>;
  subscriptions: Readonly<Ref<SubscriptionListItem[] | undefined>>;
  includeScheduled: Readonly<Ref<boolean>>;
  baseCurrency: Readonly<Ref<UserCurrencyModel | null>>;
}

/** Orders the two observed result sets and derives the compact snapshot without owning either request. */
export function useLatestRecordsProjection({
  transactions,
  subscriptions,
  includeScheduled,
  baseCurrency,
}: LatestRecordsProjectionOptions) {
  // Subscriptions whose current period is overdue or due within the next UPCOMING_DAYS_WINDOW days.
  const scheduledItems = computed<SubscriptionListItem[]>(() => {
    if (!includeScheduled.value || !subscriptions.value) return [];
    const today = new Date();
    return subscriptions.value.filter((sub) => {
      const period = sub.currentPeriod;
      if (!period) return false;
      if (period.status === SUBSCRIPTION_PERIOD_STATUSES.overdue) return true;
      if (period.status === SUBSCRIPTION_PERIOD_STATUSES.upcoming) {
        const daysUntilDue = differenceInCalendarDays(parseISO(period.dueDate), today);
        return daysUntilDue >= 0 && daysUntilDue <= UPCOMING_DAYS_WINDOW;
      }
      return false;
    });
  });

  // Scheduled items sorted: overdue first, then upcoming ascending by dueDate.
  const sortedScheduledItems = computed<SubscriptionListItem[]>(() => {
    return [...scheduledItems.value].sort((a, b) => {
      const aOverdue = a.currentPeriod?.status === SUBSCRIPTION_PERIOD_STATUSES.overdue;
      const bOverdue = b.currentPeriod?.status === SUBSCRIPTION_PERIOD_STATUSES.overdue;
      if (aOverdue !== bOverdue) return aOverdue ? -1 : 1;
      const aDate = a.currentPeriod?.dueDate ?? '';
      const bDate = b.currentPeriod?.dueDate ?? '';
      return aDate < bDate ? -1 : aDate > bDate ? 1 : 0;
    });
  });

  // Planned rows can carry a future date, which would otherwise put money that hasn't
  // moved yet at the top of "latest records".
  const pastTransactions = computed(() => {
    const now = new Date();
    return (transactions.value ?? []).filter((tx) => !isAfter(new Date(tx.time), now));
  });

  // Scheduled rows consume slots first; transactions fill whatever remains up to MAX_DISPLAY.
  const scheduledRows = computed(() => sortedScheduledItems.value.slice(0, MAX_DISPLAY));
  const txMaxDisplay = computed(() => Math.max(0, MAX_DISPLAY - scheduledRows.value.length));

  const { displayTransactions } = useTransactionsDisplay({
    transactions: pastTransactions,
    maxDisplay: txMaxDisplay,
  });
  const compactCashFlow = computed(() => {
    const code = baseCurrency.value?.currency?.code;
    if (!code || txMaxDisplay.value <= 0) return null;
    const items = displayTransactions.value.flatMap((item) => (isGroupRow(item) ? item.members.slice(0, 3) : [item]));
    const eligible = items.filter(
      (record) =>
        !record.isPlanned &&
        !record.isPending &&
        !record.isBalanceAdjustment &&
        !record.paymentParentId &&
        record.transferNature === TRANSACTION_TRANSFER_NATURE.not_transfer,
    );
    if (!eligible.length) return null;
    let income = 0;
    let expense = 0;
    for (const record of eligible) {
      const amount =
        record.currencyCode === code
          ? (record.paymentTotal ?? record.amount)
          : record.refCurrencyCode === code && record.paymentTotal == null
            ? record.refAmount
            : undefined;
      if (amount === undefined || !Number.isFinite(amount)) return null;
      if (record.transactionType === TRANSACTION_TYPES.income) income += amount;
      else expense += amount;
    }
    return { income, expense };
  });
  const visibleTransactionRows = computed(() => (txMaxDisplay.value > 0 ? displayTransactions.value.length : 0));

  return { scheduledItems, scheduledRows, pastTransactions, txMaxDisplay, compactCashFlow, visibleTransactionRows };
}
