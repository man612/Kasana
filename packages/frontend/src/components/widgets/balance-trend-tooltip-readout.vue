<script setup lang="ts">
import {
  ChartTooltip,
  ChartTooltipDivider,
  ChartTooltipHeader,
  ChartTooltipRow,
} from '@/components/common/charts/chart-tooltip';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { formatBalanceDelta, formatBalanceDeltaPercent, shouldDisplayBalanceDelta } from './balance-trend-delta';
import type { BalanceTypeValue } from './balance-trend-series';
import type { BalanceTrendTooltipData } from './balance-trend-tooltip-data';

const props = defineProps<{
  content: BalanceTrendTooltipData;
  balanceType: BalanceTypeValue;
  metricLabel: string;
  usesLoanBalance: boolean;
  currency?: string;
  included: { ventures: boolean; vehicles: boolean; loans: boolean };
  formatBaseCurrency: (value: number) => string;
}>();
const { t } = useI18n();

const deltaColorClass = (delta: number) => ({
  'text-success-text': delta > 0,
  'text-app-expense-color': delta < 0,
  'text-card-tooltip-muted': delta === 0,
});

const rows = computed(() => {
  if (props.balanceType !== 'total') return [];

  const { accounts, portfolios, ventures, vehicles, loans } = props.content.breakdown;
  return [
    { key: 'accounts', label: t('dashboard.widgets.balanceTrend.tooltip.accounts'), ...accounts, show: true },
    { key: 'portfolios', label: t('dashboard.widgets.balanceTrend.tooltip.portfolios'), ...portfolios, show: true },
    {
      key: 'ventures',
      label: t('dashboard.widgets.balanceTrend.tooltip.ventures'),
      ...ventures,
      show: props.included.ventures,
    },
    {
      key: 'vehicles',
      label: t('dashboard.widgets.balanceTrend.tooltip.vehicles'),
      ...vehicles,
      show: props.included.vehicles,
    },
    { key: 'loans', label: t('dashboard.widgets.balanceTrend.tooltip.loans'), ...loans, show: props.included.loans },
  ].filter((row) => row.show);
});
</script>

<template>
  <ChartTooltip data-testid="balance-trend-tooltip-content">
    <ChartTooltipHeader>{{ content.dateLabel }}</ChartTooltipHeader>

    <ChartTooltipRow v-for="row in rows" :key="row.key" :label="row.label">
      <template #value>
        {{ formatBaseCurrency(row.value)
        }}<span
          v-if="shouldDisplayBalanceDelta({ delta: row.delta })"
          class="ml-1 text-xs font-medium"
          :class="deltaColorClass(row.delta)"
          >({{ formatBalanceDelta({ delta: row.delta, currency }) }})</span
        >
      </template>
    </ChartTooltipRow>

    <ChartTooltipDivider v-if="rows.length" />

    <ChartTooltipRow
      total
      :label="balanceType === 'total' ? $t('dashboard.widgets.balanceTrend.tooltip.total') : metricLabel"
      :value="formatBaseCurrency(content.totalBalance)"
    />

    <div
      v-if="content.deltaAbsolute !== null"
      class="mt-1 text-xs font-semibold tabular-nums"
      :class="deltaColorClass(usesLoanBalance ? -content.deltaAbsolute : content.deltaAbsolute)"
    >
      {{ formatBalanceDelta({ delta: content.deltaAbsolute, currency }) }}
      <template v-if="content.deltaPercent !== null">
        ({{ formatBalanceDeltaPercent({ percent: content.deltaPercent }) }})
      </template>
    </div>
  </ChartTooltip>
</template>
