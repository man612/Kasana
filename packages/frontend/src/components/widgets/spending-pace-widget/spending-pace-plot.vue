<script setup lang="ts">
import {
  ChartTooltip,
  ChartTooltipDivider,
  ChartTooltipHeader,
  ChartTooltipRow,
  ChartTooltipSection,
} from '@/components/common/charts/chart-tooltip';
import { useFormatCurrency } from '@/composable/formatters';
import { cn } from '@/lib/utils';
import { useElementSize } from '@vueuse/core';
import { area, line, scaleLinear } from 'd3';
import { addDays } from 'date-fns';
import { computed, useTemplateRef } from 'vue';
import { useI18n } from 'vue-i18n';

import type { SpendingPace, getPayMonth } from './helpers';

const props = defineProps<{
  pace: SpendingPace;
  payMonth: Pick<ReturnType<typeof getPayMonth>, 'start' | 'daysInMonth' | 'todayIndex'>;
  hasForecast: boolean;
  forecastSpikeDays: readonly number[];
  forecastStroke: string;
  forecastFill: string;
  comparisonName: string;
  spikeBreakdown: {
    title: string;
    rows: { id: string; label: string | undefined; value: string }[] | null;
  } | null;
}>();

const hoverIndex = defineModel<number | null>('hoverIndex', { required: true });

const Y_HEADROOM = 1.08;
const PLOT_TOP_PX = 4;
const Y_TICK_COUNT = 3;
const AXIS_DAYS = [1, 8, 15, 22, 29];
const AXIS_TODAY_GAP_DAYS = 2;
const TOOLTIP_OFFSET_PX = 10;

const { locale, t } = useI18n();
const shortDateFormatter = computed(() => new Intl.DateTimeFormat(locale.value, { day: 'numeric', month: 'short' }));
const { formatWholeBaseCurrency, formatCompactBaseCurrency } = useFormatCurrency();

const plotRef = useTemplateRef<HTMLElement>('plotRef');
const { width, height } = useElementSize(plotRef);

const geometry = computed(() => {
  if (width.value <= 0 || height.value <= PLOT_TOP_PX) return null;
  const { spent, spentCumulative } = props.pace;
  const { daysInMonth, todayIndex } = props.payMonth;
  const cmp = props.pace.comparison;
  const top = Math.max(spent, cmp?.forecast ?? 0, cmp?.total ?? 0) * Y_HEADROOM || 1;
  const x = scaleLinear()
    .domain([0, daysInMonth - 1])
    .range([0, width.value]);
  const y = scaleLinear().domain([0, top]).range([height.value, PLOT_TOP_PX]);
  const toLine = line<number | null>()
    .defined((value) => value !== null)
    .x((_, day) => x(day))
    .y((value) => y(value ?? 0));

  return {
    x,
    ticks: y
      .ticks(Y_TICK_COUNT)
      .filter((value) => value > 0 && value < top)
      .map((value) => ({ value, y: y(value) })),
    spentArea: area<number>()
      .x((_, day) => x(day))
      .y0(y(0))
      .y1((value) => y(value))(spentCumulative),
    spentLine: toLine(spentCumulative),
    comparisonLine: cmp ? toLine(cmp.cumulative) : null,
    forecastLine: cmp && props.hasForecast ? toLine(cmp.forecastCumulative) : null,
    todayDot: { x: x(todayIndex), y: y(spent) },
    forecastDot: cmp && props.hasForecast ? { x: width.value, y: y(cmp.forecast) } : null,
    spikeMarks: props.forecastSpikeDays.map((day) => ({
      day,
      x: x(day),
      y: y(cmp?.forecastCumulative[day] ?? 0),
    })),
  };
});

const axisTicks = computed(() => {
  const { start, daysInMonth, todayIndex } = props.payMonth;
  const left = ({ day }: { day: number }) => `${((day - 1) / (daysInMonth - 1)) * 100}%`;
  const shift = ({ day }: { day: number }) => {
    if (day === 1) return 'translate-x-0';
    return day === daysInMonth ? '-translate-x-full' : '-translate-x-1/2';
  };
  const todayDay = todayIndex + 1;
  const days = AXIS_DAYS.filter((day) => day <= daysInMonth && Math.abs(day - todayDay) > AXIS_TODAY_GAP_DAYS);
  return [...days, todayDay].map((day) => {
    const isToday = day === todayDay;
    return {
      key: isToday ? 'today' : String(day),
      label: isToday
        ? t('dashboard.widgets.spendingPace.chart.today')
        : shortDateFormatter.value.format(addDays(start, day - 1)),
      left: left({ day }),
      shift: shift({ day }),
      isToday,
    };
  });
});

const onPointer = (event: PointerEvent) => {
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect();
  const ratio = Math.min(1, Math.max(0, (event.clientX - rect.left) / rect.width));
  hoverIndex.value = Math.round(ratio * (props.payMonth.daysInMonth - 1));
};

