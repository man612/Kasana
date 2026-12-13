<script setup lang="ts">
import PickTransactionDialog from '@/components/dialogs/pick-transaction-dialog.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import type { TRANSACTION_TYPES, TransactionModel } from '@bt/shared/types';
import { X } from '@lucide/vue';

/** Visual transaction selection only. The form owns the accepted transaction and transfer draft. */
defineProps<{ linkedTransaction: TransactionModel | null; transactionType: TRANSACTION_TYPES; disabled?: boolean }>();
const pickerOpen = defineModel<boolean>('pickerOpen', { required: true });
const emit = defineEmits<{ select: [transaction: TransactionModel]; clear: [] }>();
</script>

<template>
  <div v-if="!linkedTransaction">
    <UiButton type="button" variant="outline" class="w-full" :disabled="disabled" @click="pickerOpen = true">
      {{ $t('forms.portfolioTransfer.linkExistingTransaction') }}
    </UiButton>
  </div>
  <div v-else class="flex items-center gap-2">
    <div class="min-w-0 flex-1">
      <TransactionRecord :tx="linkedTransaction" :as-button="false" />
    </div>
    <UiButton type="button" variant="ghost" size="icon" class="size-8 shrink-0" @click="emit('clear')">
      <X :size="16" />
    </UiButton>
  </div>
  <PickTransactionDialog
    v-model:open="pickerOpen"
    :transaction-type="transactionType"
    @select="emit('select', $event)"
  />
</template>
