<script lang="ts" setup>
import { useDateLocale } from '@/composable/use-date-locale';
import HintIcon from '@/components/common/hint-icon.vue';
import { useFormatCurrency } from '@/composable/formatters';
import { useAnimatedNumber } from '@/composable/use-animated-number';
import { calculatePercentageDifference } from '@/js/helpers/math/calculate-percentage-difference';
import ExcludeCategoriesMenu from '@/components/common/category-exclusions/exclude-categories-menu.vue';
import ExcludedCountBadge from '@/components/common/category-exclusions/excluded-count-badge.vue';
import { useCategoryExclusionsConfig } from '@/components/common/category-exclusions/use-category-exclusions-config';
import { buttonVariants } from '@/components/lib/ui/button';
import { Switch } from '@/components/lib/ui/switch';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ROUTES_NAMES } from '@/routes/constants';
import IncludePlannedMenuItem from '@/components/widgets/components/include-planned-menu-item.vue';
import { useIncludePlannedConfig, useWidgetConfigFlag } from '@/components/widgets/use-include-planned-config';
import { isSameMonth, parseISO } from 'date-fns';
import { ArrowUpRightIcon, WalletIcon } from '@lucide/vue';
import { computed } from 'vue';

import EmptyState from '../components/empty-state.vue';
import ErrorState from '../components/error-state.vue';
import LoadingState from '../components/loading-state.vue';
import WidgetWrapper from '../components/widget-wrapper.vue';
import CashFlowWidgetReadout, { type CashFlowSummary } from './cash-flow-widget-readout.vue';
import CashFlowWidgetTrend from './cash-flow-widget-trend.vue';
import { useCashFlowData } from './use-cash-flow-data';

defineOptions({ name: 'cash-flow-widget' });

const props = defineProps<{
  selectedPeriod: { from: Date; to: Date };
}>();

const { formatBaseCurrency } = useFormatCurrency();

const { widgetConfigRef, excludedCategoryIds, persistExcludedCategories } = useCategoryExclusionsConfig();
const { includePlanned } = useIncludePlannedConfig();

const { isOn: showSavingsRateLine, setFlag: setShowSavingsRateLine } = useWidgetConfigFlag({
  key: 'showSavingsRateLine',
  saveErrorKey: 'errors.api.unexpectedError',
});

const onToggleSavingsRateLine = async (value: boolean) => {
  await setShowSavingsRateLine({ value });
};

const {
  currentTotals,
  prevNetFlow,
  trendPeriods,
  unionPeriods,
  hasCurrentData,
  hasPrevData,
  isFetching,
  isInitialLoading,
  isError,
  retry,
  isCurrentEmpty,
  isEmpty,
} = useCashFlowData({ selectedPeriod: () => props.selectedPeriod, excludedCategoryIds, includePlanned });

const income = computed(() => currentTotals.value.income);
const expenses = computed(() => currentTotals.value.expenses);
const netFlow = computed(() => currentTotals.value.netFlow);
const savingsRate = computed(() => currentTotals.value.savingsRate);

const { displayValue: animatedIncome } = useAnimatedNumber({ value: income });
const { displayValue: animatedExpenses } = useAnimatedNumber({ value: expenses });
const { displayValue: animatedNetFlow } = useAnimatedNumber({ value: netFlow });

// Flow bar proportions. Either side can be negative — a period whose refunds outweigh its purchases
// reports negative expenses — so the bar compares magnitudes.
const flowBarTotal = computed(() => Math.abs(income.value) + Math.abs(expenses.value));

const incomePercent = computed(() => {
  if (flowBarTotal.value === 0) return 50;
  return Math.max(5, (Math.abs(income.value) / flowBarTotal.value) * 100);
});

const expensePercent = computed(() => {
  if (flowBarTotal.value === 0) return 50;
  return Math.max(5, (Math.abs(expenses.value) / flowBarTotal.value) * 100);
});

// Percentage change vs previous period
const netFlowDiff = computed(() => Number(calculatePercentageDifference(netFlow.value, prevNetFlow.value).toFixed(1)));

const { format } = useDateLocale();
const periodLabel = computed(() => {
  const { from, to } = props.selectedPeriod;
  if (isSameMonth(from, to)) {
    return format(from, 'MMMM yyyy');
  }
  return `${format(from, 'd MMM')} - ${format(to, 'PP')}`;
});

