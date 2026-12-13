<template>
  <div class="flex flex-col">
    <div ref="containerRef" class="relative h-100 w-full">
      <svg ref="svgRef" class="h-full w-full"></svg>

      <!-- Tooltip -->
      <div
        v-show="tooltip.visible"
        ref="tooltipRef"
        class="pointer-events-none absolute z-10"
        :style="{ left: `${tooltip.x}px`, top: `${tooltip.y}px` }"
      >
        <ChartTooltip>
          <ChartTooltipHeader>{{ tooltip.period }}</ChartTooltipHeader>
          <ChartTooltipRow
            color="var(--app-income-color)"
            :label="t('analytics.cashFlow.income')"
            :value="formatBaseCurrency(tooltip.income)"
          />
          <ChartTooltipRow
            color="var(--app-expense-color)"
            :label="t('analytics.cashFlow.expenses')"
            :value="formatBaseCurrency(tooltip.expenses)"
          />
          <ChartTooltipDivider />
          <ChartTooltipRow
            total
            :label="t('analytics.cashFlow.netFlow')"
            :value="formatBaseCurrency(tooltip.netFlow)"
            :value-class="tooltip.netFlow >= 0 ? 'text-app-income-color' : 'text-app-expense-color'"
          />
        </ChartTooltip>
      </div>
    </div>

    <!-- Legend -->
    <div class="mt-4 flex flex-wrap items-center justify-center gap-4 text-sm">
      <div class="flex items-center gap-2">
        <span class="bg-app-income-color inline-block size-3 rounded-sm"></span>
        <span class="text-muted-foreground">{{ t('analytics.cashFlow.income') }}</span>
      </div>
      <div class="flex items-center gap-2">
        <span class="bg-app-expense-color inline-block size-3 rounded-sm"></span>
        <span class="text-muted-foreground">{{ t('analytics.cashFlow.expenses') }}</span>
      </div>
      <div v-if="showMovingAverage" class="flex items-center gap-2">
        <span class="inline-block h-0.5 w-4 rounded-full bg-blue-500"></span>
        <span class="text-muted-foreground">{{ t('analytics.cashFlow.trendLine') }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { currentTheme } from '@/common/utils/color-theme';
import {
  ChartTooltip,
  ChartTooltipDivider,
  ChartTooltipHeader,
  ChartTooltipRow,
} from '@/components/common/charts/chart-tooltip';
import { useFormatCurrency } from '@/composable';
import { getChartColors } from '@/composable/charts/chart-colors';
import { formatAxisCurrency } from '@/composable/charts/format-axis-currency';
import { useChartTooltipPosition } from '@/composable/charts/use-chart-tooltip-position';
import { useDateLocale } from '@/composable/use-date-locale';
import type { Period } from '@/composable/use-period-navigation';
import type { CashFlowPeriodData } from '@bt/shared/types';
import { format as formatISODate, parseISO } from 'date-fns';
import { useResizeObserver } from '@vueuse/core';
import { computed, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { renderCashFlowPlot } from './cash-flow-chart-plot';
import { buildCashFlowChartSeries, type CashFlowChartPoint } from './cash-flow-chart-series';
import type { ChartType } from './chart-type-switcher.vue';

const props = defineProps<{
  data: CashFlowPeriodData[];
  chartType: ChartType;
  showMovingAverage?: boolean;
  highlightedPeriod?: Period;
}>();

const emit = defineEmits<{
  selectPeriod: [value: Period];
}>();

const highlightedKey = computed(() => {
  const period = props.highlightedPeriod;
  return period ? `${formatISODate(period.from, 'yyyy-MM-dd')}|${formatISODate(period.to, 'yyyy-MM-dd')}` : null;
});

function handleClick(_event: MouseEvent, d: CashFlowChartPoint) {
  emit('selectPeriod', { from: parseISO(d.periodStart), to: parseISO(d.periodEnd) });
}

const { t } = useI18n();
const { format, locale } = useDateLocale();
const { formatBaseCurrency, getCurrencySymbol } = useFormatCurrency();

const containerRef = ref<HTMLDivElement | null>(null);
const svgRef = ref<SVGSVGElement | null>(null);
const tooltipRef = ref<HTMLDivElement | null>(null);

const tooltip = reactive({
  visible: false,
  x: 0,
  y: 0,
  period: '',
  income: 0,
  expenses: 0,
  netFlow: 0,
});

const { updateTooltipPosition } = useChartTooltipPosition({
  containerRef,
  tooltipRef,
  tooltip,
});

const getColors = () => {
  const { grid, text, appIncome, appExpense } = getChartColors();
  return {
    grid,
    text,
    income: appIncome,
    expenses: appExpense,
    movingAverage: 'rgb(59, 130, 246)', // blue-500
  };
};

const formatPeriodLabel = (periodStart: string): string => {
  const date = parseISO(periodStart);
  return format(date, 'MMM yy');
};

const chartData = computed(() => buildCashFlowChartSeries({ data: props.data }));

const renderChart = () => {
  if (!svgRef.value || !containerRef.value || chartData.value.length === 0) return;

  renderCashFlowPlot({
    host: svgRef.value,
    width: containerRef.value.clientWidth,
    height: containerRef.value.clientHeight,
    series: {
      points: chartData.value,
      type: props.chartType,
      showMovingAverage: props.showMovingAverage,
      highlightedKey: highlightedKey.value,
    },
    colors: getColors(),
    format: { formatPeriodLabel, formatAxisValue },
    interaction: { handleMouseEnter, handleMouseMove, handleMouseLeave, handleClick },
  });
};

const formatAxisValue = (value: number) => formatAxisCurrency({ value, symbol: getCurrencySymbol() });

function handleMouseEnter(event: MouseEvent, d: CashFlowChartPoint) {
  const startDate = parseISO(d.periodStart);
  const endDate = parseISO(d.periodEnd);
  const isSameMonth = startDate.getMonth() === endDate.getMonth() && startDate.getFullYear() === endDate.getFullYear();

  tooltip.period = isSameMonth
    ? format(startDate, 'MMMM yyyy')
    : `${format(startDate, 'MMM d')} - ${format(endDate, 'MMM d, yyyy')}`;
  tooltip.income = d.income;
  tooltip.expenses = d.expensesValue;
  tooltip.netFlow = d.netFlow;
  tooltip.visible = true;

  updateTooltipPosition(event);
}

function handleMouseMove(event: MouseEvent) {
  updateTooltipPosition(event);
}

function handleMouseLeave() {
  tooltip.visible = false;
}

useResizeObserver(containerRef, renderChart);

watch(
  [
    () => props.data,
    () => props.chartType,
    () => props.showMovingAverage,
    () => props.highlightedPeriod,
    locale,
    currentTheme,
  ],
  renderChart,
  { deep: true },
);
</script>
