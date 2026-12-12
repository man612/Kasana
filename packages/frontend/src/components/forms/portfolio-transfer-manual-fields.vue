<script setup lang="ts">
import DateField from '@/components/fields/date-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import TextareaField from '@/components/fields/textarea-field.vue';
import type { UserCurrencyModel } from '@bt/shared/types';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

const props = defineProps<{
  showCurrencySelection: boolean;
  currencyOptions: UserCurrencyModel[];
  currencyLabel: (currency: UserCurrencyModel) => string;
  amountCurrencyCode?: string;
  disabled?: boolean;
  currencyError: string;
  amountError: string;
  dateError: string;
}>();

const currency = defineModel<UserCurrencyModel | null>('currency', { required: true });
const amount = defineModel<number | null>('amount', { required: true });
const date = defineModel<Date>('date', { required: true });
const description = defineModel<string>('description', { required: true });
const emit = defineEmits<{
  'touch-amount': [];
  'touch-date': [];
}>();

const { t } = useI18n();
const amountLabel = computed(() =>
  props.amountCurrencyCode
    ? t('forms.portfolioTransfer.amountLabelWithCurrency', {
        currency: props.amountCurrencyCode === 'IDR' ? 'Rp' : props.amountCurrencyCode,
      })
    : t('forms.portfolioTransfer.amountLabel'),
);
</script>

<template>
  <SelectField
    v-if="showCurrencySelection"
    v-model="currency"
    :label="$t('forms.portfolioTransfer.currencyLabel')"
    :values="currencyOptions"
    value-key="currencyCode"
    :label-key="currencyLabel"
    :placeholder="$t('forms.portfolioTransfer.currencyPlaceholder')"
    :disabled="disabled"
    :error-message="currencyError"
  />

  <FormattedAmountField
    v-model="amount"
    :currency-code="amountCurrencyCode"
    :label="amountLabel"
    :placeholder="$t('forms.portfolioTransfer.amountPlaceholder')"
    :disabled="disabled"
    :error-message="amountError"
    @blur="emit('touch-amount')"
  />

  <DateField
    v-model="date"
    :label="$t('forms.portfolioTransfer.dateLabel')"
    :disabled="disabled"
    :error-message="dateError"
    @blur="emit('touch-date')"
  />

  <TextareaField
    :rows="1"
    :max-rows="3"
    v-model="description"
    :label="$t('forms.portfolioTransfer.descriptionLabel')"
    :placeholder="$t('forms.portfolioTransfer.descriptionPlaceholder')"
    :disabled="disabled"
  />
</template>
