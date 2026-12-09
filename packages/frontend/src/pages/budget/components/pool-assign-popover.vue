<script setup lang="ts">
import ResponsivePopover from '@/components/common/responsive-popover.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import { Button } from '@/components/lib/ui/button';
import { useFormatCurrency } from '@/composable';
import type { BudgetPlanPeriodView } from '@bt/shared/types';
import { ChevronDownIcon } from '@lucide/vue';
import { computed, watch } from 'vue';

import { usePoolAssignment } from '../composables/use-pool-assignment';
import { buildPoolAssignPayload, groupLines } from '../helpers';

const props = defineProps<{ planId: string; view: BudgetPlanPeriodView; prominent?: boolean }>();

const { formatBaseCurrency } = useFormatCurrency();

const lineOptions = computed(() => {
  const { ungrouped, groups } = groupLines({ lines: props.view.lines, groups: props.view.groups });
  return [...ungrouped, ...groups.flatMap((section) => section.lines)].map((line) => ({
    value: line.lineId,
    label: line.name,
  }));
});
const { isOpen, lineId, amount, selectedLine, payload, isPending, submit } = usePoolAssignment({
  props,
  getLines: () => props.view.lines,
  buildPayload: buildPoolAssignPayload,
});

watch(isOpen, (open) => {
  if (!open) return;
  amount.value = Math.max(props.view.pool?.readyToAssign ?? 0, 0);
  if (!selectedLine.value) lineId.value = null;
});
</script>

<template>
  <ResponsivePopover align="end" v-model:open="isOpen" :title="$t('budgetPlans.pool.assignTitle')" content-class="w-80">
    <template #trigger>
      <Button :size="prominent ? 'default' : 'sm'" :disabled="!view.lines.length">
        <template v-if="prominent">
          {{ $t('budgetPlans.pool.assignAmount', { amount: formatBaseCurrency(view.pool?.readyToAssign ?? 0) }) }}
        </template>
        <template v-else>{{ $t('budgetPlans.pool.assign') }}</template>
        <ChevronDownIcon class="size-4" />
      </Button>
    </template>

    <form class="grid gap-3" @submit.prevent="submit">
      <SelectField
        :model-value="lineOptions.find((option) => option.value === lineId) ?? null"
        :values="lineOptions"
        :label="$t('budgetPlans.pool.toLabel')"
        :placeholder="$t('budgetPlans.pool.toPlaceholder')"
        with-search
        @update:model-value="(option) => (lineId = option?.value ?? null)"
      />

      <FormattedAmountField
        :model-value="amount"
        :label="$t('budgetPlans.pool.amountLabel')"
        :placeholder="$t('budgetPlans.assign.amountPlaceholder')"
        @update:model-value="(value) => (amount = value)"
      />

      <Button type="submit" :disabled="isPending || !payload">
        {{ $t('budgetPlans.pool.assignSubmit', { amount: formatBaseCurrency(amount ?? 0) }) }}
      </Button>
    </form>
  </ResponsivePopover>
</template>
