<template>
  <div class="flex flex-col">
    <div ref="containerRef" class="relative h-80 w-full">
      <svg ref="svgRef" class="h-full w-full" />

      <div
        v-show="tooltip.visible"
        ref="tooltipRef"
        class="pointer-events-none absolute z-10"
        :style="{ left: `${tooltip.x}px`, top: `${tooltip.y}px` }"
      >
        <ChartTooltip>
          <ChartTooltipHeader>{{ tooltip.periodLabel }}</ChartTooltipHeader>

          <ChartTooltipSection
            :label="$t('netWorthHistory.chart.assets')"
            :value="formatBaseCurrency(tooltip.assetsTotal)"
            value-class="text-app-income-color"
          />
          <ChartTooltipRow
            v-for="entry in tooltip.assetKinds"
            :key="entry.kind"
            :color="NET_WORTH_ASSET_KIND_COLORS[entry.kind]"
            :label="$t(NET_WORTH_ASSET_KIND_LABEL_KEYS[entry.kind])"
            :value="formatBaseCurrency(entry.value)"
          />

          <template v-if="tooltip.liabilityKinds.length">
            <ChartTooltipSection
              :label="$t('netWorthHistory.chart.liabilities')"
              :value="formatLiabilityValue(tooltip.liabilitiesTotal)"
              value-class="text-app-expense-color"
            />
            <ChartTooltipRow
              v-for="entry in tooltip.liabilityKinds"
              :key="entry.kind"
              color="var(--app-expense-color)"
              :label="$t(ACCOUNT_CATEGORIES_TRANSLATION_KEYS[entry.kind])"
              :value="formatLiabilityValue(entry.value)"
            />
          </template>

          <ChartTooltipDivider />

          <ChartTooltipRow
            total
            :label="$t('netWorthHistory.chart.netWorth')"
            :value="formatBaseCurrency(tooltip.netWorth)"
            :value-class="tooltip.netWorth >= 0 ? 'text-app-income-color' : 'text-app-expense-color'"
          />
        </ChartTooltip>
      </div>
    </div>

    <div class="mt-4 flex flex-wrap items-center justify-center gap-4 text-sm">
      <div v-for="kind in presentAssetKinds" :key="kind" class="flex items-center gap-2">
        <span class="inline-block size-3 rounded-sm" :style="{ backgroundColor: NET_WORTH_ASSET_KIND_COLORS[kind] }" />
        <span class="text-muted-foreground">{{ $t(NET_WORTH_ASSET_KIND_LABEL_KEYS[kind]) }}</span>
      </div>
      <div v-if="hasLiabilities" class="flex items-center gap-2">
        <span class="bg-app-expense-color inline-block size-3 rounded-sm" />
        <span class="text-muted-foreground">{{ $t('netWorthHistory.chart.liabilities') }}</span>
      </div>
      <div class="flex items-center gap-2">
        <span class="bg-foreground inline-block h-0.5 w-4 rounded-full" />
        <span class="text-muted-foreground">{{ $t('netWorthHistory.chart.netWorth') }}</span>
      </div>
      <div v-if="averageOwed > 0" class="flex items-center gap-2">
        <span class="bg-app-expense-color/60 inline-block h-0.5 w-4 rounded-full" />
        <span class="text-muted-foreground">{{ $t('netWorthHistory.chart.averageLiabilities') }}</span>
      </div>
      <span v-if="liabilityScale.asymmetric" class="text-muted-foreground text-xs italic">
        {{ $t('netWorthHistory.chart.liabilitiesZoomed') }}
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { currentTheme } from '@/common/utils/color-theme';
import { ACCOUNT_CATEGORIES_TRANSLATION_KEYS } from '@/common/const/account-categories-verbose';
import {
  ChartTooltip,
  ChartTooltipDivider,
  ChartTooltipHeader,
  ChartTooltipRow,
  ChartTooltipSection,
} from '@/components/common/charts/chart-tooltip';
import { getChartColors } from '@/composable/charts/chart-colors';
import { formatAxisCurrency } from '@/composable/charts/format-axis-currency';
import { useChartTooltipPosition } from '@/composable/charts/use-chart-tooltip-position';
import { useFormatCurrency } from '@/composable/formatters';
import { useDateLocale } from '@/composable/use-date-locale';
import {
  type NetWorthHistoryGranularity,
  type NetWorthLiabilityKind,
  type NetWorthAssetKind,
  NET_WORTH_ASSET_KINDS,
  NET_WORTH_LIABILITY_KINDS,
} from '@bt/shared/types';
import { useResizeObserver } from '@vueuse/core';
import { parseISO } from 'date-fns';
import { computed, reactive, ref, watch } from 'vue';

import {
  NET_WORTH_ASSET_KIND_COLORS,
  NET_WORTH_ASSET_KIND_LABEL_KEYS,
  type NetWorthDisplayPoint,
  computeLiabilityScale,
} from '../composables/net-worth-history-derivations';

import { renderNetWorthChartPlot } from './net-worth-chart-plot';

