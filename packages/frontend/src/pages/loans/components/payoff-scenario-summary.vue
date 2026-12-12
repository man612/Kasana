<script setup lang="ts">
import { formatDuration } from '@/js/helpers/format-duration';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { type PayoffScenario, comparePayoffScenarios } from '../utils/payoff-schedule';

const DURATION_KEYS = {
  years: 'loans.detail.payoffChart.yearsLabel',
  months: 'loans.detail.payoffChart.monthsLabel',
  yearsMonths: 'loans.detail.payoffChart.yearsMonthsLabel',
};
// Typographic minus (U+2212), not a hyphen-minus, to align with the `+` glyph in tabular figures.
const MINUS_SIGN = '−';

export type PayoffScenarioKey = 'minimum' | 'planned' | 'custom';

export interface PayoffScenarioDefinition {
  key: PayoffScenarioKey;
  payment: number | null;
  dashed: boolean;
  scenario: PayoffScenario | null;
}

const props = defineProps<{
  scenarios: PayoffScenarioDefinition[];
  backendPlannedPayoffDate: Date | null;
  formatDate: (date: Date, pattern: string) => string;
  formatCurrency: (amount: number) => string;
}>();

const { t } = useI18n();

const SCENARIO_SWATCH: Record<PayoffScenarioKey, { dashed: boolean; bgClass?: string; borderClass?: string }> = {
  minimum: { dashed: true, borderClass: 'border-muted-foreground' },
  planned: { dashed: false, bgClass: 'bg-primary' },
  custom: { dashed: false, bgClass: 'bg-app-income-color' },
};

const legendEntries = computed(() =>
  props.scenarios
    .filter((d) => d.payment != null && d.payment > 0)
    .map((d) => ({
      key: d.key,
      name: t(`loans.detail.payoffChart.legend.${d.key}`),
      dashed: SCENARIO_SWATCH[d.key].dashed,
      bgClass: SCENARIO_SWATCH[d.key].bgClass,
      borderClass: SCENARIO_SWATCH[d.key].borderClass,
      payoffText: d.scenario?.paysOff
        ? props.formatDate(
            (d.key === 'planned' ? props.backendPlannedPayoffDate : null) ?? (d.scenario.payoffDate as Date),
            'MMM yyyy',
          )
        : t('loans.detail.payoffChart.neverPaysOff'),
    })),
);

// Per-scenario comparison vs the planned baseline; falls back to an absolute summary without one.
const comparisons = computed(() => {
  const planned = props.scenarios.find(({ key }) => key === 'planned')?.scenario;
  const baseline = planned?.paysOff ? planned : null;

  const result: Array<{
    key: PayoffScenarioKey;
    name: string;
    hasBaseline: boolean;
    savesInterest?: boolean;
    costsInterest?: boolean;
    faster?: boolean;
    slower?: boolean;
    interestText?: string;
    timeText?: string;
    payoffDateText?: string;
    totalInterestText?: string;
  }> = [];

  for (const key of ['custom', 'minimum'] as const) {
    const def = props.scenarios.find((item) => item.key === key);
    const scenario = def?.scenario;
    if (!def || def.payment == null || def.payment <= 0 || !scenario?.paysOff) continue;

    const name = t(`loans.detail.payoffChart.legend.${key}`);

    if (baseline) {
      const { savesInterest, costsInterest, faster, slower, sameInterest, sameTime, interestDelta, monthsDelta } =
        comparePayoffScenarios({ scenario, baseline });

      result.push({
        key,
        name,
        hasBaseline: true,
        savesInterest,
        costsInterest,
        faster,
        slower,
        interestText: sameInterest
          ? t('loans.detail.payoffChart.sameAsPlanned')
          : `${interestDelta < 0 ? MINUS_SIGN : '+'}${props.formatCurrency(Math.abs(interestDelta))}`,
        timeText: sameTime
          ? t('loans.detail.payoffChart.sameAsPlanned')
          : monthsDelta < 0
            ? t('loans.detail.payoffChart.earlierBy', {
                time: formatDuration({ months: Math.abs(monthsDelta), t, keys: DURATION_KEYS }),
              })
            : t('loans.detail.payoffChart.laterBy', {
                time: formatDuration({ months: monthsDelta, t, keys: DURATION_KEYS }),
              }),
      });
    } else {
      result.push({
        key,
        name,
        hasBaseline: false,
        payoffDateText: props.formatDate(scenario.payoffDate as Date, 'MMM d, yyyy'),
        totalInterestText: props.formatCurrency(scenario.totalInterest ?? 0),
      });
    }
  }

  return result;
});
</script>

<template>
  <!-- Legend: one row per scenario with its payoff date. -->
  <div class="flex flex-wrap items-center justify-center gap-x-5 gap-y-2 text-xs">
    <div v-for="entry in legendEntries" :key="entry.key" class="flex items-center gap-2">
      <span v-if="entry.dashed" class="inline-block w-5 border-t-2 border-dashed" :class="entry.borderClass"></span>
      <span v-else class="inline-block h-0.5 w-5 rounded-full" :class="entry.bgClass"></span>
      <span class="text-muted-foreground">{{ entry.name }}</span>
      <span class="font-medium tabular-nums">{{ entry.payoffText }}</span>
    </div>
  </div>

  <!-- Interest & time saved/cost vs the planned payment. -->
  <div v-if="comparisons.length" class="grid grid-cols-1 gap-3 @lg/loan-payoff:grid-cols-2">
    <div v-for="c in comparisons" :key="c.key" class="bg-muted/40 rounded-lg px-3 py-2.5">
      <div class="mb-1.5 text-xs font-medium">{{ c.name }}</div>
      <template v-if="c.hasBaseline">
        <div class="flex items-center justify-between gap-2 text-xs">
          <span class="text-muted-foreground">{{ $t('loans.detail.payoffChart.interestVsPlanned') }}</span>
          <span
            class="shrink-0 font-medium whitespace-nowrap tabular-nums"
            :class="c.savesInterest ? 'text-app-income-color' : c.costsInterest ? 'text-app-expense-color' : ''"
          >
            {{ c.interestText }}
          </span>
        </div>
        <div class="mt-1 flex items-center justify-between gap-2 text-xs">
          <span class="text-muted-foreground">{{ $t('loans.detail.payoffChart.payoffVsPlanned') }}</span>
          <span
            class="shrink-0 font-medium whitespace-nowrap"
            :class="c.faster ? 'text-app-income-color' : c.slower ? 'text-app-expense-color' : ''"
          >
            {{ c.timeText }}
          </span>
        </div>
      </template>
      <template v-else>
        <div class="flex items-center justify-between gap-2 text-xs">
          <span class="text-muted-foreground">{{ $t('loans.detail.projection.payoffDate') }}</span>
          <span class="shrink-0 font-medium whitespace-nowrap">{{ c.payoffDateText }}</span>
        </div>
        <div class="mt-1 flex items-center justify-between gap-2 text-xs">
          <span class="text-muted-foreground">{{ $t('loans.detail.projection.totalInterestRemaining') }}</span>
          <span class="shrink-0 font-medium whitespace-nowrap tabular-nums">{{ c.totalInterestText }}</span>
        </div>
      </template>
    </div>
  </div>
</template>
