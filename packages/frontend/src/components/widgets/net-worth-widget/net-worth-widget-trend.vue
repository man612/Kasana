<script setup lang="ts">
import { ChartTooltipHeader, ChartTooltipRow } from '@/components/common/charts/chart-tooltip';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import { computed } from 'vue';

import type { computeTrendBars } from './helpers';

const MIN_TREND_BAR_HEIGHT_PERCENT = 4;

const props = defineProps<{
  windows: ReturnType<typeof computeTrendBars>;
  formatBaseCurrency: (value: number) => string;
}>();

const trendBars = computed(() => {
  const maxAbs = Math.max(...props.windows.map((bar) => (bar.hasData ? Math.abs(bar.delta) : 0)), 1);

  return props.windows.map((bar) => {
    if (!bar.hasData) {
      return {
        label: bar.label,
        shortLabel: bar.shortLabel,
        hasData: false,
        isPositive: false,
        heightPercent: MIN_TREND_BAR_HEIGHT_PERCENT,
        formattedDelta: '',
        formattedNetWorth: '',
      };
    }

    return {
      label: bar.label,
      shortLabel: bar.shortLabel,
      hasData: true,
      isPositive: bar.delta >= 0,
      heightPercent: Math.max((Math.abs(bar.delta) / maxAbs) * 100, MIN_TREND_BAR_HEIGHT_PERCENT),
      formattedDelta: `${bar.delta > 0 ? '+' : ''}${props.formatBaseCurrency(bar.delta)}`,
      formattedNetWorth: props.formatBaseCurrency(bar.endNetWorth),
    };
  });
});
</script>

<template>
  <div class="mt-auto flex flex-col gap-1.5">
    <div class="text-muted-foreground text-[11px] font-medium tracking-wider uppercase">
      {{ $t('dashboard.widgets.netWorth.previousPeriodsTrend') }}
    </div>
    <div class="flex h-25 items-end gap-2.5">
      <ResponsiveTooltip v-for="(bar, index) in trendBars" :key="index" variant="chart" :delay-duration="100">
        <div class="flex flex-1 flex-col items-center gap-1">
          <div class="flex h-22 w-full max-w-10 items-end justify-center">
            <div
              class="min-h-1 w-full rounded-xs transition-all duration-500"
              :class="{
                'bg-muted': !bar.hasData,
                'bg-app-income-color/90': bar.hasData && bar.isPositive,
                'bg-app-expense-color/90': bar.hasData && !bar.isPositive,
              }"
              :style="{ height: `${bar.heightPercent}%` }"
            />
          </div>
          <span class="text-muted-foreground text-[9px] leading-none">{{ bar.shortLabel }}</span>
        </div>
        <template #content>
          <ChartTooltipHeader>{{ bar.label }}</ChartTooltipHeader>

          <div v-if="!bar.hasData" class="text-card-tooltip-muted">
            {{ $t('dashboard.widgets.netWorth.trendTooltip.noData') }}
          </div>

          <template v-else>
            <ChartTooltipRow
              :label="$t('dashboard.widgets.netWorth.trendTooltip.change')"
              :value="bar.formattedDelta"
              :value-class="bar.isPositive ? 'text-app-income-color' : 'text-app-expense-color'"
            />
            <ChartTooltipRow
              total
              :label="$t('dashboard.widgets.netWorth.trendTooltip.netWorth')"
              :value="bar.formattedNetWorth"
            />
          </template>
        </template>
      </ResponsiveTooltip>
    </div>
  </div>
</template>
