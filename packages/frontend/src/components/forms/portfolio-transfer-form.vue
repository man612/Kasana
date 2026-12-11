<script setup lang="ts">
import PickTransactionDialog from '@/components/dialogs/pick-transaction-dialog.vue';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import DateField from '@/components/fields/date-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import TextareaField from '@/components/fields/textarea-field.vue';
import * as AlertDialog from '@/components/lib/ui/alert-dialog';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import {
  type TransferContext,
  type TransferType,
  useAccountToPortfolioTransfer,
  useCreatePortfolioTransfer,
  useLinkTransactionToPortfolio,
  usePortfolioToAccountTransfer,
} from '@/composable/data-queries/portfolio-transfers';
import { usePortfolioCurrencySorting } from '@/composable/data-queries/use-portfolio-currency-sorting';
import { usePortfolios } from '@/composable/data-queries/portfolios';
import { useFormValidation } from '@/composable/form-validator';
import { useAccountsStore } from '@/stores/accounts';
import { useCurrenciesStore } from '@/stores/currencies';
import { AccountModel, PortfolioModel, TRANSACTION_TYPES, TransactionModel } from '@bt/shared/types';
import { X } from '@lucide/vue';
import { minValue, required } from '@vuelidate/validators';
import { storeToRefs } from 'pinia';
import { computed, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { type PortfolioTransferDraft, usePortfolioTransferDestinations } from './portfolio-transfer-destinations';
import {
  type PortfolioTransferConfirmationDetails,
  buildPortfolioTransferPreview,
  buildPortfolioTransferRequest,
} from './portfolio-transfer-intent';

interface Emit {
  (e: 'success'): void;
  (e: 'cancel'): void;
}

const props = defineProps<{
  /** Transfer context - determines which page this form is used on */
  context: TransferContext;
  /** Initial source portfolio (when context is 'portfolio') */
  initialPortfolio?: PortfolioModel;
  /** Initial source account (when context is 'account') */
  initialAccount?: AccountModel;
  /** Disable the form inputs */
  disabled?: boolean;
  formId?: string;
  showSubmitButton?: boolean;
}>();

const emit = defineEmits<Emit>();

const { t } = useI18n();
const { addNotification } = useNotificationCenter();
const accountsStore = useAccountsStore();
// Loan accounts excluded – money only flows INTO a loan (transfer_to_loan), so they can't be a transfer source.
const { txTargetableSourceAccountsActiveFirst: txTargetableAccountsActiveFirst, accountsRecord } =
  storeToRefs(useAccountsStore());
const { baseCurrency, currencies } = storeToRefs(useCurrenciesStore());
const { data: portfolios } = usePortfolios();

const createTransferMutation = useCreatePortfolioTransfer();
const accountToPortfolioMutation = useAccountToPortfolioTransfer();
const portfolioToAccountMutation = usePortfolioToAccountTransfer();
const linkToPortfolioMutation = useLinkTransactionToPortfolio();

// Form state — defined before balance logic so balance computeds can reference it
const form = reactive<PortfolioTransferDraft>({
  fromPortfolio: props.context === 'portfolio' ? props.initialPortfolio || null : null,
  toPortfolio: null,
  fromAccount: props.context === 'account' ? props.initialAccount || null : null,
  toAccount: null,
  transferTypeOption: null,
  amount: '',
  selectedCurrency: null,
  date: new Date(),
  description: '',
});

// Portfolio balance data for currency sorting
const sourcePortfolioId = computed(() => form.fromPortfolio?.id ?? '');
const { balancesByCurrency, sortedCurrencies, currencyLabel } = usePortfolioCurrencySorting(sourcePortfolioId);

// Computed values for easier access
const transferType = computed(() => form.transferTypeOption?.value || 'portfolio-to-portfolio');

// Link existing transaction state
const linkedTransaction = ref<TransactionModel | null>(null);
const isPickerOpen = ref(false);
const isLinkExistingTx = computed(() => !!linkedTransaction.value);

const supportsLinking = computed(
  () => transferType.value === 'portfolio-to-account' || transferType.value === 'account-to-portfolio',
);

const pickerTransactionType = computed(() => {
  if (transferType.value === 'portfolio-to-account') return TRANSACTION_TYPES.income;
  if (transferType.value === 'account-to-portfolio') return TRANSACTION_TYPES.expense;
  return undefined;
});

// Transfer type options based on context
const transferTypeOptions = computed(() => {
  if (props.context === 'portfolio') {
    return [
      {
        value: 'portfolio-to-portfolio' as TransferType,
        label: t('forms.portfolioTransfer.transferTypes.portfolioToPortfolio'),
      },
      {
        value: 'portfolio-to-account' as TransferType,
        label: t('forms.portfolioTransfer.transferTypes.portfolioToAccount'),
      },
    ];
  } else {
    return [
      {
        value: 'account-to-portfolio' as TransferType,
        label: t('forms.portfolioTransfer.transferTypes.accountToPortfolio'),
      },
    ];
  }
});

// Initialize default transfer type
watch(
  () => props.context,
  (context) => {
    if (!form.transferTypeOption) {
      const defaultType: TransferType = context === 'portfolio' ? 'portfolio-to-portfolio' : 'account-to-portfolio';
      form.transferTypeOption = transferTypeOptions.value.find((opt) => opt.value === defaultType) || null;
    }
  },
  { immediate: true },
);

// Confirmation dialog state
const showConfirmDialog = ref(false);
const confirmDialogData = ref<PortfolioTransferConfirmationDetails | null>(null);

const {
  availableFromPortfolios,
  availableToPortfolios,
  availableFromAccounts,
  availableToAccounts,
  showFromPortfolio,
  showToPortfolio,
  showFromAccount,
  showToAccount,
} = usePortfolioTransferDestinations({
  getContext: () => props.context,
  transferType,
  form,
  portfolios,
  txTargetableAccountsActiveFirst,
});

// Dynamic labels based on context
const amountCurrencyCode = computed(
  () => form.selectedCurrency?.currency?.code ?? form.fromAccount?.currencyCode ?? undefined,
);
const amountLabel = computed(() => {
  return amountCurrencyCode.value
    ? t('forms.portfolioTransfer.amountLabelWithCurrency', {
        currency: amountCurrencyCode.value === 'IDR' ? 'Rp' : amountCurrencyCode.value,
      })
    : t('forms.portfolioTransfer.amountLabel');
});
const amountModel = computed<number | null>({
  get: () => (form.amount === '' ? null : Number(form.amount)),
  set: (value) => {
    form.amount = value === null ? '' : String(value);
  },
});

// Form validation
const validationRules = computed(() => ({
  amount: {
    required,
    minValue: minValue(0.01),
  },
  selectedCurrency: {
    required,
  },
  date: {
    required,
  },
  transferTypeOption: {
    required,
  },
}));

const { isFormValid, getFieldErrorMessage, touchField, resetValidation } = useFormValidation(
  { form },
  { form: validationRules },
  {},
  {
    customValidationMessages: {
      required: t('forms.portfolioTransfer.validation.required'),
      minValue: t('forms.portfolioTransfer.validation.minValue'),
    },
  },
);

const showCurrencySelection = computed(
  () =>
    baseCurrency.value?.currencyCode !== 'IDR' ||
    [...balancesByCurrency.value.keys()].some((code) => code !== 'IDR') ||
    !currencies.value?.some(({ currencyCode }) => currencyCode === 'IDR'),
);

// A linked account always sets its native currency. For an existing portfolio,
// prefer IDR if present, otherwise use its recorded currency before falling
// back to the user's base currency for an empty portfolio.
watch(
  [
    sourcePortfolioId,
    () => form.fromAccount?.currencyCode,
    () => transferType.value,
    currencies,
    balancesByCurrency,
    baseCurrency,
  ],
  () => {
    const sourceCurrencyCode =
      form.fromAccount?.currencyCode ??
      (balancesByCurrency.value.has('IDR') ? 'IDR' : balancesByCurrency.value.keys().next().value) ??
      baseCurrency.value?.currencyCode;
    form.selectedCurrency = currencies.value?.find((currency) => currency.currencyCode === sourceCurrencyCode) ?? null;
  },
  { immediate: true },
);

// Update transfer type based on selections
watch([() => form.fromPortfolio, () => form.toPortfolio, () => form.fromAccount, () => form.toAccount], () => {
  let newType: TransferType;
  if (form.fromPortfolio && form.toPortfolio) {
    newType = 'portfolio-to-portfolio';
  } else if (form.fromPortfolio && form.toAccount) {
    newType = 'portfolio-to-account';
  } else if (form.fromAccount && form.toPortfolio) {
    newType = 'account-to-portfolio';
  } else {
    return;
  }
  form.transferTypeOption = transferTypeOptions.value.find((opt) => opt.value === newType) || null;
});

// Clear conflicting selections when transfer type changes
watch(
  () => transferType.value,
  (newType) => {
    if (newType === 'portfolio-to-portfolio') {
      form.fromAccount = null;
      form.toAccount = null;
      linkedTransaction.value = null;
    } else if (newType === 'portfolio-to-account') {
      form.toPortfolio = null;
      form.fromAccount = null;
    } else if (newType === 'account-to-portfolio') {
      form.fromPortfolio = null;
      form.toAccount = null;
    }
  },
);

const resetForm = () => {
  form.fromPortfolio = props.context === 'portfolio' ? props.initialPortfolio || null : null;
  form.toPortfolio = null;
  form.toAccount = null;
  const defaultType: TransferType = props.context === 'portfolio' ? 'portfolio-to-portfolio' : 'account-to-portfolio';
  form.transferTypeOption = transferTypeOptions.value.find((opt) => opt.value === defaultType) || null;
  form.fromAccount = props.context === 'account' ? props.initialAccount || null : null;
  form.amount = '';
  form.selectedCurrency = null;
  form.date = new Date();
  form.description = '';
  linkedTransaction.value = null;

  resetValidation();
};

const validateForm = (): boolean => {
  if (isLinkExistingTx.value) {
    touchField('form.transferTypeOption');
    if (!linkedTransaction.value) return false;
    if (!form.fromPortfolio && !form.toPortfolio) return false;
    return true;
  }

  touchField('form.transferTypeOption');
  touchField('form.amount');
  touchField('form.selectedCurrency');
  touchField('form.date');

  if (!form.fromPortfolio && !form.fromAccount) {
    return false;
  }

  if (!form.toPortfolio && !form.toAccount) {
    return false;
  }

  return isFormValid('form');
};

const onSubmit = () => {
  if (!validateForm()) return;

  confirmDialogData.value = buildPortfolioTransferPreview({
    form,
    transferType: transferType.value,
    linkedTransaction: linkedTransaction.value,
    accountName: (id) => accountsRecord.value[id]?.name,
    t,
  });
  showConfirmDialog.value = true;
};

const confirmTransfer = async () => {
  try {
    showConfirmDialog.value = false;

    const request = buildPortfolioTransferRequest({
      form,
      transferType: transferType.value,
      linkedTransaction: linkedTransaction.value,
    });
    switch (request.kind) {
      case 'linked':
        await linkToPortfolioMutation.mutateAsync(request.payload);
        break;
      case 'portfolio-to-portfolio':
        await createTransferMutation.mutateAsync(request.payload);
        break;
      case 'portfolio-to-account':
        await portfolioToAccountMutation.mutateAsync(request.payload);
        break;
      case 'account-to-portfolio':
        await accountToPortfolioMutation.mutateAsync(request.payload);
        break;
    }

    addNotification({
      text: t('forms.portfolioTransfer.notifications.success'),
      type: NotificationType.success,
    });

    resetForm();
    accountsStore.refetchAccounts();
    emit('success');
  } catch (error) {
    addNotification({
      text: error instanceof Error ? error.message : t('forms.portfolioTransfer.notifications.error'),
      type: NotificationType.error,
    });
  }
};

const isAnyMutationPending = computed(
  () =>
    createTransferMutation.isPending.value ||
    accountToPortfolioMutation.isPending.value ||
    portfolioToAccountMutation.isPending.value ||
    linkToPortfolioMutation.isPending.value,
);

const isSubmitDisabled = computed(() => {
  if (props.disabled || isAnyMutationPending.value) return true;

  if (isLinkExistingTx.value) {
    if (!linkedTransaction.value) return true;
    if (!form.fromPortfolio && !form.toPortfolio) return true;
    return false;
  }

  return (
    !form.amount ||
    !form.selectedCurrency ||
    (!form.fromPortfolio && !form.fromAccount) ||
    (!form.toPortfolio && !form.toAccount)
  );
});

defineExpose({ isSubmitting: isAnyMutationPending, isSubmitDisabled });
</script>

<template>
  <form :id="formId" class="grid w-full max-w-150 gap-4" @submit.prevent="onSubmit">
    <SelectField
      v-model="form.transferTypeOption"
      :label="$t('forms.portfolioTransfer.transferTypeLabel')"
      :values="transferTypeOptions"
      value-key="value"
      label-key="label"
      :disabled="isAnyMutationPending || disabled"
      :error-message="getFieldErrorMessage('form.transferTypeOption')"
    />

    <SelectField
      v-if="showFromPortfolio"
      v-model="form.fromPortfolio"
      :label="$t('forms.portfolioTransfer.fromPortfolioLabel')"
      :values="availableFromPortfolios"
      value-key="id"
      label-key="name"
      :placeholder="$t('forms.portfolioTransfer.fromPortfolioPlaceholder')"
      :disabled="isAnyMutationPending || disabled || props.context === 'portfolio'"
    />

    <AccountSelectField
      v-if="showFromAccount"
      v-model="form.fromAccount"
      :label="$t('forms.portfolioTransfer.fromAccountLabel')"
      :accounts="availableFromAccounts"
      :placeholder="$t('forms.portfolioTransfer.fromAccountPlaceholder')"
      :disabled="isAnyMutationPending || disabled || props.context === 'account'"
    />

    <SelectField
      v-if="showToPortfolio"
      v-model="form.toPortfolio"
      :label="$t('forms.portfolioTransfer.toPortfolioLabel')"
      :values="availableToPortfolios"
      value-key="id"
      label-key="name"
      :placeholder="
        availableToPortfolios.length
          ? $t('forms.portfolioTransfer.toPortfolioPlaceholder')
          : $t('forms.portfolioTransfer.noPortfoliosAvailable')
      "
      :disabled="isAnyMutationPending || disabled || !availableToPortfolios.length"
    />

    <AccountSelectField
      v-if="showToAccount && !isLinkExistingTx"
      v-model="form.toAccount"
      :label="$t('forms.portfolioTransfer.toAccountLabel')"
      :accounts="availableToAccounts"
      :placeholder="$t('forms.portfolioTransfer.toAccountPlaceholder')"
      :disabled="isAnyMutationPending || disabled"
    />

    <!-- Link existing transaction -->
    <template v-if="supportsLinking">
      <div v-if="!linkedTransaction">
        <UiButton
          type="button"
          variant="outline"
          class="w-full"
          :disabled="isAnyMutationPending || disabled"
          @click="isPickerOpen = true"
        >
          {{ $t('forms.portfolioTransfer.linkExistingTransaction') }}
        </UiButton>
      </div>
      <div v-else class="flex items-center gap-2">
        <div class="min-w-0 flex-1">
          <TransactionRecord :tx="linkedTransaction" :as-button="false" />
        </div>
        <UiButton type="button" variant="ghost" size="icon" class="size-8 shrink-0" @click="linkedTransaction = null">
          <X :size="16" />
        </UiButton>
      </div>
      <PickTransactionDialog
        v-model:open="isPickerOpen"
        :transaction-type="pickerTransactionType"
        @select="(tx: TransactionModel) => (linkedTransaction = tx)"
      />
    </template>

    <!-- Regular transfer fields (hidden when linking) -->
    <template v-if="!isLinkExistingTx">
      <SelectField
        v-if="transferType !== 'account-to-portfolio' && showCurrencySelection"
        v-model="form.selectedCurrency"
        :label="$t('forms.portfolioTransfer.currencyLabel')"
        :values="sortedCurrencies"
        value-key="currencyCode"
        :label-key="currencyLabel"
        :placeholder="$t('forms.portfolioTransfer.currencyPlaceholder')"
        :disabled="isAnyMutationPending || disabled"
        :error-message="getFieldErrorMessage('form.selectedCurrency')"
      />

      <FormattedAmountField
        v-model="amountModel"
        :currency-code="amountCurrencyCode"
        :label="amountLabel"
        :placeholder="$t('forms.portfolioTransfer.amountPlaceholder')"
        :disabled="isAnyMutationPending || disabled"
        :error-message="getFieldErrorMessage('form.amount')"
        @blur="touchField('form.amount')"
      />

      <DateField
        v-model="form.date"
        :label="$t('forms.portfolioTransfer.dateLabel')"
        :disabled="isAnyMutationPending || disabled"
        :error-message="getFieldErrorMessage('form.date')"
        @blur="touchField('form.date')"
      />

      <TextareaField
        :rows="1"
        :max-rows="3"
        v-model="form.description"
        :label="$t('forms.portfolioTransfer.descriptionLabel')"
        :placeholder="$t('forms.portfolioTransfer.descriptionPlaceholder')"
        :disabled="isAnyMutationPending || disabled"
      />
    </template>

    <div v-if="showSubmitButton !== false" class="flex justify-end gap-4">
      <UiButton type="button" variant="secondary" @click="emit('cancel')" :disabled="isAnyMutationPending || disabled">
        {{ $t('forms.portfolioTransfer.cancelButton') }}
      </UiButton>
      <UiButton type="submit" class="min-w-30" :disabled="isSubmitDisabled">
        {{
          isAnyMutationPending
            ? $t('forms.portfolioTransfer.submitButtonLoading')
            : $t('forms.portfolioTransfer.submitButton')
        }}
      </UiButton>
    </div>

    <AlertDialog.AlertDialog v-model:open="showConfirmDialog">
      <AlertDialog.AlertDialogContent>
        <AlertDialog.AlertDialogHeader>
          <AlertDialog.AlertDialogTitle>{{
            $t('forms.portfolioTransfer.confirmDialog.title')
          }}</AlertDialog.AlertDialogTitle>
          <AlertDialog.AlertDialogDescription>
            <i18n-t keypath="forms.portfolioTransfer.confirmDialog.description" tag="span">
              <template #amount>
                <strong>{{ confirmDialogData?.amount }}</strong>
              </template>
              <template #action>
                <span>{{ confirmDialogData?.action }}</span>
              </template>
              <template #from>
                <strong>{{ confirmDialogData?.from }}</strong>
              </template>
              <template #to>
                <strong>{{ confirmDialogData?.to }}</strong>
              </template>
            </i18n-t>
          </AlertDialog.AlertDialogDescription>
        </AlertDialog.AlertDialogHeader>
        <AlertDialog.AlertDialogFooter>
          <AlertDialog.AlertDialogCancel>{{
            $t('forms.portfolioTransfer.confirmDialog.cancelButton')
          }}</AlertDialog.AlertDialogCancel>
          <AlertDialog.AlertDialogAction variant="default" @click="confirmTransfer">
            {{ $t('forms.portfolioTransfer.confirmDialog.confirmButton') }}
          </AlertDialog.AlertDialogAction>
        </AlertDialog.AlertDialogFooter>
      </AlertDialog.AlertDialogContent>
    </AlertDialog.AlertDialog>
  </form>
</template>
