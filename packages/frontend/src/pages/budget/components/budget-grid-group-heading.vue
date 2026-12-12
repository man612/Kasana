<script setup lang="ts">
import { cn } from '@/lib/utils';

import type { sumLineTotals } from '../helpers/layout';
import { GRID_ROW_CLASS, amountToneClass } from '../helpers/reporting';
import { MOBILE_ASSIGNED_CLASS, MOBILE_AVAILABLE_CLASS } from './budget-grid-line-layout';

defineProps<{
  narrow: boolean;
  totals: Pick<ReturnType<typeof sumLineTotals>, 'assigned' | 'activity' | 'available'>;
  formatShortBaseCurrency: (input: { amount: number }) => string;
}>();

defineSlots<{
  selection?: () => unknown;
  controls: () => unknown;
  actions?: () => unknown;
}>();
</script>

<template>
  <div v-if="!narrow" :class="cn(GRID_ROW_CLASS, 'border-border bg-muted border-t py-1.5 text-sm font-medium')">
    <slot name="selection" />
    <slot name="controls" />
    <span class="text-right tabular-nums">{{ formatShortBaseCurrency({ amount: totals.assigned }) }}</span>
    <span class="text-muted-foreground text-right tabular-nums">{{
      formatShortBaseCurrency({ amount: totals.activity })
    }}</span>
    <span :class="cn('text-right tabular-nums', amountToneClass({ amount: totals.available }))">
      {{ formatShortBaseCurrency({ amount: totals.available }) }}
    </span>
    <slot name="actions" />
  </div>
  <div v-else class="border-border bg-muted flex items-center gap-3 border-t px-4 py-1.5 text-sm font-medium">
    <slot name="selection" />
    <span class="min-w-0 flex-1"><slot name="controls" /></span>
    <span :class="cn(MOBILE_ASSIGNED_CLASS, 'flex flex-col')">
      <span class="text-muted-foreground text-[10px] font-medium tracking-wide uppercase">
        {{ $t('budgetPlans.grid.assigned') }}
      </span>
      <span>{{ formatShortBaseCurrency({ amount: totals.assigned }) }}</span>
    </span>
    <span :class="cn(MOBILE_AVAILABLE_CLASS, 'flex flex-col')">
      <span class="text-muted-foreground text-[10px] font-medium tracking-wide uppercase">
        {{ $t('budgetPlans.grid.available') }}
      </span>
      <span :class="amountToneClass({ amount: totals.available })">
        {{ formatShortBaseCurrency({ amount: totals.available }) }}
      </span>
    </span>
  </div>
</template>
