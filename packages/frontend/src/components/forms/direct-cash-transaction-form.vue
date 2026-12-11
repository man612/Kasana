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
import { PillTabs } from '@/components/lib/ui/pill-tabs';
import { Separator } from '@/components/lib/ui/separator';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import { usePortfolioCurrencySorting } from '@/composable/data-queries/use-portfolio-currency-sorting';
import { useFormValidation } from '@/composable/form-validator';
import { useAccountDropdownPrefs } from '@/composable/use-account-dropdown-prefs';
import { useAccountsStore } from '@/stores/accounts';
import { useCurrenciesStore } from '@/stores/currencies';
import type { PortfolioModel } from '@bt/shared/types';
import { ArrowDownIcon, ArrowUpIcon, X } from '@lucide/vue';
import { minValue, required } from '@vuelidate/validators';
import { storeToRefs } from 'pinia';
import { computed, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import DirectCashConfirmation from './direct-cash-confirmation.vue';
import { useDirectCashLinkedTransaction } from './direct-cash-linked-transaction';
import {
  type DirectCashDraft,
  type DirectCashMethod,
  type DirectCashOperation,
  type TransferCashDraft,
  useDirectCashSubmission,
} from './direct-cash-submission';

interface Emit {
  (e: 'success'): void;
  (e: 'cancel'): void;
}

const props = defineProps<{
  formId?: string;
  portfolioId: string;
  portfolio: PortfolioModel;
  disabled?: boolean;
}>();

const emit = defineEmits<Emit>();

const { t } = useI18n();
const accountsStore = useAccountsStore();
// Loan accounts excluded – money only flows INTO a loan (transfer_to_loan), so they can't be a transfer source.
const { txTargetableSourceAccountsActiveFirst: txTargetableAccountsActiveFirst, accountsRecord } =
  storeToRefs(accountsStore);
const { baseCurrency, currencies } = storeToRefs(useCurrenciesStore());
const { balancesByCurrency, sortedCurrencies, currencyLabel } = usePortfolioCurrencySorting(
  computed(() => props.portfolioId),
);
const { resolveDefaultAccount } = useAccountDropdownPrefs();

const defaultTransferAccount = () =>
  resolveDefaultAccount({ accounts: txTargetableAccountsActiveFirst.value, fallbackToFirst: false });

// Tab state
const operationType = ref<DirectCashOperation>('deposit');
const methodType = ref<DirectCashMethod>('direct');

const outerItems = computed(() => [
  {
    value: 'deposit',
    label: t('forms.directCashTransaction.operationTypes.deposit'),
    icon: ArrowDownIcon,
  },
  {
    value: 'withdrawal',
    label: t('forms.directCashTransaction.operationTypes.withdrawal'),
    icon: ArrowUpIcon,
  },
]);

const innerItems = computed(() => [
  {
    value: 'direct',
    label: t('forms.directCashTransaction.methodTypes.direct'),
  },
  {
    value: 'transfer',
    label: t('forms.directCashTransaction.methodTypes.transfer'),
  },
]);

// Direct mode form
const directForm = reactive<DirectCashDraft>({
  amount: '',
  selectedCurrency: null,
  date: new Date(),
  description: '',
  isAdjustment: false,
});

const hasForeignCash = computed(() => [...balancesByCurrency.value.keys()].some((code) => code !== 'IDR'));
const rupiah = computed(() => currencies.value?.find(({ currencyCode }) => currencyCode === 'IDR') ?? null);
const showCurrencySelection = computed(
  () => hasForeignCash.value || baseCurrency.value?.currencyCode !== 'IDR' || !rupiah.value,
);

watch(
  rupiah,
  (currency) => {
    directForm.selectedCurrency ??= currency;
  },
  { immediate: true },
);

const directAmountValue = computed({
  get: () => (directForm.amount === '' ? null : Number(directForm.amount)),
  set: (value: number | null) => {
    directForm.amount = value == null ? '' : String(value);
  },
});

// Transfer mode form
const transferForm = reactive<TransferCashDraft>({
  selectedAccount: defaultTransferAccount(),
  amount: '',
  selectedCurrency: null,
  date: new Date(),
  description: '',
});

const transferAmountValue = computed({
  get: () => (transferForm.amount === '' ? null : Number(transferForm.amount)),
  set: (value: number | null) => {
    transferForm.amount = value == null ? '' : String(value);
  },
});

const {
  linkedTransaction,
  linkedCashAlreadyReflected,
  isPickerOpen,
  isLinkMode,
  clearLinkedTransaction,
  setPendingLinkedTransaction,
  acceptPickedTransaction,
  pickerTransactionType,
} = useDirectCashLinkedTransaction(operationType);

// Show currency selector only for withdrawal+transfer (user picks currency from portfolio)
const showTransferCurrency = computed(() => operationType.value === 'withdrawal' && methodType.value === 'transfer');

// Watchers for resetting state on tab changes
watch(operationType, () => {
  methodType.value = 'direct';
  clearLinkedTransaction();
  resetDirectForm();
  resetTransferForm();
});

watch(methodType, () => {
  clearLinkedTransaction();
  if (methodType.value === 'direct') {
    resetDirectForm();
  } else {
    resetTransferForm();
  }
});

// Auto-set currency from selected account for deposit+transfer
watch(
  () => transferForm.selectedAccount,
  (account) => {
    if (operationType.value === 'deposit' && account?.currencyCode) {
      transferForm.selectedCurrency = currencies.value?.find((c) => c.currencyCode === account.currencyCode) || null;
    }
  },
);

// Validation for direct form
const directValidationRules = computed(() => ({
  amount: { required, minValue: minValue(0.01) },
  selectedCurrency: { required },
  date: { required },
}));

const {
  isFormValid: isDirectFormValid,
  getFieldErrorMessage: getDirectFieldError,
  touchField: touchDirectField,
  resetValidation: resetDirectValidation,
} = useFormValidation(
  { directForm },
  { directForm: directValidationRules },
  {},
  {
    customValidationMessages: {
      required: t('forms.directCashTransaction.validation.required'),
      minValue: t('forms.directCashTransaction.validation.minValue'),
    },
  },
);

// Validation for transfer form
const transferValidationRules = computed(() => ({
  selectedAccount: { required },
  amount: { required, minValue: minValue(0.01) },
  ...(showTransferCurrency.value ? { selectedCurrency: { required } } : {}),
}));

const {
  isFormValid: isTransferFormValid,
  getFieldErrorMessage: getTransferFieldError,
  touchField: touchTransferField,
  resetValidation: resetTransferValidation,
} = useFormValidation(
  { transferForm },
  { transferForm: transferValidationRules },
  {},
  {
    customValidationMessages: {
      required: t('forms.directCashTransaction.validation.required'),
      minValue: t('forms.directCashTransaction.validation.minValue'),
    },
  },
);

const resetDirectForm = () => {
  directForm.amount = '';
  directForm.selectedCurrency = rupiah.value;
  directForm.date = new Date();
  directForm.description = '';
  directForm.isAdjustment = false;
  resetDirectValidation();
};

const resetTransferForm = () => {
  transferForm.selectedAccount = defaultTransferAccount();
  transferForm.amount = '';
  transferForm.selectedCurrency = rupiah.value;
  transferForm.date = new Date();
  transferForm.description = '';
  resetTransferValidation();
};

const { showConfirmDialog, confirmDialogData, isAnyMutationPending, isSubmitDisabled, onSubmit, confirmTransfer } =
  useDirectCashSubmission({
    props,
    operationType,
    methodType,
    directForm,
    transferForm,
    linkedTransaction,
    linkedCashAlreadyReflected,
    isLinkMode,
    showTransferCurrency,
    touchDirectField,
    touchTransferField,
    isDirectFormValid,
    isTransferFormValid,
    resetDirectForm,
    resetTransferForm,
    getLinkedAccountName: (accountId) => accountsRecord.value[accountId]?.name,
    refetchAccounts: () => accountsStore.refetchAccounts(),
    onSuccess: () => emit('success'),
  });

const accountLabel = computed(() =>
  operationType.value === 'deposit'
    ? t('forms.directCashTransaction.fromAccountLabel')
    : t('forms.directCashTransaction.toAccountLabel'),
);
defineExpose({ isSubmitDisabled: isSubmitDisabled, isSubmitting: isAnyMutationPending });
</script>

<template>
  <div class="grid w-full max-w-150 gap-6">
    <!-- Outer tabs: Deposit / Withdrawal -->
    <PillTabs
      full-width
      v-model="operationType"
      :items="outerItems"
      :disabled="isAnyMutationPending || disabled"
      size="lg"
    />

    <!-- Inner tabs: Direct / Transfer -->
    <PillTabs full-width v-model="methodType" :items="innerItems" :disabled="isAnyMutationPending || disabled" />

    <form :id="formId" class="grid gap-6" @submit.prevent="onSubmit">
      <!-- ─── Direct mode ─── -->
      <template v-if="methodType === 'direct'">
        <SelectField
          v-if="showCurrencySelection"
          v-model="directForm.selectedCurrency"
          :label="$t('forms.directCashTransaction.currencyLabel')"
          :values="sortedCurrencies"
          value-key="currencyCode"
          :label-key="currencyLabel"
          :placeholder="$t('forms.directCashTransaction.currencyPlaceholder')"
          :disabled="isAnyMutationPending || disabled"
          :error-message="getDirectFieldError('directForm.selectedCurrency')"
        />

        <FormattedAmountField
          v-model="directAmountValue"
          :currency-code="directForm.selectedCurrency?.currencyCode"
          :label="$t('forms.directCashTransaction.amountLabel')"
          placeholder="0"
          :disabled="isAnyMutationPending || disabled || !directForm.selectedCurrency"
          :error-message="getDirectFieldError('directForm.amount')"
          @blur="touchDirectField('directForm.amount')"
        />

        <DateField
          v-model="directForm.date"
          :label="$t('forms.directCashTransaction.dateLabel')"
          :disabled="isAnyMutationPending || disabled"
          :error-message="getDirectFieldError('directForm.date')"
          @blur="touchDirectField('directForm.date')"
        />

        <TextareaField
          :rows="1"
          :max-rows="3"
          v-model="directForm.description"
          :label="$t('forms.directCashTransaction.descriptionLabel')"
          :placeholder="$t('forms.directCashTransaction.descriptionPlaceholder')"
          :disabled="isAnyMutationPending || disabled"
        />

        <label class="flex cursor-pointer items-start gap-3">
          <Checkbox
            v-model="directForm.isAdjustment"
            :disabled="isAnyMutationPending || disabled"
            class="mt-0.5 shrink-0"
          />
          <span class="grid gap-1">
            <span class="text-sm leading-none font-medium">
              {{ $t('forms.directCashTransaction.adjustmentLabel') }}
            </span>
            <span class="text-muted-foreground text-xs">
              {{ $t('forms.directCashTransaction.adjustmentHint') }}
            </span>
          </span>
        </label>
      </template>

      <!-- ─── Transfer mode ─── -->
      <template v-else>
        <!-- Linked transaction display -->
        <Transition name="lajur-flow-row" mode="out-in">
          <div v-if="isLinkMode" class="lajur-flow-row">
            <div class="grid gap-4">
              <div class="flex items-center gap-2">
                <div class="min-w-0 flex-1">
                  <TransactionRecord :tx="linkedTransaction!" :as-button="false" />
                </div>
                <UiButton
                  type="button"
                  variant="ghost"
                  size="icon"
                  class="size-8 shrink-0"
                  @click="clearLinkedTransaction"
                >
                  <X :size="16" />
                </UiButton>
              </div>

              <div class="flex items-center gap-2">
                <label class="flex cursor-pointer items-center gap-3">
                  <Checkbox v-model="linkedCashAlreadyReflected" :disabled="isAnyMutationPending || disabled" />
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
                v-model="transferForm.selectedAccount"
                :label="accountLabel"
                :accounts="txTargetableAccountsActiveFirst"
                :placeholder="$t('forms.directCashTransaction.accountPlaceholder')"
                :disabled="isAnyMutationPending || disabled"
                :error-message="getTransferFieldError('transferForm.selectedAccount')"
              />

              <SelectField
                v-if="showTransferCurrency && showCurrencySelection"
                v-model="transferForm.selectedCurrency"
                :label="$t('forms.directCashTransaction.currencyLabel')"
                :values="sortedCurrencies"
                value-key="currencyCode"
                :label-key="currencyLabel"
                :placeholder="$t('forms.directCashTransaction.currencyPlaceholder')"
                :disabled="isAnyMutationPending || disabled"
                :error-message="getTransferFieldError('transferForm.selectedCurrency')"
              />

              <FormattedAmountField
                v-model="transferAmountValue"
                :currency-code="
                  transferForm.selectedCurrency?.currencyCode ?? transferForm.selectedAccount?.currencyCode
                "
                :label="$t('forms.directCashTransaction.amountLabel')"
                placeholder="0"
                :disabled="
                  isAnyMutationPending ||
                  disabled ||
                  !transferForm.selectedAccount ||
                  (showTransferCurrency && !transferForm.selectedCurrency)
                "
                :error-message="getTransferFieldError('transferForm.amount')"
                @blur="touchTransferField('transferForm.amount')"
              />

              <DateField
                v-model="transferForm.date"
                :label="$t('forms.directCashTransaction.dateLabel')"
                :disabled="isAnyMutationPending || disabled"
                @blur="touchTransferField('transferForm.date')"
              />

              <TextareaField
                :rows="1"
                :max-rows="3"
                v-model="transferForm.description"
                :label="$t('forms.directCashTransaction.descriptionLabel')"
                :placeholder="$t('forms.directCashTransaction.descriptionPlaceholder')"
                :disabled="isAnyMutationPending || disabled"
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
              <UiButton
                type="button"
                variant="default"
                class="w-full"
                :disabled="isAnyMutationPending || disabled"
                @click="isPickerOpen = true"
              >
                {{ $t('forms.directCashTransaction.linkExistingTransaction') }}
              </UiButton>
            </div>
          </div>
        </Transition>

        <PickTransactionDialog
          v-model:open="isPickerOpen"
          :transaction-type="pickerTransactionType"
          @select="setPendingLinkedTransaction"
          @closed="acceptPickedTransaction"
        />
      </template>
    </form>

    <!-- Confirmation dialog for transfer mode -->
    <DirectCashConfirmation v-model:open="showConfirmDialog" :details="confirmDialogData" @confirm="confirmTransfer" />
  </div>
</template>
