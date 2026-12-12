<script setup lang="ts">
import FormFieldHelp from '@/components/common/form-field-help.vue';
import DateField from '@/components/fields/date-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';

defineProps<{
  isEdit: boolean;
  currencyCode: string;
  originalPrincipal: number | null;
  balance: number | null;
  originalPrincipalError: string;
  balanceError: string;
  balanceExceedsPrincipal: boolean;
  correction: {
    date: Date;
    calendarOptions: { minDate: Date; maxDate: Date };
    errorMessage: string;
  } | null;
}>();

const emit = defineEmits<{
  'update:originalPrincipal': [value: number | null];
  'update:balance': [value: number | null];
  'update:balanceAsOfDate': [value: Date];
  blur: [field: 'originalPrincipal' | 'balance'];
}>();
</script>

<template>
  <div class="grid grid-cols-1 items-start gap-3 @sm/loan-form:grid-cols-2">
    <FormattedAmountField
      v-if="!isEdit"
      :model-value="originalPrincipal"
      @update:model-value="emit('update:originalPrincipal', $event)"
      :currency-code="currencyCode"
      :label="$t('forms.loan.originalPrincipalLabel')"
      :placeholder="$t('forms.loan.originalPrincipalPlaceholder')"
      :error-message="originalPrincipalError"
      @blur="emit('blur', 'originalPrincipal')"
    >
      <template #label-right><FormFieldHelp topic="loanPrincipal" /></template>
    </FormattedAmountField>
    <FormattedAmountField
      :model-value="balance"
      @update:model-value="emit('update:balance', $event)"
      :class="isEdit && '@sm/loan-form:col-span-2'"
      :currency-code="currencyCode"
      :label="isEdit ? $t('forms.loan.currentBalanceLabel') : $t('forms.loan.initialBalanceLabel')"
      :placeholder="$t('forms.loan.initialBalancePlaceholder')"
      :error-message="balanceError"
      @blur="emit('blur', 'balance')"
    >
      <template #label-right><FormFieldHelp topic="loanBalance" /></template>
    </FormattedAmountField>
    <p v-if="balanceExceedsPrincipal" class="text-warning-text -mt-2 text-xs @sm/loan-form:col-span-2">
      {{ $t('forms.loan.balanceExceedsPrincipalWarning') }}
    </p>
  </div>

  <DateField
    v-if="correction"
    :model-value="correction.date"
    @update:model-value="emit('update:balanceAsOfDate', $event)"
    :label="$t('forms.loan.balanceAsOfLabel')"
    :placeholder="$t('forms.loan.balanceAsOfPlaceholder')"
    :calendar-options="correction.calendarOptions"
    :error-message="correction.errorMessage"
  >
    <template #label-right><FormFieldHelp topic="loanBalanceDate" /></template>
  </DateField>
</template>
