<script setup lang="ts">
import CurrencyChip from '@/components/common/currency-chip.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import { ref } from 'vue';

import FormRow from './form-row.vue';

defineProps<{
  amount: number | null;
  currencyCode?: string;
  disabled: boolean;
  isMultiAccount: boolean;
  autofocus: boolean;
  errorMessage?: string;
  isPreAnchorLoanPayment: boolean;
  wouldOverdrawLoanSource: boolean;
  accountName: string;
}>();
const emit = defineEmits<{ 'update:amount': [amount: number | null]; blur: [] }>();
const fieldRef = ref<InstanceType<typeof FormattedAmountField> | null>(null);
defineExpose({ focus: () => fieldRef.value?.focus(), select: () => fieldRef.value?.select() });
</script>

<template>
  <div data-testid="transaction-amount-date-stack">
    <FormRow>
      <FormattedAmountField
        ref="fieldRef"
        :model-value="amount"
        :currency-code="currencyCode"
        :label="$t('dialogs.manageTransaction.form.amountLabel')"
        :disabled="isMultiAccount || disabled"
        animate-error
        :error-message="isMultiAccount ? undefined : errorMessage"
        :autofocus="autofocus"
        :title="isMultiAccount ? $t('dialogs.manageTransaction.form.paymentLegs.amountLockedHint') : undefined"
        @update:model-value="emit('update:amount', $event)"
        @blur="emit('blur')"
      >
        <template #label-right><slot name="date" /></template>
        <template #iconTrailing>
          <CurrencyChip v-if="currencyCode && currencyCode !== 'IDR'" :code="currencyCode" />
        </template>
      </FormattedAmountField>
    </FormRow>
  </div>

  <p v-if="isPreAnchorLoanPayment" class="text-muted-foreground px-1 text-xs">
    {{ $t('dialogs.loanPayment.preAnchorHint') }}
  </p>
  <p v-if="wouldOverdrawLoanSource" class="text-warning-text -mt-1 px-1 text-xs">
    {{ $t('dialogs.loanPayment.overdrawWarning', { account: accountName }) }}
  </p>
</template>
