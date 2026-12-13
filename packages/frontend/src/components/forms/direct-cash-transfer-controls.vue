<script setup lang="ts">
import HintIcon from '@/components/common/hint-icon.vue';
import PickTransactionDialog from '@/components/dialogs/pick-transaction-dialog.vue';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import DateField from '@/components/fields/date-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import TextareaField from '@/components/fields/textarea-field.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { Separator } from '@/components/lib/ui/separator';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import type { AccountModel, TRANSACTION_TYPES, TransactionModel, UserCurrencyModel } from '@bt/shared/types';
import { X } from '@lucide/vue';

defineProps<{
  linkedTransaction: TransactionModel | null;
  pickerTransactionType: TRANSACTION_TYPES;
  accounts: AccountModel[];
  accountLabel: string;
  sortedCurrencies: UserCurrencyModel[];
  currencyLabel: (currency: UserCurrencyModel) => string;
  showCurrencySelection: boolean;
  disabled?: boolean;
  amountDisabled?: boolean;
  getFieldError: (field: 'selectedAccount' | 'selectedCurrency' | 'amount') => string;
}>();

const selectedAccount = defineModel<AccountModel | null>('selectedAccount', { required: true });
const selectedCurrency = defineModel<UserCurrencyModel | null>('selectedCurrency', { required: true });
const amount = defineModel<number | null>('amount', { required: true });
const date = defineModel<Date>('date', { required: true });
const description = defineModel<string>('description', { required: true });
const linkedCashAlreadyReflected = defineModel<boolean>('linkedCashAlreadyReflected', { required: true });
const isPickerOpen = defineModel<boolean>('pickerOpen', { required: true });

const emit = defineEmits<{
  blur: [field: 'amount' | 'date'];
  clearLinked: [];
  picked: [tx: TransactionModel];
  pickerClosed: [];
}>();
</script>

<template>
  <!-- Linked transaction display -->
  <Transition name="lajur-flow-row" mode="out-in">
    <div v-if="linkedTransaction" class="lajur-flow-row">
      <div class="grid gap-4">
        <div class="flex items-center gap-2">
          <div class="min-w-0 flex-1">
            <TransactionRecord :tx="linkedTransaction" :as-button="false" />
          </div>
          <UiButton type="button" variant="ghost" size="icon" class="size-8 shrink-0" @click="emit('clearLinked')">
            <X :size="16" />
          </UiButton>
        </div>

        <div class="flex items-center gap-2">
          <label class="flex cursor-pointer items-center gap-3">
            <Checkbox v-model="linkedCashAlreadyReflected" :disabled="disabled" />
            <span class="text-sm leading-none font-medium">
              {{ $t('dialogs.manageTransaction.form.portfolioCashAlreadyReflectedLabel') }}
            </span>
          </label>
          <HintIcon :content="$t('dialogs.manageTransaction.form.portfolioCashAlreadyReflectedHint')" />
        </div>
      </div>
    </div>
    <div v-else class="lajur-flow-row">
      <div class="grid gap-4">
        <AccountSelectField
          v-model="selectedAccount"
          :label="accountLabel"
          :accounts="accounts"
          :placeholder="$t('forms.directCashTransaction.accountPlaceholder')"
          :disabled="disabled"
          :error-message="getFieldError('selectedAccount')"
        />

        <SelectField
          v-if="showCurrencySelection"
          v-model="selectedCurrency"
          :label="$t('forms.directCashTransaction.currencyLabel')"
          :values="sortedCurrencies"
          value-key="currencyCode"
          :label-key="currencyLabel"
          :placeholder="$t('forms.directCashTransaction.currencyPlaceholder')"
          :disabled="disabled"
          :error-message="getFieldError('selectedCurrency')"
        />

        <FormattedAmountField
          v-model="amount"
          :currency-code="selectedCurrency?.currencyCode ?? selectedAccount?.currencyCode"
          :label="$t('forms.directCashTransaction.amountLabel')"
          placeholder="0"
          :disabled="amountDisabled"
          :error-message="getFieldError('amount')"
          @blur="emit('blur', 'amount')"
        />

        <DateField
          v-model="date"
          :label="$t('forms.directCashTransaction.dateLabel')"
          :disabled="disabled"
          @blur="emit('blur', 'date')"
        />

        <TextareaField
          :rows="1"
          :max-rows="3"
          v-model="description"
          :label="$t('forms.directCashTransaction.descriptionLabel')"
          :placeholder="$t('forms.directCashTransaction.descriptionPlaceholder')"
          :disabled="disabled"
        />

        <!-- "or" separator -->
        <div class="relative flex items-center py-2">
          <Separator class="flex-1" />
          <span class="text-muted-foreground bg-dialog px-4 text-sm">
            {{ $t('forms.directCashTransaction.orSeparator') }}
          </span>
          <Separator class="flex-1" />
        </div>

        <!-- Link existing transaction button -->
        <UiButton type="button" variant="default" class="w-full" :disabled="disabled" @click="isPickerOpen = true">
          {{ $t('forms.directCashTransaction.linkExistingTransaction') }}
        </UiButton>
      </div>
    </div>
  </Transition>

  <PickTransactionDialog
    v-model:open="isPickerOpen"
    :transaction-type="pickerTransactionType"
    @select="emit('picked', $event)"
    @closed="emit('pickerClosed')"
  />
</template>
