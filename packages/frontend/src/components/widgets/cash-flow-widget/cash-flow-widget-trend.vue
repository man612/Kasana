<script setup lang="ts">
import { ChartTooltipHeader } from '@/components/common/charts/chart-tooltip';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import {
  AVERAGE_LINE_COLOR,
  AVERAGE_LINE_SHADOW_COLOR,
  AVERAGE_LINE_SHADOW_WIDTH,
} from '@/composable/charts/render-average-line';
import { cn } from '@/lib/utils';
import { isFuture, isSameMonth } from 'date-fns';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { buildSavingsRateLine, computeSavingsRate } from './helpers';

const props = defineProps<{
  buckets: { from: Date; to: Date; isCurrent: boolean; income: number; netFlow: number }[];
  showSavingsRateLine: boolean;
  formatDate: (date: Date, pattern: string) => string;
  formatBaseCurrency: (value: number) => string;
}>();

const { t } = useI18n();

const savingsLine = computed(() =>
  buildSavingsRateLine({ buckets: props.buckets.map((p) => ({ ...p, isInProgress: isFuture(p.to) })) }),
);

const trendBars = computed(() => {
  const maxAbs = Math.max(...props.buckets.map((p) => Math.abs(p.netFlow)), 1);

  return props.buckets.map((p) => {
    const isSingleMonth = isSameMonth(p.from, p.to);
    const label = isSingleMonth
      ? props.formatDate(p.from, 'MMM')
      : `${props.formatDate(p.from, 'd MMM')} - ${props.formatDate(p.to, 'd MMM')}`;
    const shortLabel = isSingleMonth ? props.formatDate(p.from, 'MMM') : props.formatDate(p.from, 'MMM yy');

    return {
      label,
      shortLabel,
      value: p.netFlow,
      heightPercent: (Math.abs(p.netFlow) / maxAbs) * 100,
      isPositive: p.netFlow >= 0,
      isCurrent: p.isCurrent,
      formatted: props.formatBaseCurrency(p.netFlow),
      savingsRate: computeSavingsRate({ income: p.income, netFlow: p.netFlow }),
    };
  });
});

// A label this close to the top edge would leave the plot, so it flips below its point.
const SAVINGS_LABEL_FLIP_Y_PERCENT = 24;

const savingsLineLabel = computed(() => {
  const point = props.showSavingsRateLine && savingsLine.value.points.findLast((p) => p !== null);
  if (!point) return null;

  return {
    point,
    text: point.rate === null ? t('dashboard.widgets.cashFlow.noIncome') : `${point.rate}%`,
    isBelow: point.yPercent < SAVINGS_LABEL_FLIP_Y_PERCENT,
  };
});
</script>

<template>
  <!-- Trend mini bars -->
  <div v-if="trendBars.length" class="mt-auto flex flex-col gap-1.5">
    <div class="text-muted-foreground flex items-center justify-between gap-2 text-[11px] font-medium">
      <span class="truncate tracking-wider uppercase">
        {{ $t('dashboard.widgets.cashFlow.previousPeriodsTrend') }}
      </span>
      <span v-if="savingsLineLabel" class="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap">
        <span class="w-4 border-t-2 border-dotted" :style="{ borderColor: AVERAGE_LINE_COLOR }" />
        {{ $t('dashboard.widgets.cashFlow.savingsRate') }}
      </span>
    </div>
    <!-- Columns are spaced with padding, not a flex gap, so their centres land on the line's x positions. -->
    <div class="relative flex h-25 items-end">
      <ResponsiveTooltip
        v-for="(bar, index) in trendBars"
        :key="index"
        variant="chart"
        content-class-name="min-w-0"
        :delay-duration="100"
      >
        <div class="flex flex-1 flex-col items-center gap-1 px-1.25">
          <div class="flex h-22 w-full max-w-10 items-end justify-center">
            <div
              class="min-h-1 w-full rounded-xs transition-all duration-500"
              :class="{
                'bg-muted': bar.value === 0,
                'bg-app-income-color/90': bar.value > 0,
                'bg-app-expense-color/90': bar.value < 0,
              }"
              :style="{ height: `${Math.max(bar.heightPercent, 4)}%` }"
            />
          </div>
          <span class="text-muted-foreground text-[9px] leading-none">{{ bar.shortLabel }}</span>
        </div>
        <template #content>
          <ChartTooltipHeader>{{ bar.label }}</ChartTooltipHeader>
          <div
            class="font-semibold whitespace-nowrap tabular-nums"
            :class="bar.isPositive ? 'text-app-income-color' : 'text-app-expense-color'"
          >
            {{ bar.formatted }}
          </div>
          <div
            v-if="showSavingsRateLine"
            class="text-muted-foreground mt-1 flex items-center justify-between gap-3 text-xs whitespace-nowrap"
          >
            {{ $t('dashboard.widgets.cashFlow.savingsRate') }}
            <span v-if="bar.savingsRate === null">{{ $t('dashboard.widgets.cashFlow.noIncome') }}</span>
            <span
              v-else
              class="font-semibold tabular-nums"
              :class="bar.savingsRate >= 0 ? 'text-app-income-color' : 'text-app-expense-color'"
            >
              {{ bar.savingsRate }}%
            </span>
          </div>
        </template>
      </ResponsiveTooltip>

      <div
        v-if="savingsLineLabel"
        class="pointer-events-none absolute inset-x-0 top-0 h-22"
        :style="{ color: AVERAGE_LINE_COLOR }"
      >
        <div
          v-if="savingsLine.zeroYPercent !== null"
          class="border-border absolute inset-x-0 border-t border-dashed"
          :style="{ top: `${savingsLine.zeroYPercent}%` }"
        />
        <svg
          class="absolute inset-0 size-full overflow-visible"
          viewBox="0 0 100 100"
          preserveAspectRatio="none"
          aria-hidden="true"
        >
          <template v-for="segment in savingsLine.segments" :key="segment">
            <polyline
              :points="segment"
              fill="none"
              :stroke="AVERAGE_LINE_SHADOW_COLOR"
              :stroke-width="AVERAGE_LINE_SHADOW_WIDTH"
              stroke-linecap="round"
              stroke-linejoin="round"
              vector-effect="non-scaling-stroke"
            />
            <polyline
              :points="segment"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-dasharray="0.1 5"
              stroke-linecap="round"
              vector-effect="non-scaling-stroke"
            />
          </template>
        </svg>
        <template v-for="(point, index) in savingsLine.points" :key="index">
          <span
            v-if="point"
            :class="
              cn(
                'ring-card absolute size-1.75 -translate-1/2 rounded-full ring-2',
                point.isOffScale ? 'bg-card border border-current' : 'bg-current',
              )
            "
            :style="{ left: `${point.xPercent}%`, top: `${point.yPercent}%` }"
          />
        </template>
        <span
          :class="
            cn(
              'bg-card text-warning-text absolute -translate-x-1/2 rounded-sm border px-1 py-0.5 text-[10px] leading-none font-bold whitespace-nowrap tabular-nums',
              savingsLineLabel.isBelow ? 'mt-2' : '-mt-2 -translate-y-full',
            )
          "
          :style="{ left: `${savingsLineLabel.point.xPercent}%`, top: `${savingsLineLabel.point.yPercent}%` }"
        >
          {{ savingsLineLabel.text }}
        </span>
      </div>
    </div>
  </div>
</template>
