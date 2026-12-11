<template>
  <div class="flex flex-col">
    <div ref="containerRef" class="relative h-80 w-full">
      <svg ref="svgRef" tabindex="-1" :class="['h-full w-full', { 'pointer-events-none': isTooltipInteracting }]"></svg>

      <!-- Tooltip -->
      <div
        v-show="tooltip.visible"
        ref="tooltipRef"
        data-testid="trends-period-tooltip"
        :class="[
          'absolute',
          !isTouchDevice || tooltip.isAverage ? 'pointer-events-none z-10' : 'pointer-events-auto z-50',
        ]"
        :style="{ left: `${tooltip.x}px`, top: `${tooltip.y}px` }"
        @mouseenter="isTooltipInteracting = true"
        @mouseleave="handleTooltipMouseLeave"
        @touchstart.stop="isTooltipInteracting = true"
      >
        <ChartTooltip>
          <!-- Average line tooltip -->
          <template v-if="tooltip.isAverage">
            <ChartTooltipRow
              :color="AVERAGE_LINE_COLOR"
              :label="t('analytics.trends.monthlyComparison.average')"
              :value="formatBaseCurrency(tooltip.value)"
            />
          </template>
          <!-- Bar tooltips -->
          <template v-else>
            <ChartTooltipHeader>{{ tooltip.period }}</ChartTooltipHeader>
            <!-- Category-specific tooltip with total -->
            <template v-if="tooltip.categoryName">
              <ChartTooltipRow
                :color="tooltip.categoryColor"
                :label="tooltip.categoryName"
                :value="formatBaseCurrency(tooltip.value)"
              />
              <ChartTooltipRow
                v-if="tooltip.totalValue !== undefined"
                :label="t('analytics.trends.monthlyComparison.total')"
                :value="formatBaseCurrency(tooltip.totalValue)"
              />
            </template>
            <!-- Total tooltip (non-stacked bars) -->
            <ChartTooltipRow v-else :label="metricLabel" :value="formatBaseCurrency(tooltip.value)" />

            <template v-if="tooltip.momChange !== undefined">
              <ChartTooltipDivider />
              <ChartTooltipRow
                :label="t(`analytics.trends.monthlyComparison.vsPrevious.${granularity}`)"
                :value="`${tooltip.momChange > 0 ? '+' : ''}${tooltip.momChange}%`"
                :value-class="getChangeColorClass(tooltip.momChange)"
              />
            </template>
            <!-- View transactions link (shown on touch devices) -->
            <button
              v-if="isTouchDevice && tooltip.periodStart && tooltip.periodEnd"
              type="button"
              class="text-primary-text mt-2 block w-full text-left text-sm font-medium underline"
              @touchstart.stop
              @touchend.stop="handleSelectMonthClick"
              @click.stop.prevent="handleSelectMonthClick"
            >
              {{ t(`analytics.trends.monthlyComparison.show.${granularity}`) }} →
            </button>
          </template>
        </ChartTooltip>
      </div>
    </div>

    <!-- Legend -->
    <div class="mt-3 flex flex-wrap items-center justify-center gap-x-1 gap-y-1 text-xs">
      <template v-if="hasStackedBars && (scopeCategoryId || detail)">
        <div v-for="cat in chartCategories" :key="cat.categoryId" class="flex h-7 items-center gap-1.5 px-2">
          <span class="inline-block size-2.5 shrink-0 rounded-sm" :style="{ backgroundColor: cat.color }"></span>
          <span class="text-muted-foreground">{{ cat.name }}</span>
        </div>
      </template>
      <template v-else-if="hasStackedBars">
        <DesktopOnlyTooltip
          v-for="cat in chartCategories"
          :key="cat.categoryId"
          :content="$t('analytics.trends.legend.hide')"
        >
          <Button
            variant="ghost"
            size="sm"
            class="h-7 gap-1.5 px-2 text-xs"
            @click="emit('hide-category', { categoryId: cat.categoryId })"
          >
            <span class="inline-block size-2.5 shrink-0 rounded-sm" :style="{ backgroundColor: cat.color }"></span>
            <span class="text-muted-foreground">{{ cat.name }}</span>
          </Button>
        </DesktopOnlyTooltip>
      </template>
      <template v-else>
        <div class="flex items-center gap-1.5 px-2">
          <span class="inline-block size-2.5 rounded-sm" :style="{ backgroundColor: singleBarColor }"></span>
          <span class="text-muted-foreground">{{ metricLabel }}</span>
        </div>
      </template>

      <DesktopOnlyTooltip
        v-for="cat in hiddenCategories"
        :key="`hidden-${cat.id}`"
        :content="$t('analytics.trends.legend.show')"
      >
        <Button
          variant="ghost"
          size="sm"
          class="h-7 gap-1.5 px-2 text-xs"
          @click="emit('show-category', { categoryId: cat.id })"
        >
          <EyeOffIcon class="text-muted-foreground size-3 shrink-0" />
          <span class="text-muted-foreground line-through">{{ cat.name }}</span>
        </Button>
      </DesktopOnlyTooltip>

      <div v-if="showAverageLine" class="flex items-center gap-1.5 px-2">
        <span class="inline-block h-0.5 w-3" :style="{ background: AVERAGE_LINE_COLOR, borderStyle: 'dashed' }"></span>
        <span class="text-muted-foreground">{{ t('analytics.trends.monthlyComparison.average') }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { type MetricType, isGoodChange } from '@/common/utils/analytics-metric';
import { isRemainderRow } from '@/common/utils/category-tree';
import { currentTheme } from '@/common/utils/color-theme';
import {
  ChartTooltip,
  ChartTooltipDivider,
  ChartTooltipHeader,
  ChartTooltipRow,
} from '@/components/common/charts/chart-tooltip';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { useFormatCurrency } from '@/composable';
import { getChartColors } from '@/composable/charts/chart-colors';
import { formatAxisCurrency } from '@/composable/charts/format-axis-currency';
import { AVERAGE_LINE_COLOR } from '@/composable/charts/render-average-line';
import { useChartTooltipPosition } from '@/composable/charts/use-chart-tooltip-position';
import { useDateLocale } from '@/composable/use-date-locale';
import { type Period } from '@/composable/use-period-navigation';
import { useCategoriesStore } from '@/stores/categories/categories';
import { type CashFlowCategoryData, type CashFlowPeriodData } from '@bt/shared/types';
import { EyeOffIcon } from '@lucide/vue';
import { useResizeObserver } from '@vueuse/core';
import { endOfMonth, parseISO, startOfMonth } from 'date-fns';
import { storeToRefs } from 'pinia';
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { type BarGranularity } from '../group-periods';
import { METRIC_LABEL_KEYS } from '../metric-labels';
import { type TrendsFilters, getScopeCategoryId } from '../trends-filters';

import { renderMonthlyComparisonPlot, setMonthlyComparisonSegmentHighlight } from './monthly-comparison-plot';
import {
  buildMonthlyComparisonSeries,
  getMonthlyComparisonAverage,
  getMonthlyComparisonCategoryAmount,
  getMonthlyComparisonChartCategories,
  type MonthlyComparisonPoint,
} from './monthly-comparison-series';

const props = defineProps<{
  periods: CashFlowPeriodData[];
  metric: MetricType;
  filters: TrendsFilters;
  colors: Record<string, string>;
  detail?: boolean;
  granularity: BarGranularity;
}>();

const emit = defineEmits<{
  'hide-category': [payload: { categoryId: string }];
  'show-category': [payload: { categoryId: string }];
  'select-period': [payload: Period];
}>();

const { t } = useI18n();
const { format, locale } = useDateLocale();
const { formatBaseCurrency, getCurrencySymbol } = useFormatCurrency();

const { categories } = storeToRefs(useCategoriesStore());

// Detect touch device by touch capabilities
const isTouchDevice = ref(false);
onMounted(() => {
  isTouchDevice.value = 'ontouchstart' in window || navigator.maxTouchPoints > 0;
});

const containerRef = ref<HTMLDivElement | null>(null);
const svgRef = ref<SVGSVGElement | null>(null);
const tooltipRef = ref<HTMLDivElement | null>(null);

const tooltip = reactive({
  visible: false,
  x: 0,
  y: 0,
  period: '',
  value: 0,
  totalValue: undefined as number | undefined,
  momChange: undefined as number | undefined,
  categoryName: undefined as string | undefined,
  categoryColor: undefined as string | undefined,
  isAverage: false,
  // Navigation data
  periodStart: undefined as string | undefined,
  periodEnd: undefined as string | undefined,
});

// Flag to prevent chart interactions while tooltip link is being clicked
const isTooltipInteracting = ref(false);

const { updateTooltipPosition } = useChartTooltipPosition({
  containerRef,
  tooltipRef,
  tooltip,
});

const scopeCategoryId = computed(() => getScopeCategoryId({ filters: props.filters }));

const decorateCategory = (cat: CashFlowCategoryData): CashFlowCategoryData => ({
  ...cat,
  color: props.colors[cat.categoryId] ?? cat.color,
  name: isRemainderRow({
    id: cat.categoryId,
    scopeId: scopeCategoryId.value,
    detail: !!props.detail,
    categories: categories.value,
  })
    ? t('analytics.trends.categoryBreakdown.noSubcategory', { name: cat.name })
    : cat.name,
});

// Check if we have stacked bars (multiple categories with data for current metric)
const hasStackedBars = computed(() => {
  return chartCategories.value.length > 1;
});

const chartCategories = computed(() =>
  getMonthlyComparisonChartCategories({ points: chartData.value, metric: props.metric }),
);

const hiddenCategories = computed(() => {
  if (props.filters.categories.mode !== 'exclude') return [];
  return props.filters.categories.ids
    .map((id) => categories.value.find((cat) => cat.id === id))
    .filter((cat): cat is NonNullable<typeof cat> => Boolean(cat));
});

const metricLabel = computed(() => t(METRIC_LABEL_KEYS[props.metric]));

const getCategoryAmount = (cat: CashFlowCategoryData) =>
  getMonthlyComparisonCategoryAmount({ category: cat, metric: props.metric });

const chartData = computed(() =>
  buildMonthlyComparisonSeries({
    periods: props.periods,
    granularity: props.granularity,
    metric: props.metric,
    decorateCategory,
  }),
);

const showAverageLine = computed(() => chartData.value.length >= 3);
const averageValue = computed(() => getMonthlyComparisonAverage({ points: chartData.value }));

// Single bar color based on metric (used when only one category or no stacked bars)
const singleBarColor = computed(() => {
  // If we have exactly one category, use its color
  if (chartCategories.value.length === 1) {
    return chartCategories.value[0]!.color;
  }

  // Otherwise use metric-based color
  const root = document.documentElement;
  const style = getComputedStyle(root);

  return props.metric === 'income'
    ? style.getPropertyValue('--success-text').trim() || 'rgb(46, 204, 113)'
    : style.getPropertyValue('--destructive-text').trim() || 'rgb(239, 68, 68)';
});

// Get change color class
const getChangeColorClass = (change: number): string => {
  if (change === 0) return 'text-card-tooltip-muted';
  return isGoodChange({ metric: props.metric, change }) ? 'text-green-500' : 'text-red-500';
};

const getColors = () => {
  const { grid, text, card } = getChartColors();
  return {
    grid,
    text,
    bar: singleBarColor.value,
    averageLabelBg: card,
    positive: 'rgb(34, 197, 94)', // green-500
    negative: 'rgb(239, 68, 68)', // red-500
  };
};

const PERIOD_FORMATS: Record<BarGranularity, { axis: string; tooltip: string }> = {
  monthly: { axis: 'MMM yy', tooltip: 'MMMM yyyy' },
  quarterly: { axis: 'QQQ yy', tooltip: 'QQQ yyyy' },
  yearly: { axis: 'yyyy', tooltip: 'yyyy' },
};

const formatPeriodLabel = (periodStart: string): string =>
  format(parseISO(periodStart), PERIOD_FORMATS[props.granularity].axis);

const formatAxisValue = (value: number) => formatAxisCurrency({ value, symbol: getCurrencySymbol() });

// The rendered bar owns its readout and period action. Keyboard activation uses
// the same selection contract as pointer activation, including on hybrid devices.
function bindPeriodKeyboard({
  element,
  period,
  category,
}: {
  element: SVGElement;
  period: MonthlyComparisonPoint;
  category?: CashFlowCategoryData;
}) {
  const key = JSON.stringify([props.granularity, period.periodStart, category?.categoryId ?? null]);
  const selection = toPeriod(period);
  const rangeKey = JSON.stringify([selection.from.toISOString(), selection.to.toISOString()]);
  const label = [
    format(parseISO(period.periodStart), PERIOD_FORMATS[props.granularity].tooltip),
    category?.name ?? metricLabel.value,
    formatBaseCurrency(category ? getCategoryAmount(category) : period.value),
    t(`analytics.trends.monthlyComparison.show.${props.granularity}`),
  ].join(', ');
  element.setAttribute('data-period-action', key);
  element.setAttribute('data-period-range', rangeKey);
  element.setAttribute('role', 'button');
  element.setAttribute('tabindex', '0');
  element.setAttribute('aria-label', label);

  let keyboardFocus = false;
  element.addEventListener('focus', () => {
    keyboardFocus = element.matches(':focus-visible');
    if (!keyboardFocus) return;
    isTooltipInteracting.value = false;
    const rect = element.getBoundingClientRect();
    const anchor = { clientX: rect.left + rect.width / 2, clientY: rect.top + rect.height / 2 };
    if (category) handleStackedMouseEnter(anchor, period, category, false);
    else handleMouseEnter(anchor, period);
  });
  element.addEventListener('blur', () => {
    if (keyboardFocus) handleMouseLeave();
    keyboardFocus = false;
  });
  element.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && tooltip.visible) {
      event.preventDefault();
      event.stopPropagation();
      handleMouseLeave();
    } else if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      if (event.repeat) return;
      handleMouseLeave();
      emit('select-period', toPeriod(period));
    }
  });
}

