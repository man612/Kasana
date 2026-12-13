import type { MetricType } from '@/common/utils/analytics-metric';
import { useChartTooltipPosition } from '@/composable/charts/use-chart-tooltip-position';
import type { Period } from '@/composable/use-period-navigation';
import type { CashFlowCategoryData } from '@bt/shared/types';
import { endOfMonth, parseISO, startOfMonth } from 'date-fns';
import { type Ref, onMounted, reactive, ref } from 'vue';

import type { BarGranularity } from '../group-periods';
import { setMonthlyComparisonSegmentHighlight } from './monthly-comparison-plot';
import { getMonthlyComparisonCategoryAmount, type MonthlyComparisonPoint } from './monthly-comparison-series';

export const MONTHLY_COMPARISON_PERIOD_FORMATS: Record<BarGranularity, { axis: string; tooltip: string }> = {
  monthly: { axis: 'MMM yy', tooltip: 'MMMM yyyy' },
  quarterly: { axis: 'QQQ yy', tooltip: 'QQQ yyyy' },
  yearly: { axis: 'yyyy', tooltip: 'yyyy' },
};

/**
 * Local to the annual overview: period selection, readout and input all use
 * the same normalized month boundaries, while the chart owns data and redraw.
 */
export function useMonthlyComparisonInteraction({
  containerRef,
  svgRef,
  tooltipRef,
  readGranularity,
  readMetric,
  readMetricLabel,
  readCategories,
  format,
  formatBaseCurrency,
  formatActionLabel,
  selectPeriod,
}: {
  containerRef: Ref<HTMLDivElement | null>;
  svgRef: Ref<SVGSVGElement | null>;
  tooltipRef: Ref<HTMLDivElement | null>;
  readGranularity: () => BarGranularity;
  readMetric: () => MetricType;
  readMetricLabel: () => string;
  readCategories: () => CashFlowCategoryData[];
  format: (date: Date, pattern: string) => string;
  formatBaseCurrency: (value: number) => string;
  formatActionLabel: (granularity: BarGranularity) => string;
  selectPeriod: (period: Period) => void;
}) {
  // Detect touch device by touch capabilities
  const isTouchDevice = ref(false);
  onMounted(() => {
    isTouchDevice.value = 'ontouchstart' in window || navigator.maxTouchPoints > 0;
  });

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

  const getCategoryAmount = (category: CashFlowCategoryData) =>
    getMonthlyComparisonCategoryAmount({ category, metric: readMetric() });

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
    const key = JSON.stringify([readGranularity(), period.periodStart, category?.categoryId ?? null]);
    const selection = toPeriod(period);
    const rangeKey = JSON.stringify([selection.from.toISOString(), selection.to.toISOString()]);
    const label = [
      format(parseISO(period.periodStart), MONTHLY_COMPARISON_PERIOD_FORMATS[readGranularity()].tooltip),
      category?.name ?? readMetricLabel(),
      formatBaseCurrency(category ? getCategoryAmount(category) : period.value),
      formatActionLabel(readGranularity()),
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
        selectPeriod(toPeriod(period));
      }
    });
  }

  function handleMouseEnter(event: { clientX: number; clientY: number }, d: MonthlyComparisonPoint) {
    // Skip if user is interacting with tooltip
    if (isTooltipInteracting.value) return;

    tooltip.period = format(parseISO(d.periodStart), MONTHLY_COMPARISON_PERIOD_FORMATS[readGranularity()].tooltip);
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

    tooltip.period = format(parseISO(period.periodStart), MONTHLY_COMPARISON_PERIOD_FORMATS[readGranularity()].tooltip);
    tooltip.value = getCategoryAmount(cat);

    // Calculate total for the period (sum of all categories for current metric)
    const total =
      period.categories
        ?.filter((c) => readCategories().some((cc) => cc.categoryId === c.categoryId))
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
    selectPeriod(toPeriod(d));
  }

  function handleSelectMonthClick() {
    if (!tooltip.periodStart || !tooltip.periodEnd) return;
    selectPeriod(toPeriod({ periodStart: tooltip.periodStart, periodEnd: tooltip.periodEnd }));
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

  return {
    tooltip,
    isTouchDevice,
    isTooltipInteracting,
    handleSelectMonthClick,
    handleTooltipMouseLeave,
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
  };
}
