<script setup lang="ts">
import Button from '@/components/lib/ui/button/Button.vue';
import { TRANSACTION_TYPES } from '@bt/shared/types';
import { CircleAlert } from '@lucide/vue';

defineProps<{
  hasAnyTransactions: boolean;
  noteSearch?: string;
  transactionType: TRANSACTION_TYPES;
  isAnyFiltersApplied: boolean;
}>();

const emit = defineEmits<{
  'clear-search': [];
  'reset-filters': [];
}>();
</script>

<template>
  <template v-if="hasAnyTransactions">
    <p class="mt-4 text-center text-sm">
      {{ $t('dialogs.manageTransaction.refundRecordsList.noMoreTransactions') }}
    </p>
  </template>
  <template v-else>
    <div
      class="text-muted-foreground flex min-h-[min(20rem,50dvh)] flex-col items-center justify-center gap-4 px-6 text-center text-sm"
    >
      <CircleAlert :size="48" />
      <p>
        <template v-if="noteSearch">
          {{ $t('dialogs.manageTransaction.refundRecordsList.noSearchResults', { query: noteSearch }) }}
        </template>
        <template v-else-if="transactionType === TRANSACTION_TYPES.income">
          {{ $t('dialogs.manageTransaction.refundRecordsList.noIncomeTransactions') }}
        </template>
        <template v-else-if="transactionType === TRANSACTION_TYPES.expense">
          {{ $t('dialogs.manageTransaction.refundRecordsList.noExpenseTransactions') }}
        </template>
        <template v-else>
          {{ $t('dialogs.manageTransaction.refundRecordsList.noTransactions') }}
        </template>
      </p>

      <template v-if="noteSearch">
        <Button class="w-auto" variant="secondary" @click="emit('clear-search')">
          {{ $t('dialogs.manageTransaction.refundRecordsList.clearSearchButton') }}
        </Button>
      </template>
      <template v-else-if="isAnyFiltersApplied">
        <Button class="w-auto" variant="secondary" @click="emit('reset-filters')">
          {{ $t('dialogs.manageTransaction.refundRecordsList.resetFiltersButton') }}
        </Button>
      </template>
    </div>
  </template>
</template>