const renderChart = () => {
  if (!svgRef.value || !containerRef.value || chartData.value.length === 0) return;

  renderMonthlyComparisonPlot({
    host: svgRef.value,
    width: containerRef.value.clientWidth,
    height: containerRef.value.clientHeight,
    series: {
      points: chartData.value,
      categories: chartCategories.value,
      metric: props.metric,
      pickOrder:
        props.filters.categories.mode === 'include' && !scopeCategoryId.value ? props.filters.categories.ids : null,
      averageValue: averageValue.value,
    },
    colors: getColors(),
    format: {
      formatPeriodLabel,
      formatAxisValue,
      formatAverageLabel: (value) => `${t('analytics.trends.monthlyComparison.average')}: ${formatBaseCurrency(value)}`,
    },
    interaction: {
      bindPeriodKeyboard,
      handleMouseEnter,
      handleStackedMouseEnter,
      handleStackedMouseLeave,
      handleAverageLabelMouseEnter,
      handleMouseMove,
      handleMouseLeave,
      handleBarClick,
    },
  });
};

function handleMouseEnter(event: { clientX: number; clientY: number }, d: MonthlyComparisonPoint) {
  // Skip if user is interacting with tooltip
  if (isTooltipInteracting.value) return;

  tooltip.period = format(parseISO(d.periodStart), PERIOD_FORMATS[props.granularity].tooltip);
  tooltip.value = d.value;
  tooltip.totalValue = undefined; // No total needed for non-stacked bars
  tooltip.momChange = d.momChange;
  tooltip.categoryName = undefined;
  tooltip.categoryColor = undefined;
  tooltip.isAverage = false;
  // Store navigation data
  tooltip.periodStart = d.periodStart;
  tooltip.periodEnd = d.periodEnd;
  tooltip.visible = true;
  updateTooltipPosition(event);
}