const isPositiveFlow = computed(() => netFlow.value >= 0);

const summary = computed<CashFlowSummary>(() => ({
  net: { display: animatedNetFlow.value, positive: isPositiveFlow.value },
  periodLabel: periodLabel.value,
  comparison: hasPrevData.value ? { available: !isCurrentEmpty.value, diff: netFlowDiff.value } : null,
  proportions: flowBarTotal.value > 0 ? { income: incomePercent.value, expenses: expensePercent.value } : null,
  stats: {
    income: { display: animatedIncome.value, target: income.value },
    expenses: { display: animatedExpenses.value, target: expenses.value },
    savingsRate: savingsRate.value,
  },
}));

const trendBuckets = computed(() => {
  const apiPeriods = unionPeriods.value;

  // Past periods come from the union response; the current period uses currentTotals.
  if (!apiPeriods.length && !hasCurrentData.value) return [];

  return trendPeriods.value.map((bucket) => {
    if (bucket.isCurrent) {
      return { ...bucket, income: income.value, netFlow: netFlow.value };
    }

    const totals = { income: 0, netFlow: 0 };
    for (const ap of apiPeriods) {
      const apStart = parseISO(ap.periodStart);
      if (apStart >= bucket.from && apStart <= bucket.to) {
        totals.income += ap.income;
        totals.netFlow += ap.netFlow;
      }
    }

    return { ...bucket, ...totals };
  });
});
</script>

<template>
  <WidgetWrapper :is-fetching="isFetching">
    <template #title>
      <span class="inline-flex items-center gap-1">
        {{ $t('dashboard.widgets.cashFlow.title') }}

        <HintIcon :content="$t('dashboard.widgets.cashFlow.description')" />

        <ExcludedCountBadge
          v-if="excludedCategoryIds.length"
          :count="excludedCategoryIds.length"
          test-id="cf-excluded-badge"
        />
      </span>
    </template>

    <template v-if="widgetConfigRef" #action>
      <DesktopOnlyTooltip v-if="!isEmpty && !isInitialLoading" :content="$t('dashboard.widgets.cashFlow.viewDetails')">
        <span class="inline-flex">
          <router-link
            :class="buttonVariants({ variant: 'ghost', size: 'icon-sm', class: 'text-muted-foreground' })"
            :to="{ name: ROUTES_NAMES.analyticsCashFlow }"
            :aria-label="$t('dashboard.widgets.cashFlow.viewDetails')"
          >
            <ArrowUpRightIcon class="size-4" />
          </router-link>
        </span>
      </DesktopOnlyTooltip>

      <ExcludeCategoriesMenu
        :excluded-category-ids="excludedCategoryIds"
        test-id-prefix="cf"
        @save="persistExcludedCategories"
      >
        <IncludePlannedMenuItem test-id-prefix="cf" />
        <div class="flex items-center justify-between gap-2 rounded-md px-2 py-2">
          <span class="text-sm font-medium">{{ $t('dashboard.widgets.cashFlow.savingsRateLine') }}</span>
          <Switch
            class="shrink-0"
            :model-value="showSavingsRateLine"
            data-testid="cf-savings-rate-line-switch"
            @update:model-value="onToggleSavingsRateLine"
          />
        </div>
      </ExcludeCategoriesMenu>
    </template>

    <ErrorState v-if="isError" :message="$t('errors.api.unexpectedError')" @retry="retry" />

    <template v-else-if="isInitialLoading">
      <LoadingState />
    </template>

    <template v-else-if="isEmpty && !isFetching">
      <EmptyState>
        <WalletIcon class="size-32" />
      </EmptyState>
    </template>

    <template v-else>
      <div class="flex h-full flex-col gap-3">
        <CashFlowWidgetReadout :summary="summary" :format-base-currency="formatBaseCurrency" />

        <CashFlowWidgetTrend
          :buckets="trendBuckets"
          :show-savings-rate-line="showSavingsRateLine"
          :format-date="format"
          :format-base-currency="formatBaseCurrency"
        />
      </div>
    </template>
  </WidgetWrapper>
</template>
