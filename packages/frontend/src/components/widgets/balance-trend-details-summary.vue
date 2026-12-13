<script setup lang="ts">
import FitAmount from '@/components/common/fit-amount.vue';
import { computed } from 'vue';

import type { BalanceProjection } from './balance-trend-projection';
import { type BalanceTypeValue, type ChartPoint, summarizeBalanceTrend } from './balance-trend-series';

const props = defineProps<{
  balanceType: BalanceTypeValue;
  points: ChartPoint[];
  projection: Pick<BalanceProjection, 'planCount' | 'projectedValue'> | null;
  projectionThroughDate: string;
  formatBaseCurrency: (amount: number) => string;
}>();

const summaryStats = computed(() => summarizeBalanceTrend(props.points));
</script>

<template>
  <div data-testid="balance-trend-summary" class="grid gap-2 pb-1 text-xs">
    <p class="text-muted-foreground leading-relaxed">
      {{ $t(`dashboard.widgets.balanceTrend.presentation.metrics.${balanceType}.description`) }}
    </p>
    <dl v-if="summaryStats" class="border-border/60 grid grid-cols-2 gap-3 border-t pt-2">
      <div class="min-w-0">
        <dt class="text-muted-foreground">
          {{ $t('dashboard.widgets.balanceTrend.presentation.periodStart') }}
        </dt>
        <dd><FitAmount :value="summaryStats.start" class="pt-0.5 text-sm font-medium" /></dd>
      </div>
      <div class="min-w-0">
        <dt class="text-muted-foreground">
          {{ $t('dashboard.widgets.balanceTrend.presentation.periodChange') }}
        </dt>
        <dd><FitAmount :value="summaryStats.change" signed class="pt-0.5 text-sm font-medium" /></dd>
      </div>
    </dl>
  </div>
  <!-- Projected balance from pending plans; the headline above stays real-money only. -->
  <i18n-t
    v-if="projection"
    keypath="dashboard.widgets.balanceTrend.projection.summary"
    :plural="projection.planCount"
    tag="div"
    data-testid="bt-projection-summary"
    class="max-xs:px-2 text-muted-foreground -mt-2 mb-3 text-xs"
  >
    <template #amount>
      <span class="text-foreground text-sm font-semibold">{{ formatBaseCurrency(projection.projectedValue) }}</span>
    </template>
    <template #count>{{ projection.planCount }}</template>
    <template #date>{{ projectionThroughDate }}</template>
  </i18n-t>
</template>
