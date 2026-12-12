<script setup lang="ts">
import { InfoIcon } from '@lucide/vue';

import { FORM_TYPES } from '../types';

defineProps<{ transactionType: FORM_TYPES }>();
</script>

<template>
  <div class="lajur-transaction-mode-copy relative grid min-h-[2lh] text-xs leading-relaxed">
    <Transition name="lajur-form-copy">
      <p
        :key="transactionType"
        class="text-muted-foreground col-start-1 row-start-1 flex items-start gap-1.5 px-0.5"
        data-testid="transaction-mode-help"
        role="note"
      >
        <InfoIcon class="mt-0.5 size-3.5 shrink-0" />
        {{
          $t(
            transactionType === FORM_TYPES.expense
              ? 'dialogs.manageTransaction.typeSelector.expenseHint'
              : transactionType === FORM_TYPES.income
                ? 'dialogs.manageTransaction.typeSelector.incomeHint'
                : 'dialogs.manageTransaction.typeSelector.transferHint',
          )
        }}
      </p>
    </Transition>
  </div>
</template>
