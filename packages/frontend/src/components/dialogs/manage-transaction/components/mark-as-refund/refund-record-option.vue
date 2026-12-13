<script setup lang="ts">
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import { cn } from '@/lib/utils';
import type { TransactionModel } from '@bt/shared/types';

/** Shared between recommended and virtual rows; only the picker decides eligibility and selection. */
defineProps<{ transaction: TransactionModel; selectable: boolean; selected: boolean }>();
const emit = defineEmits<{ pick: [transaction: TransactionModel] }>();
</script>

<template>
  <div
    :class="
      cn(
        'rounded-xl border border-transparent transition-colors',
        selected && 'border-primary/70 bg-primary/10',
        !selectable && 'opacity-60',
      )
    "
  >
    <TransactionRecord
      :tx="transaction"
      compact
      show-checkbox
      :is-selectable="selectable"
      :unselectable-hint="$t('dialogs.manageTransaction.markAsRefund.refundedByCreationHint')"
      :is-selected="selected"
      @record-click="(payload) => emit('pick', payload[0])"
      @selection-change="emit('pick', transaction)"
    />
  </div>
</template>
