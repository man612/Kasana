<script setup lang="ts">
import FormRow from '@/components/dialogs/manage-transaction/components/form-row.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import { Button } from '@/components/lib/ui/button';

defineProps<{
  amount: number | null;
  currencyCode?: string;
  disabled: boolean;
  errorMessage?: string;
  canFillRecordedOutstanding: boolean;
  showSameCurrencyHint: boolean;
  showOutstandingNote: boolean;
  overdrawAccountName: string | null;
}>();

const emit = defineEmits<{
  'update:amount': [value: number | null];
  'fill-recorded-outstanding': [];
  blur: [];
}>();
</script>

<template>
  <FormRow>
    <FormattedAmountField
      :model-value="amount"
      :currency-code="currencyCode"
      :label="$t('dialogs.loanPayment.amountLabel')"
      :placeholder="$t('dialogs.loanPayment.amountPlaceholder')"
      :disabled="disabled"
      :error-message="errorMessage"
      @update:model-value="emit('update:amount', $event)"
      @blur="emit('blur')"
    >
      <template #field-right>
        <Button
          type="button"
          variant="outline"
          size="sm"
          :disabled="!canFillRecordedOutstanding"
          :aria-label="$t('dialogs.loanPayment.fillRecordedOutstanding')"
          class="h-11 shrink-0 px-2.5 motion-safe:active:scale-[0.98] md:h-9"
          @click="emit('fill-recorded-outstanding')"
        >
          <span class="sm:hidden">{{ $t('dialogs.loanPayment.fillOutstandingShort') }}</span>
          <span class="max-sm:hidden">{{ $t('dialogs.loanPayment.fillRecordedOutstanding') }}</span>
        </Button>
      </template>
    </FormattedAmountField>
    <p v-if="showSameCurrencyHint" class="text-muted-foreground text-xs">
      {{ $t('dialogs.loanPayment.fillRequiresSameCurrency') }}
    </p>
  </FormRow>
  <Transition name="lajur-info-reveal">
    <p v-if="showOutstandingNote" class="text-muted-foreground text-xs leading-relaxed" role="status">
      {{ $t('dialogs.loanPayment.fillOutstandingNotice') }}
    </p>
  </Transition>

  <p v-if="overdrawAccountName !== null" class="text-warning-text -mt-1 px-1 text-xs">
    {{ $t('dialogs.loanPayment.overdrawWarning', { account: overdrawAccountName }) }}
  </p>
</template>
