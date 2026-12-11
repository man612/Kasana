<script setup lang="ts">
import type { BudgetPlanCarryPolicy, BudgetPlanPeriodViewLine } from '@bt/shared/types';

defineProps<{
  line: BudgetPlanPeriodViewLine;
  hasPool: boolean;
  planCarryPolicy?: BudgetPlanCarryPolicy;
  archived: boolean;
}>();
</script>

<template>
  <span class="flex items-center gap-2 leading-5">
    <span class="min-w-0 truncate text-sm font-semibold">{{ line.name }}</span>
    <span
      v-if="!hasPool && line.assignedSource === 'override'"
      class="text-primary-text bg-primary/10 rounded-full px-1.5 py-0.5 text-[10px] font-medium"
    >
      {{ $t('budgetPlans.grid.overrideBadge') }}
    </span>
    <span
      v-if="planCarryPolicy && line.carryPolicy !== planCarryPolicy"
      class="text-muted-foreground bg-muted rounded-full px-1.5 py-0.5 text-[10px] font-medium"
    >
      {{ $t(`budgetPlans.grid.carryBadge.${line.carryPolicy}`) }}
    </span>
    <span v-if="archived" class="text-muted-foreground bg-muted rounded-full px-1.5 py-0.5 text-[10px] font-medium">
      {{ $t('budgetPlans.grid.archivedBadge') }}
    </span>
  </span>
</template>
