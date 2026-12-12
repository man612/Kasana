<script lang="ts" setup>
import { useDateLocale } from '@/composable/use-date-locale';
import HintIcon from '@/components/common/hint-icon.vue';
import { useFormatCurrency } from '@/composable/formatters';
import { useAnimatedNumber } from '@/composable/use-animated-number';
import { calculatePercentageDifference } from '@/js/helpers/math/calculate-percentage-difference';
import ExcludeCategoriesMenu from '@/components/common/category-exclusions/exclude-categories-menu.vue';
import ExcludedCountBadge from '@/components/common/category-exclusions/excluded-count-badge.vue';
import { useCategoryExclusionsConfig } from '@/components/common/category-exclusions/use-category-exclusions-config';
import FitAmount from '@/components/common/fit-amount.vue';
import { buttonVariants } from '@/components/lib/ui/button';
import { Switch } from '@/components/lib/ui/switch';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ROUTES_NAMES } from '@/routes/constants';
import IncludePlannedMenuItem from '@/components/widgets/components/include-planned-menu-item.vue';
import { useIncludePlannedConfig, useWidgetConfigFlag } from '@/components/widgets/use-include-planned-config';
import { isSameMonth, parseISO } from 'date-fns';
import { ArrowDownRightIcon, ArrowUpRightIcon, WalletIcon } from '@lucide/vue';
import { computed } from 'vue';

import EmptyState from '../components/empty-state.vue';
import ErrorState from '../components/error-state.vue';
import LoadingState from '../components/loading-state.vue';
import WidgetWrapper from '../components/widget-wrapper.vue';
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
        <!-- Header: net flow amount + period -->
        <div class="mb-4">
          <div class="flex items-start justify-between gap-2">
            <div>
              <p
                class="text-2xl font-bold tracking-tight"
                :class="isPositiveFlow ? 'text-app-income-color' : 'text-app-expense-color'"
              >
                {{ isPositiveFlow ? '+' : '' }}{{ formatBaseCurrency(animatedNetFlow) }}
              </p>
              <p class="text-muted-foreground mt-0.5 text-xs font-medium tracking-tight uppercase">
                {{ periodLabel }}
              </p>
            </div>

            <!-- Comparison badge -->
            <div v-if="hasPrevData" class="flex flex-col items-end gap-0.5">
              <span
                v-if="isCurrentEmpty"
                class="bg-muted text-muted-foreground inline-flex items-center rounded-full px-2 py-0.5 text-xs font-semibold"
              >
                {{ $t('dashboard.widgets.cashFlow.notAvailable') }}
              </span>
              <span
                v-else
                class="inline-flex items-center gap-0.5 rounded-full px-2 py-0.5 text-xs font-semibold"
                :class="{
                  'bg-success-text/15 text-success-text': netFlowDiff > 0,
                  'bg-destructive-text/15 text-destructive-text': netFlowDiff < 0,
                  'bg-muted text-muted-foreground': netFlowDiff === 0,
                }"
              >
                <ArrowUpRightIcon v-if="netFlowDiff > 0" class="size-3" />
                <ArrowDownRightIcon v-else-if="netFlowDiff < 0" class="size-3" />
                {{ netFlowDiff > 0 ? '+' : '' }}{{ netFlowDiff }}%
              </span>
              <span class="text-muted-foreground text-[10px]">
                {{ $t('dashboard.widgets.cashFlow.vsPrevious') }}
              </span>
            </div>
          </div>
        </div>

        <!-- Flow bar visualization -->
        <div>
          <div class="bg-muted flex h-3 w-full overflow-hidden rounded-full">
            <template v-if="flowBarTotal > 0">
              <div
                class="bg-app-income-color transition-all duration-500 ease-out"
                :style="{ width: `${incomePercent}%` }"
              />
              <div class="bg-muted w-px shrink-0" />
              <div
                class="bg-app-expense-color transition-all duration-500 ease-out"
                :style="{ width: `${expensePercent}%` }"
              />
            </template>
          </div>
        </div>

        <!-- Stats grid -->
        <div class="grid grid-cols-3 gap-3">
          <!-- Income -->
          <div class="rounded-lg border p-3">
            <div class="text-muted-foreground mb-1 text-[11px] font-medium tracking-wider uppercase">
              {{ $t('dashboard.widgets.cashFlow.income') }}
            </div>
            <FitAmount :value="animatedIncome" :target="income" class="text-app-income-color text-amount text-sm" />
          </div>

          <!-- Expenses -->
          <div class="rounded-lg border p-3">
            <div class="text-muted-foreground mb-1 text-[11px] font-medium tracking-wider uppercase">
              {{ $t('dashboard.widgets.cashFlow.expenses') }}
            </div>
            <FitAmount
              :value="animatedExpenses"
              :target="expenses"
              class="text-app-expense-color text-amount text-sm"
            />
          </div>

          <!-- Savings rate -->
          <div class="rounded-lg border p-3">
            <div class="text-muted-foreground mb-1 text-[11px] font-medium tracking-wider uppercase">
              {{ $t('dashboard.widgets.cashFlow.saved') }}
            </div>
            <div
              class="text-amount text-sm"
              :class="savingsRate >= 0 ? 'text-app-income-color' : 'text-app-expense-color'"
            >
              {{ savingsRate }}%
            </div>
          </div>
        </div>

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