const props = defineProps<{
  points: NetWorthDisplayPoint[];
  granularity: NetWorthHistoryGranularity;
  // Positive "owed" magnitude; 0 suppresses the dashed average line.
  averageOwed: number;
  // User setting: off keeps the owed region on the shared scale, never zoomed.
  zoomLiabilitiesScale: boolean;
}>();

const { format, locale } = useDateLocale();
const { formatBaseCurrency, getCurrencySymbol } = useFormatCurrency();

const containerRef = ref<HTMLDivElement | null>(null);
const svgRef = ref<SVGSVGElement | null>(null);
const tooltipRef = ref<HTMLDivElement | null>(null);

interface TooltipLiabilityEntry {
  kind: NetWorthLiabilityKind;
  value: number;
}

interface TooltipAssetEntry {
  kind: NetWorthAssetKind;
  value: number;
}

const tooltip = reactive({
  visible: false,
  x: 0,
  y: 0,
  periodLabel: '',
  assetsTotal: 0,
  assetKinds: [] as TooltipAssetEntry[],
  liabilitiesTotal: 0,
  liabilityKinds: [] as TooltipLiabilityEntry[],
  netWorth: 0,
});

const { updateTooltipPosition } = useChartTooltipPosition({ containerRef, tooltipRef, tooltip });

// Drives both the render path and the "scale zoomed" caption in the legend.
const liabilityScale = computed(() =>
  computeLiabilityScale({ points: props.points, zoomEnabled: props.zoomLiabilitiesScale }),
);

// Asset kinds present in the current (already kind-filtered) series, in canonical
// order — drives the legend swatches. The stacked bars iterate the same tuple.
const presentAssetKinds = computed(() =>
  NET_WORTH_ASSET_KINDS.filter((kind) => props.points.some((point) => point.assetsByKind[kind] !== undefined)),
);

// A debt-free range draws no liability bar, so its legend swatch is dropped too.
const hasLiabilities = computed(() => props.points.some((point) => point.liabilitiesTotal !== 0));

// X-axis tick label: compact form per granularity.
const formatAxisLabel = (date: string): string => {
  const parsed = parseISO(date);
  switch (props.granularity) {
    case 'weekly':
      return format(parsed, 'MMM d');
    case 'monthly':
      return format(parsed, 'MMM yy');
    case 'quarterly':
      return format(parsed, 'QQQ yy');
    case 'yearly':
      return format(parsed, 'yyyy');
  }
};

// Tooltip heading: fuller form per granularity. Points carry bucket-END dates,
// so the label names the snapshot date, not a span.
const formatTooltipPeriodLabel = (date: string): string => {
  const parsed = parseISO(date);
  switch (props.granularity) {
    case 'weekly':
      return format(parsed, 'MMM d, yyyy');
    case 'monthly':
      return format(parsed, 'MMMM yyyy');
    case 'quarterly':
      return format(parsed, 'QQQ yyyy');
    case 'yearly':
      return format(parsed, 'yyyy');
  }
};

const formatAxisValue = (value: number) =>
  formatAxisCurrency({ value: Math.round(value), symbol: getCurrencySymbol() });

/**
 * Liabilities are shown signed so the tooltip reads as arithmetic against the
 * assets line: an owed amount keeps its minus sign (it subtracts from net worth),
 * and a genuinely positive value (overpaid loan or card) keeps an explicit "+".
 */
const formatLiabilityValue = (value: number): string => {
  if (value > 0) return `+${formatBaseCurrency(value)}`;
  return formatBaseCurrency(value);
};

const showTooltip = ({ event, point }: { event: MouseEvent; point: NetWorthDisplayPoint }) => {
  tooltip.periodLabel = formatTooltipPeriodLabel(point.date);
  tooltip.assetsTotal = point.assetsTotal;
  tooltip.assetKinds = NET_WORTH_ASSET_KINDS.filter((kind) => point.assetsByKind[kind] !== undefined).map((kind) => ({
    kind,
    value: point.assetsByKind[kind] ?? 0,
  }));
  tooltip.liabilitiesTotal = point.liabilitiesTotal;
  tooltip.liabilityKinds = NET_WORTH_LIABILITY_KINDS.filter((kind) => point.liabilitiesByKind[kind] !== undefined).map(
    (kind) => ({ kind, value: point.liabilitiesByKind[kind] ?? 0 }),
  );
  tooltip.netWorth = point.netWorth;
  tooltip.visible = true;
  updateTooltipPosition(event);
};

const renderChart = () => {
  if (!svgRef.value || !containerRef.value) return;
  renderNetWorthChartPlot({
    host: svgRef.value,
    container: containerRef.value,
    points: props.points,
    averageOwed: props.averageOwed,
    liabilityScale: liabilityScale.value,
    colors: getChartColors(),
    formatAxisLabel,
    formatAxisValue,
    showTooltip,
    hideTooltip: () => (tooltip.visible = false),
  });
};

useResizeObserver(containerRef, renderChart);

// `flush: 'post'` so the container has been laid out with the new data before
// the render reads its dimensions — the stat cards above can change height.
watch(
  [
    () => props.points,
    () => props.granularity,
    () => props.averageOwed,
    () => props.zoomLiabilitiesScale,
    locale,
    currentTheme,
  ],
  renderChart,
  {
    deep: true,
    flush: 'post',
  },
);
</script>