function handleStackedMouseEnter(
  event: { clientX: number; clientY: number },
  period: MonthlyComparisonPoint,
  cat: CashFlowCategoryData,
  highlight = true,
) {
  // Skip if user is interacting with tooltip
  if (isTooltipInteracting.value) return;

  tooltip.period = format(parseISO(period.periodStart), PERIOD_FORMATS[props.granularity].tooltip);
  tooltip.value = getCategoryAmount(cat);

  // Calculate total for the period (sum of all categories for current metric)
  const total =
    period.categories
      ?.filter((c) => chartCategories.value.some((cc) => cc.categoryId === c.categoryId))
      .reduce((acc, c) => acc + getCategoryAmount(c), 0) ?? 0;
  tooltip.totalValue = total;

  tooltip.momChange = period.momChange;
  tooltip.categoryName = cat.name;
  tooltip.categoryColor = cat.color;
  tooltip.isAverage = false;
  // Store navigation data
  tooltip.periodStart = period.periodStart;
  tooltip.periodEnd = period.periodEnd;
  tooltip.visible = true;
  updateTooltipPosition(event);

  // Reduce opacity of other segments for pointer hover; keyboard focus uses
  // the outline and readout without starting a chart animation.
  if (highlight && svgRef.value) {
    setMonthlyComparisonSegmentHighlight({ host: svgRef.value, categoryId: String(cat.categoryId) });
  }
}

