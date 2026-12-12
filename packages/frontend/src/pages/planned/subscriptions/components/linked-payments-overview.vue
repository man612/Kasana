<script setup lang="ts">
import { ChartTooltipHeader } from '@/components/common/charts/chart-tooltip';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import { format } from 'date-fns';
import { computed } from 'vue';

import type { buildLinkedPaymentsSummary, LinkedPaymentsChartGap } from '../linked-payments-summary';
import { type LinkedPaymentCurrencyFormatter, makeLinkedPaymentsNativeDisplay } from './linked-payments-native-display';

type Overview = Pick<ReturnType<typeof buildLinkedPaymentsSummary>, 'stats' | 'chart' | 'drift'>;

const props = defineProps<{ summary: Overview; formatAmountByCurrencyCode: LinkedPaymentCurrencyFormatter }>();
const formatAmountByCurrencyCode: LinkedPaymentCurrencyFormatter = (amount, currencyCode) =>
  props.formatAmountByCurrencyCode(amount, currencyCode);
const { formatNativeLines, formatNativeList } = makeLinkedPaymentsNativeDisplay(formatAmountByCurrencyCode);

/** A payment recorded without an exchange rate has refAmount 0; a ref total would then understate. */
const missingRefRates = computed(() => {
  const { refTotal, totalsByCurrency } = props.summary.stats;
  return refTotal === 0 && totalsByCurrency.some(({ total }) => total !== 0);
});

/** The "≈" disclosure: shown whenever the headline number is a conversion, not a booked amount. */
const showApprox = computed(() => props.summary.stats.isConverted && !missingRefRates.value);

const primaryTotal = computed(() => {
  const { refTotal, refCurrencyCode, totalsByCurrency } = props.summary.stats;
  if (missingRefRates.value) return formatNativeList({ totals: totalsByCurrency });
  return refCurrencyCode ? formatAmountByCurrencyCode(refTotal, refCurrencyCode) : '–';
});

/** Mixed native currencies: the breakdown only works as a per-line tooltip list. */
const totalBreakdownLines = computed(() => {
  const { totalsByCurrency } = props.summary.stats;
  if (!showApprox.value || totalsByCurrency.length < 2) return [];
  return formatNativeLines({ totals: totalsByCurrency });
});

/** Single foreign currency: the native sum is a real billed amount and earns an inline line. */
const nativeTotalLine = computed(() => {
  const { totalsByCurrency } = props.summary.stats;
  if (!showApprox.value || totalsByCurrency.length !== 1) return null;
  return formatNativeList({ totals: totalsByCurrency });
});

const formattedAverage = computed(() => {
  const { refAverage, refCurrencyCode, nativeAverage } = props.summary.stats;
  if (missingRefRates.value) {
    return nativeAverage ? formatAmountByCurrencyCode(nativeAverage.amount, nativeAverage.currencyCode) : '–';
  }
  if (refAverage === null || !refCurrencyCode) return '–';
  return formatAmountByCurrencyCode(refAverage, refCurrencyCode);
});

/** The provider's sticker price, shown when the whole history is billed in one foreign currency. */
const nativeAverageLine = computed(() => {
  const { nativeAverage, refCurrencyCode } = props.summary.stats;
  if (!showApprox.value || !nativeAverage || nativeAverage.currencyCode === refCurrencyCode) return null;
  return formatAmountByCurrencyCode(nativeAverage.amount, nativeAverage.currencyCode);
});

const formattedLastPayment = computed(() => {
  const { lastPaymentTime } = props.summary.stats;
  return lastPaymentTime ? format(lastPaymentTime, 'd MMM yyyy') : '–';
});

const driftKeypath = computed(() =>
  props.summary.drift?.direction === 'down'
    ? 'planned.subscriptions.linked.driftDown'
    : 'planned.subscriptions.linked.driftUp',
);

/** Grows the gap block to the width its skipped slots would occupy as bars, capped like the bars. */
const gapBlockStyle = ({ gap }: { gap: LinkedPaymentsChartGap }) => ({
  flex: `${gap.slotCount} 1 0%`,
  maxWidth: `calc(${gap.slotCount} * var(--chart-slot-max) + ${gap.slotCount - 1} * var(--chart-slot-gap))`,
});
</script>

