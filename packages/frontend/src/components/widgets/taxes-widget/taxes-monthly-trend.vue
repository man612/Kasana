<script setup lang="ts">
import { ChartTooltipHeader, ChartTooltipRow } from '@/components/common/charts/chart-tooltip';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import { AVERAGE_LINE_COLOR } from '@/composable/charts/render-average-line';
import { cn } from '@/lib/utils';
import { format, parseISO } from 'date-fns';
import { computed } from 'vue';

import type { buildTaxSummary } from './build-tax-summary';

const MIN_BAR_HEIGHT_PERCENT = 3;

const props = defineProps<{
  summary: Pick<ReturnType<typeof buildTaxSummary>, 'months' | 'averageTaxes' | 'maxTaxes'>;
  windowMonths: number;
  formatRate: (options: { rate: number | null }) => string;
  formatBaseCurrency: (amount: number) => string;
  formatCompactBaseCurrency: (options: { amount: number }) => string;
}>();

// Floored at 1 so a range without any payment doesn't divide by zero.
const scale = computed(() => Math.max(props.summary.maxTaxes, 1));

const bars = computed(() =>
  props.summary.months.map((month) => {
    const date = parseISO(month.periodStart);
    return {
      ...month,
      label: format(date, 'MMM yyyy'),
      shortLabel: format(date, 'MMM'),
      heightPercent: (Math.max(0, month.taxes) / scale.value) * 100,
    };
  }),
);

const averagePercent = computed(() => (props.summary.averageTaxes / scale.value) * 100);
// Share of the bar row taken by the months outside the averaging window.
const averageLineOffset = computed(() => 1 - props.windowMonths / (bars.value.length || 1));
</script>

<template>
  <div class="text-muted-foreground flex items-center justify-between gap-2 text-xs tabular-nums">
    <span class="font-medium tracking-tight uppercase">
      {{ $t(`dashboard.widgets.taxes.lastMonths.m${windowMonths}`) }}
    </span>

    <span class="inline-flex items-center gap-1.5" :style="{ color: AVERAGE_LINE_COLOR }">
      <span class="w-4 border-t-2 border-dashed border-current" />
      {{
        $t('dashboard.widgets.taxes.average', {
          amount: formatCompactBaseCurrency({ amount: summary.averageTaxes }),
        })
      }}
    </span>
  </div>

  <slot name="window-comparison" />

  <div class="relative flex min-h-16 flex-1 items-end gap-1">
    <div
      class="pointer-events-none absolute right-0 border-t-2 border-dashed"
      :style="{
        bottom: `${averagePercent}%`,
        // The 0.25rem term is the bar gap, which the percentage alone leaves out.
        left: `calc(${averageLineOffset * 100}% + ${averageLineOffset * 0.25}rem)`,
        borderColor: AVERAGE_LINE_COLOR,
      }"
    />

    <!-- The bar's pseudo-element stretches the hover area over the whole column while the tooltip stays anchored to the bar. -->
    <div v-for="bar in bars" :key="bar.periodStart" class="relative flex h-full flex-1 items-end">
      <ResponsiveTooltip variant="chart" content-class-name="min-w-40" :delay-duration="100">
        <div
          :class="
            cn(
              'w-full rounded-t-xs transition-all duration-500 before:absolute before:inset-0',
              bar.isCurrent ? 'bg-primary' : 'bg-primary/25',
            )
          "
          :style="{
            height: `${Math.max(bar.heightPercent, MIN_BAR_HEIGHT_PERCENT)}%`,
          }"
        />
        <template #content>
          <ChartTooltipHeader>{{ bar.label }}</ChartTooltipHeader>
          <ChartTooltipRow
            color="var(--primary)"
            :label="$t('dashboard.widgets.taxes.amount')"
            :value="formatBaseCurrency(bar.taxes)"
          />
          <ChartTooltipRow
            :label="$t('dashboard.widgets.taxes.shareOfIncome')"
            :value="formatRate({ rate: bar.rate })"
          />
        </template>
      </ResponsiveTooltip>
    </div>
  </div>

  <div class="text-muted-foreground flex gap-1 text-[9px] leading-none">
    <span
      v-for="bar in bars"
      :key="bar.periodStart"
      :class="cn('flex-1 text-center', bar.isCurrent && 'text-foreground font-bold')"
    >
      {{ bar.shortLabel }}
    </span>
  </div>
</template>
