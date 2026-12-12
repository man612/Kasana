<template>
  <div class="flex flex-col">
    <div ref="containerRef" class="relative h-80 w-full">
      <svg ref="svgRef" tabindex="-1" class="h-full w-full"></svg>

      <!-- Tooltip -->
      <div
        v-show="tooltip.visible"
        ref="tooltipRef"
        data-testid="trends-cumulative-readout"
        class="pointer-events-none absolute z-10"
        :style="{ left: `${tooltip.x}px`, top: `${tooltip.y}px` }"
      >
        <ChartTooltip>
          <ChartTooltipHeader>{{ tooltip.monthLabel }}</ChartTooltipHeader>
          <ChartTooltipRow
            :color="metricColor"
            :label="t('analytics.trends.chart.selectedPeriod')"
            :value="formatBaseCurrency(tooltip.currentValue)"
          />
          <ChartTooltipRow :value="formatBaseCurrency(tooltip.previousValue)">
            <template #label>
              <span
                class="mr-2 inline-block size-2 shrink-0 rounded-full border-2 bg-transparent"
                :style="{ borderColor: metricColorFaded }"
              />
              {{ t('analytics.trends.chart.comparisonPeriod') }}
            </template>
          </ChartTooltipRow>
          <div class="text-card-tooltip-muted mt-1 text-xs italic">
            {{ t('analytics.trends.chart.cumulativeNote') }}
          </div>
        </ChartTooltip>
      </div>
    </div>

    <!-- Legend -->
    <div class="mt-4 flex flex-wrap items-center justify-center gap-4 text-sm">
      <div class="flex items-center gap-2">
        <span class="inline-block h-0.5 w-4 rounded-full" :style="{ backgroundColor: metricColor }"></span>
        <span class="text-muted-foreground">{{ t('analytics.trends.chart.selectedPeriod') }}</span>
      </div>
      <div class="flex items-center gap-2">
        <span
          class="inline-block h-0.5 w-4 rounded-full border-2 border-dashed"
          :style="{ borderColor: metricColorFaded }"
        ></span>
        <span class="text-muted-foreground">{{ t('analytics.trends.chart.comparisonPeriod') }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { type MetricType } from '@/common/utils/analytics-metric';
import { currentTheme } from '@/common/utils/color-theme';
import { ChartTooltip, ChartTooltipHeader, ChartTooltipRow } from '@/components/common/charts/chart-tooltip';
import { useFormatCurrency } from '@/composable';
import { getChartColors } from '@/composable/charts/chart-colors';
import { formatAxisCurrency } from '@/composable/charts/format-axis-currency';
import { useChartTooltipPosition } from '@/composable/charts/use-chart-tooltip-position';
import type { CumulativeMonthData } from '@bt/shared/types';
import { useResizeObserver } from '@vueuse/core';
import { computed, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { type CumulativeReadout, renderCumulativeChart } from './render-cumulative-chart';

const props = defineProps<{
  currentPeriodData: CumulativeMonthData[];
  previousPeriodData: CumulativeMonthData[];
  metric: MetricType;
}>();

const { t, locale } = useI18n();
const { formatBaseCurrency, getCurrencySymbol } = useFormatCurrency();

// Metric-specific colors
const METRIC_COLORS = {
  expenses: { main: 'rgb(239, 68, 68)', faded: 'rgba(239, 68, 68, 0.5)', area: 'rgba(239, 68, 68, 0.1)' },
  income: { main: 'rgb(34, 197, 94)', faded: 'rgba(34, 197, 94, 0.5)', area: 'rgba(34, 197, 94, 0.1)' },
};

const metricColor = computed(() => METRIC_COLORS[props.metric].main);
const metricColorFaded = computed(() => METRIC_COLORS[props.metric].faded);

const containerRef = ref<HTMLDivElement | null>(null);
const svgRef = ref<SVGSVGElement | null>(null);
const tooltipRef = ref<HTMLDivElement | null>(null);

const tooltip = reactive({
  visible: false,
  x: 0,
  y: 0,
  monthLabel: '',
  currentValue: 0,
  previousValue: 0,
});

const { updateTooltipPosition } = useChartTooltipPosition({
  containerRef,
  tooltipRef,
  tooltip,
});

const getColors = () => {
  const { grid, text } = getChartColors();
  const m = METRIC_COLORS[props.metric];
  return {
    grid,
    text,
    currentYear: m.main,
    previousYear: m.faded,
    areaFill: m.area,
  };
};

const formatAxisValue = (value: number) => formatAxisCurrency({ value, symbol: getCurrencySymbol() });

const describeReadout = ({ monthLabel, currentValue, previousValue }: CumulativeReadout) =>
  [
    monthLabel,
    `${t('analytics.trends.chart.selectedPeriod')}: ${formatBaseCurrency(currentValue)}`,
    `${t('analytics.trends.chart.comparisonPeriod')}: ${formatBaseCurrency(previousValue)}`,
    t('analytics.trends.chart.cumulativeNote'),
  ].join(', ');

const renderChart = () => {
  if (!svgRef.value || !containerRef.value) return;
  renderCumulativeChart({
    element: svgRef.value,
    container: containerRef.value,
    getColors,
    currentPeriodData: props.currentPeriodData,
    previousPeriodData: props.previousPeriodData,
    formatAxisValue,
    describeReadout,
    isTooltipVisible: () => tooltip.visible,
    showTooltip(position, readout) {
      Object.assign(tooltip, readout, { visible: true });
      updateTooltipPosition(position);
    },
    moveTooltip: updateTooltipPosition,
    hideTooltip() {
      tooltip.visible = false;
    },
  });
};

useResizeObserver(containerRef, renderChart);

watch(
  [() => props.currentPeriodData, () => props.previousPeriodData, () => props.metric, currentTheme, locale],
  renderChart,
  { deep: true, flush: 'post' },
);
</script>

<style scoped>
svg :deep([data-cumulative-month]:focus-visible) {
  outline: 2px solid var(--ring);
  outline-offset: -2px;
}
</style>