<template>
  <div
    class="bg-card border-border mb-3 flex flex-col rounded-lg border @lg/linked:gap-3 @lg/linked:border-0 @lg/linked:bg-transparent"
  >
    <div
      class="@lg/linked:border-border @lg/linked:bg-card flex flex-col p-3 @lg/linked:flex-row @lg/linked:overflow-hidden @lg/linked:rounded-lg @lg/linked:border @lg/linked:p-0"
    >
      <div class="@lg/linked:border-border @lg/linked:flex-1 @lg/linked:border-r @lg/linked:px-4 @lg/linked:py-2.5">
        <p class="text-muted-foreground text-[11px] font-medium tracking-wider uppercase">
          {{ $t('planned.subscriptions.linked.totalPaid') }}
        </p>
        <p class="text-amount text-xl @lg/linked:text-base">
          <ResponsiveTooltip v-if="totalBreakdownLines.length" :delay-duration="100">
            <span class="decoration-muted-foreground/50 cursor-default underline decoration-dotted underline-offset-4">
              <span class="text-muted-foreground">≈</span> {{ primaryTotal }}
            </span>
            <template #content>
              <p class="text-muted-foreground mb-1 text-xs">
                {{ $t('planned.subscriptions.linked.convertedTooltip') }}
              </p>
              <p v-for="line in totalBreakdownLines" :key="line" class="tabular-nums">{{ line }}</p>
            </template>
          </ResponsiveTooltip>
          <template v-else>
            <span v-if="showApprox" class="text-muted-foreground">≈</span> {{ primaryTotal }}
          </template>
        </p>
        <p v-if="nativeTotalLine" class="text-muted-foreground mt-0.5 text-xs font-medium">
          {{ nativeTotalLine }}
        </p>
      </div>

      <div class="border-border/60 mt-2.5 flex gap-6 border-t pt-2.5 @lg/linked:contents">
        <div class="@lg/linked:border-border @lg/linked:flex-1 @lg/linked:border-r @lg/linked:px-4 @lg/linked:py-2.5">
          <p class="text-muted-foreground text-[11px] font-medium tracking-wider uppercase">
            {{ $t('planned.subscriptions.linked.average') }}
          </p>
          <p class="text-amount text-sm @lg/linked:text-base">
            <span v-if="showApprox" class="text-muted-foreground">≈</span> {{ formattedAverage }}
          </p>
          <p v-if="nativeAverageLine" class="text-muted-foreground mt-0.5 text-xs font-medium">
            {{ nativeAverageLine }}
          </p>
        </div>
        <div class="@lg/linked:flex-1 @lg/linked:px-4 @lg/linked:py-2.5">
          <p class="text-muted-foreground text-[11px] font-medium tracking-wider uppercase">
            {{ $t('planned.subscriptions.linked.lastPayment') }}
          </p>
          <p class="text-amount text-sm @lg/linked:text-base">{{ formattedLastPayment }}</p>
        </div>
      </div>
    </div>

    <div
      v-if="summary.chart || summary.drift"
      class="border-border/60 @lg/linked:border-border @lg/linked:bg-card border-t px-3 pt-3 pb-2.5 @lg/linked:rounded-lg @lg/linked:border @lg/linked:p-3.5"
    >
      <div
        v-if="summary.chart"
        class="flex h-11 items-end gap-(--chart-slot-gap) [--chart-slot-gap:0.25rem] [--chart-slot-max:2.25rem] @lg/linked:h-14 @lg/linked:[--chart-slot-gap:0.375rem]"
        role="img"
        :aria-label="$t('planned.subscriptions.linked.chartLabel')"
      >
        <template v-for="chartSlot in summary.chart" :key="chartSlot.id">
          <ResponsiveTooltip
            v-if="chartSlot.kind === 'payment'"
            variant="chart"
            content-class-name="min-w-0"
            :delay-duration="100"
          >
            <div
              class="max-w-(--chart-slot-max) min-w-2 flex-1 rounded-t-sm"
              :class="chartSlot.isLatest ? 'bg-app-expense-color' : 'bg-app-expense-color/30'"
              :style="{ height: `${chartSlot.heightPct}%` }"
            />
            <template #content>
              <ChartTooltipHeader>{{ chartSlot.monthLabel }}</ChartTooltipHeader>
              <div class="font-semibold whitespace-nowrap tabular-nums">
                {{ formatAmountByCurrencyCode(chartSlot.amount, chartSlot.currencyCode) }}
              </div>
              <div
                v-if="chartSlot.currencyCode !== chartSlot.refCurrencyCode"
                class="text-card-tooltip-muted mt-0.5 whitespace-nowrap tabular-nums"
              >
                ≈ {{ formatAmountByCurrencyCode(chartSlot.refAmount, chartSlot.refCurrencyCode) }}
              </div>
            </template>
          </ResponsiveTooltip>

          <ResponsiveTooltip v-else variant="chart" content-class-name="min-w-0" :delay-duration="100">
            <div class="flex h-full items-end gap-(--chart-slot-gap)" :style="gapBlockStyle({ gap: chartSlot })">
              <div
                v-for="index in chartSlot.slotCount"
                :key="index"
                class="border-border max-w-(--chart-slot-max) min-w-2 flex-1 rounded-t-sm border border-dashed bg-transparent"
                style="height: 25%"
              />
            </div>
            <template #content>
              <span class="tabular-nums">
                {{ $t('planned.subscriptions.linked.gapTooltip', { range: chartSlot.rangeLabel }) }}
              </span>
            </template>
          </ResponsiveTooltip>
        </template>
      </div>

      <i18n-t
        v-if="summary.drift"
        :keypath="driftKeypath"
        tag="p"
        class="text-muted-foreground mt-2.5 text-xs first:mt-0"
      >
        <template #percent>
          <span
            class="font-semibold"
            :class="summary.drift.direction === 'up' ? 'text-app-expense-color' : 'text-success-text'"
          >
            {{ summary.drift.percent }}
          </span>
        </template>
        <template #date>{{ format(summary.drift.firstPaymentTime, 'MMM yyyy') }}</template>
      </i18n-t>
    </div>
  </div>
</template>
