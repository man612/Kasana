<script setup lang="ts">
import { cn } from '@/lib/utils';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { type SpendingPace, formatPacePercent } from './helpers';

const props = defineProps<{
  monthLabel: string;
  spent: number;
  comparison: Pick<NonNullable<SpendingPace['comparison']>, 'byToday' | 'total' | 'forecast' | 'diffPercent'> | null;
  comparisonName: string;
  comparisonPillClass: string;
  hasForecast: boolean;
  daysLeft: number;
  formatBaseCurrency: (amount: number) => string;
  formatWholeBaseCurrency: (amount: number) => string;
}>();
const { t } = useI18n();

const stats = computed(() => {
  const value = props.comparison;
  if (!value) return [];
  return [
    {
      key: 'byToday',
      label: t('dashboard.widgets.spendingPace.stats.byToday', { name: props.comparisonName }),
      value: props.formatWholeBaseCurrency(value.byToday),
    },
    {
      key: 'total',
      label: t('dashboard.widgets.spendingPace.stats.total', { name: props.comparisonName }),
      value: props.formatWholeBaseCurrency(value.total),
    },
    {
      key: 'daysLeft',
      label: t('dashboard.widgets.spendingPace.stats.daysLeft'),
      value: String(props.daysLeft),
    },
  ];
});
</script>

<template>
  <div class="flex flex-wrap items-start justify-between gap-3">
    <div>
      <p class="text-muted-foreground text-xs">
        {{ $t('dashboard.widgets.spendingPace.spentIn', { month: monthLabel }) }}
      </p>
      <p class="text-2xl font-bold tracking-tight tabular-nums">{{ formatBaseCurrency(spent) }}</p>
      <div v-if="comparison" class="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs">
        <i18n-t v-if="hasForecast" keypath="dashboard.widgets.spendingPace.onTrackFor" tag="span">
          <template #amount>
            <b class="font-semibold tabular-nums">~{{ formatWholeBaseCurrency(comparison.forecast) }}</b>
          </template>
        </i18n-t>
        <span
          v-if="comparison.diffPercent !== null"
          :class="cn('rounded-full px-2 py-px text-[11px] font-bold whitespace-nowrap', comparisonPillClass)"
        >
          {{
            $t('dashboard.widgets.spendingPace.vsComparison', {
              percent: formatPacePercent({ percent: comparison.diffPercent }),
              name: comparisonName,
            })
          }}
        </span>
      </div>
    </div>

    <dl v-if="stats.length" class="hidden gap-4.5 @lg:flex">
      <div v-for="stat in stats" :key="stat.key" class="flex flex-col items-end">
        <dt class="text-muted-foreground text-[11px]">{{ stat.label }}</dt>
        <dd class="text-[15px] font-bold tabular-nums">{{ stat.value }}</dd>
      </div>
    </dl>
  </div>
</template>