const hover = computed(() => {
  const day = hoverIndex.value;
  const chart = geometry.value;
  if (day === null || !chart) return null;
  const cmp = props.pace.comparison;
  const { start, todayIndex } = props.payMonth;
  const isPast = day <= todayIndex;
  if (!isPast && !cmp) return null;

  const x = chart.x(day);
  return {
    x,
    date: shortDateFormatter.value.format(addDays(start, day)),
    isToday: day === todayIndex,
    spent: isPast ? props.pace.spentCumulative[day]! : null,
    forecast: isPast ? null : (cmp?.forecastCumulative[day] ?? null),
    comparison: cmp?.cumulative[day] ?? null,
    style:
      x > width.value / 2
        ? { right: `${width.value - x + TOOLTIP_OFFSET_PX}px` }
        : { left: `${x + TOOLTIP_OFFSET_PX}px` },
  };
});
</script>

<template>
  <div class="flex min-h-32 flex-1 flex-col">
    <div
      ref="plotRef"
      class="relative min-h-0 flex-1 touch-pan-y"
      @pointermove="onPointer"
      @pointerdown="onPointer"
      @pointerleave="hoverIndex = null"
    >
      <svg
        v-if="geometry"
        :width="width"
        :height="height"
        class="absolute inset-0 overflow-visible"
        role="img"
        :aria-label="$t('dashboard.widgets.spendingPace.chart.ariaLabel')"
      >
        <g v-for="tick in geometry.ticks" :key="tick.value">
          <line x1="0" :x2="width" :y1="tick.y" :y2="tick.y" class="stroke-border" stroke-dasharray="2 4" />
          <text x="0" :y="tick.y - 3" class="fill-muted-foreground text-[9px]">
            {{ formatCompactBaseCurrency({ amount: tick.value }) }}
          </text>
        </g>
        <path
          v-if="geometry.comparisonLine"
          :d="geometry.comparisonLine"
          fill="none"
          class="stroke-muted-foreground"
          stroke-opacity="0.4"
          stroke-width="1.5"
        />
        <path v-if="geometry.spentArea" :d="geometry.spentArea" class="fill-primary" fill-opacity="0.08" />
        <path
          v-if="geometry.spentLine"
          :d="geometry.spentLine"
          fill="none"
          class="stroke-primary"
          stroke-width="2.25"
          stroke-linejoin="round"
        />
        <path
          v-if="geometry.forecastLine"
          :d="geometry.forecastLine"
          fill="none"
          :class="forecastStroke"
          stroke-width="2.25"
          stroke-dasharray="0.5 5"
          stroke-linecap="round"
        />
        <line v-if="hover" :x1="hover.x" :x2="hover.x" y1="0" :y2="height" class="stroke-muted-foreground" />
        <circle
          v-for="mark in geometry.spikeMarks"
          :key="mark.day"
          :cx="mark.x"
          :cy="mark.y"
          r="3.5"
          :class="cn(forecastStroke, 'fill-card')"
          stroke-width="2"
        />
        <circle
          :cx="geometry.todayDot.x"
          :cy="geometry.todayDot.y"
          r="4.5"
          class="fill-primary stroke-card"
          stroke-width="2"
        />
        <circle
          v-if="geometry.forecastDot"
          :cx="geometry.forecastDot.x"
          :cy="geometry.forecastDot.y"
          r="4.5"
          :class="cn(forecastFill, 'stroke-card')"
          stroke-width="2"
        />
      </svg>

      <ChartTooltip
        v-if="hover"
        class="[&_.text-card-tooltip-muted]:text-card-tooltip-foreground pointer-events-none absolute top-0 z-10"
        :style="hover.style"
      >
        <ChartTooltipHeader>
          {{ hover.date
          }}<template v-if="hover.isToday"> · {{ $t('dashboard.widgets.spendingPace.chart.today') }}</template>
        </ChartTooltipHeader>
        <ChartTooltipRow
          v-if="hover.spent !== null"
          :label="$t('dashboard.widgets.spendingPace.tooltip.spent')"
          :value="formatWholeBaseCurrency(hover.spent)"
        />
        <ChartTooltipRow
          v-else-if="hover.forecast !== null"
          :label="$t('dashboard.widgets.spendingPace.tooltip.forecast')"
          :value="`~${formatWholeBaseCurrency(hover.forecast)}`"
        />
        <ChartTooltipRow
          v-if="hover.comparison !== null"
          :label="comparisonName"
          :value="formatWholeBaseCurrency(hover.comparison)"
        />
        <template v-if="spikeBreakdown">
          <ChartTooltipDivider />
          <ChartTooltipSection :label="spikeBreakdown.title" />
          <template v-if="spikeBreakdown.rows">
            <ChartTooltipRow
              v-for="row in spikeBreakdown.rows"
              :key="row.id"
              :label="row.label"
              :value="row.value"
              value-class="text-app-expense-color"
              class="max-w-64"
            />
          </template>
          <template v-else>
            <div v-for="i in 2" :key="i" class="flex justify-between gap-6 py-1.5">
              <div class="bg-card-tooltip-border h-3 w-28 animate-pulse rounded" />
              <div class="bg-card-tooltip-border h-3 w-10 animate-pulse rounded" />
            </div>
          </template>
        </template>
      </ChartTooltip>
    </div>

    <div class="text-muted-foreground relative h-3.5 text-[10px]">
      <span
        v-for="tick in axisTicks"
        :key="tick.key"
        :class="cn('absolute whitespace-nowrap', tick.shift, tick.isToday && 'text-foreground font-bold')"
        :style="{ left: tick.left }"
      >
        {{ tick.label }}
      </span>
    </div>
  </div>
</template>