function handleStackedMouseLeave() {
  tooltip.visible = false;

  // Restore opacity of all segments
  if (svgRef.value) setMonthlyComparisonSegmentHighlight({ host: svgRef.value });
}

// Desktop click picks the month; on touch the first tap shows the tooltip with its own button.
function handleBarClick(_event: MouseEvent, d: MonthlyComparisonPoint) {
  if (isTooltipInteracting.value || isTouchDevice.value) return;
  emit('select-period', toPeriod(d));
}

function handleSelectMonthClick() {
  if (!tooltip.periodStart || !tooltip.periodEnd) return;
  emit('select-period', toPeriod({ periodStart: tooltip.periodStart, periodEnd: tooltip.periodEnd }));
  tooltip.visible = false;
  isTooltipInteracting.value = false;
}

const toPeriod = ({ periodStart, periodEnd }: { periodStart: string; periodEnd: string }): Period => ({
  from: startOfMonth(parseISO(periodStart)),
  to: endOfMonth(parseISO(periodEnd)),
});

function handleAverageLabelMouseEnter(event: MouseEvent, avgValue: number) {
  tooltip.value = avgValue;
  tooltip.isAverage = true;
  tooltip.visible = true;
  updateTooltipPosition(event);
}

function handleMouseMove(event: MouseEvent) {
  updateTooltipPosition(event);
}

function handleMouseLeave() {
  tooltip.visible = false;
}

function handleTooltipMouseLeave() {
  isTooltipInteracting.value = false;
}

useResizeObserver(containerRef, renderChart);

watch([chartData, () => props.metric, locale, () => props.filters, currentTheme], renderChart, {
  deep: true,
  flush: 'post',
});
</script>

<style scoped>
svg :deep([data-period-action]:focus-visible) {
  outline: 2px solid var(--ring);
  outline-offset: 2px;
}
</style>
