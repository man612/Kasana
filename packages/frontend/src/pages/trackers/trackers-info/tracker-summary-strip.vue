<script setup lang="ts">
import { useFormatCurrency } from '@/composable/formatters';
import { cn } from '@/lib/utils';
import { TRACKER_LIMIT_KINDS, type TrackerModel, type TrackerStatsResponse } from '@bt/shared/types';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import type { TrackerTimeStatus } from '../tracker-time-status';
import { utilizationClasses } from '../utilization-classes';
import { getTrackerLimitSummary } from './tracker-summary';

const props = defineProps<{
  tracker: Pick<TrackerModel, 'limitAmount' | 'limitKind' | 'startDate' | 'endDate'>;
  summary?: TrackerStatsResponse['summary'];
  transactionsRange: string | null;
  timeStatus: TrackerTimeStatus;
  isPending: boolean;
}>();

const { t } = useI18n();
const { formatBaseCurrency } = useFormatCurrency();

interface StripCell {
  key: string;
  label: string;
  value: string;
  valueClass?: string;
  hint?: string | null;
  isPending?: boolean;
}

const netClass = (amount: number) => (amount < 0 ? 'text-app-expense-color' : 'text-app-income-color');

const STRIP_LABEL_KEYS = {
  limit: 'budgets.details.strip.limit',
  spent: 'budgets.details.strip.spent',
  left: 'budgets.details.strip.left',
  income: 'budgets.details.strip.income',
  expenses: 'budgets.details.strip.expenses',
  net: 'budgets.details.strip.net',
  transactions: 'budgets.details.strip.transactions',
} as const;

const LIMIT_STRIP_LABEL_KEYS: Record<
  TRACKER_LIMIT_KINDS,
  { limit: string; spent: string; left: string; over: string }
> = {
  [TRACKER_LIMIT_KINDS.spending]: {
    limit: STRIP_LABEL_KEYS.limit,
    spent: STRIP_LABEL_KEYS.spent,
    left: STRIP_LABEL_KEYS.left,
    over: 'budgets.details.strip.overBy',
  },
  [TRACKER_LIMIT_KINDS.incomeTarget]: {
    limit: 'budgets.limitKind.kinds.income_target.amountLabel',
    spent: 'budgets.details.strip.earned',
    left: 'budgets.details.strip.toGo',
    over: 'budgets.details.strip.aboveTargetBy',
  },
  [TRACKER_LIMIT_KINDS.incomeCap]: {
    limit: 'budgets.limitKind.kinds.income_cap.amountLabel',
    spent: 'budgets.details.strip.earned',
    left: 'budgets.details.strip.headroom',
    over: 'budgets.details.strip.overBy',
  },
};

const stripCells = computed<StripCell[]>(() => {
  const limitAmount = props.tracker.limitAmount;
  const limitKind = props.tracker.limitKind;
  const limitLabels = LIMIT_STRIP_LABEL_KEYS[limitKind];
  const loaded = props.summary;
  if (!loaded) {
    const keys = limitAmount
      ? (['limit', 'spent', 'left', 'income', 'net'] as const)
      : (['income', 'expenses', 'net', 'transactions'] as const);
    return keys.map((key) => ({
      key,
      label: t({ ...STRIP_LABEL_KEYS, ...limitLabels }[key]),
      value: key === 'limit' && limitAmount ? formatBaseCurrency(limitAmount) : '—',
      isPending: key !== 'limit' && props.isPending,
    }));
  }

  const income = loaded.actualIncome;
  const expenses = loaded.actualExpense;
  const balance = loaded.balance;
  const incomeCell: StripCell = {
    key: 'income',
    label: t('budgets.details.strip.income'),
    value: formatBaseCurrency(income),
    valueClass: 'text-app-income-color',
  };
  const netCell: StripCell = {
    key: 'net',
    label: t('budgets.details.strip.net'),
    value: formatBaseCurrency(balance),
    valueClass: netClass(balance),
  };

  if (!limitAmount) {
    return [
      incomeCell,
      {
        key: 'expenses',
        label: t('budgets.details.strip.expenses'),
        value: formatBaseCurrency(expenses),
        valueClass: 'text-app-expense-color',
      },
      netCell,
      {
        key: 'transactions',
        label: t('budgets.details.strip.transactions'),
        value: String(loaded.transactionsCount),
        hint: props.transactionsRange,
      },
    ];
  }

  const { spent, left, rate, dailyPace } = getTrackerLimitSummary({
    limitAmount,
    limitKind,
    summary: loaded,
    timeStatus: props.timeStatus,
  });
  const isOver = left < 0;
  const overClass = limitKind === TRACKER_LIMIT_KINDS.incomeTarget ? 'text-success-text' : 'text-app-expense-color';

  return [
    { key: 'limit', label: t(limitLabels.limit), value: formatBaseCurrency(limitAmount) },
    {
      key: 'spent',
      label: t(limitLabels.spent),
      value: formatBaseCurrency(spent),
      valueClass: utilizationClasses({ rate, tracker: props.tracker }).text,
      hint: `${Math.round(rate)}%`,
    },
    {
      key: 'left',
      label: t(isOver ? limitLabels.over : limitLabels.left),
      value: formatBaseCurrency(Math.abs(left)),
      valueClass: isOver ? overClass : undefined,
      hint: dailyPace === null ? null : t('budgets.details.strip.perDay', { amount: formatBaseCurrency(dailyPace) }),
    },
    incomeCell,
    netCell,
  ];
});
</script>

<template>
  <div class="overflow-hidden">
    <div
      :class="
        cn(
          '-mr-px -mb-px grid grid-cols-1',
          stripCells.length === 5 ? '@md/tracker:grid-cols-3 @2xl/tracker:grid-cols-5' : '@2xl/tracker:grid-cols-4',
        )
      "
    >
      <div
        v-for="cell in stripCells"
        :key="cell.key"
        class="border-border flex min-w-0 items-baseline justify-between gap-3 border-r border-b px-3 py-2 @md/tracker:block @md/tracker:px-4 @md/tracker:py-3"
      >
        <div
          class="text-muted-foreground min-w-0 truncate text-xs font-medium @md/tracker:text-sm @md/tracker:tracking-wide @md/tracker:uppercase"
        >
          {{ cell.label }}
        </div>
        <div
          class="flex shrink-0 flex-wrap items-baseline justify-end gap-x-1.5 tabular-nums @md/tracker:mt-0.5 @md/tracker:justify-start"
        >
          <span v-if="cell.isPending" class="bg-muted my-1 inline-block h-5 w-16 animate-pulse rounded" />
          <span v-else :class="cn('text-base font-bold @md/tracker:text-lg', cell.valueClass)">{{ cell.value }}</span>
          <span
            v-if="cell.hint"
            :class="
              cn(
                'text-muted-foreground truncate text-xs font-medium',
                cell.key === 'transactions' && 'hidden @md/tracker:inline',
              )
            "
          >
            {{ cell.hint }}
          </span>
        </div>
      </div>
    </div>
  </div>
</template>
