<script setup lang="ts">
import type { CurrencyModel } from '@bt/shared/types';

import AmountWithCurrencyField from './amount-with-currency-field.vue';
import FormRow from './form-row.vue';
import OptionalRemoveButton from './optional-remove-button.vue';

defineProps<{
  visible: boolean;
  disabled: boolean;
  currencies: CurrencyModel[];
  optionLabel: (currency: CurrencyModel) => string;
  suggestVisible: boolean;
  suggestedAmount?: number | null;
  suggestedDate: Date;
  removeLabelKey: string;
}>();
const amount = defineModel<number | null | undefined>('amount', { required: true });
const currency = defineModel<CurrencyModel | null | undefined>('currency', { required: true });
const emit = defineEmits<{
  'after-enter': [element: Element];
  'apply-suggestion': [];
  remove: [];
}>();
</script>

<template>
  <Transition name="lajur-flow-row" @after-enter="emit('after-enter', $event)">
    <div v-if="visible" class="lajur-flow-row">
      <div>
        <FormRow data-optional-field="originalAmount">
          <AmountWithCurrencyField
            v-model:amount="amount"
            v-model:currency="currency"
            :currencies="currencies"
            :option-label="optionLabel"
            :label="$t('dialogs.manageTransaction.form.originalAmountLabel')"
            :disabled="disabled"
            :suggest-visible="suggestVisible"
            :suggested-amount="suggestedAmount"
            :suggested-date="suggestedDate"
            @apply-suggestion="emit('apply-suggestion')"
          >
            <template #label-right>
              <OptionalRemoveButton :label="$t(removeLabelKey)" :disabled="disabled" @remove="emit('remove')" />
            </template>
          </AmountWithCurrencyField>
        </FormRow>
      </div>
    </div>
  </Transition>
</template>
