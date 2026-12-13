import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import { useFormatCurrency } from '@/composable';
import {
  useAccountToPortfolioTransfer,
  useCreateDirectCashTransaction,
  useLinkTransactionToPortfolio,
  usePortfolioToAccountTransfer,
} from '@/composable/data-queries/portfolio-transfers';
import type { AccountModel, PortfolioModel, RecordId, TransactionModel, UserCurrencyModel } from '@bt/shared/types';
import { type Ref, computed, ref } from 'vue';
import { useI18n } from 'vue-i18n';

export type DirectCashOperation = 'deposit' | 'withdrawal';
export type DirectCashMethod = 'direct' | 'transfer';

export interface DirectCashDraft {
  amount: string;
  selectedCurrency: UserCurrencyModel | null;
  date: Date;
  description: string;
  isAdjustment: boolean;
}
export interface TransferCashDraft {
  selectedAccount: AccountModel | null;
  amount: string;
  selectedCurrency: UserCurrencyModel | null;
  date: Date;
  description: string;
}

export interface DirectCashConfirmationDetails {
  from: string;
  to: string;
  amount: string;
  action: string;
}

interface DirectCashSubmissionContext {
  props: Readonly<{ portfolioId: string; portfolio: Pick<PortfolioModel, 'name'>; disabled?: boolean }>;
  operationType: Ref<DirectCashOperation>;
  methodType: Ref<DirectCashMethod>;
  directForm: DirectCashDraft;
  transferForm: TransferCashDraft;
  linkedTransaction: Ref<TransactionModel | null>;
  linkedCashAlreadyReflected: Ref<boolean>;
  isLinkMode: Readonly<Ref<boolean>>;
  showTransferCurrency: Readonly<Ref<boolean>>;
  touchDirectField: (fieldPath: string) => void;
  touchTransferField: (fieldPath: string) => void;
  isDirectFormValid: (formPart?: string) => boolean;
  isTransferFormValid: (formPart?: string) => boolean;
  resetDirectForm: () => void;
  resetTransferForm: () => void;
  getLinkedAccountName: (accountId: RecordId) => string | undefined;
  refetchAccounts: () => unknown;
  onSuccess: () => void;
}

// Owns preparation and commits; does not own or duplicate the editable form state.
export function useDirectCashSubmission({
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
  getLinkedAccountName,
  refetchAccounts,
  onSuccess,
}: DirectCashSubmissionContext) {
  const { t } = useI18n();
  const { addNotification } = useNotificationCenter();
  const { formatAmountByCurrencyCode } = useFormatCurrency();

  const showConfirmDialog = ref(false);
  const confirmDialogData = ref<DirectCashConfirmationDetails | null>(null);

  // Mutations
  const directCashMutation = useCreateDirectCashTransaction();
  const accountToPortfolioMutation = useAccountToPortfolioTransfer();
  const portfolioToAccountMutation = usePortfolioToAccountTransfer();
  const linkToPortfolioMutation = useLinkTransactionToPortfolio();

  const prepareConfirmationData = () => {
    let fromName: string;
    let toName: string;
    let amount: string;
    let action: string;
    let accountName: string;

    if (isLinkMode.value && linkedTransaction.value) {
      const tx = linkedTransaction.value;
      amount = formatAmountByCurrencyCode(tx.amount, tx.currencyCode);
      accountName = getLinkedAccountName(tx.accountId) || t('forms.directCashTransaction.linkedTransactionLabel');
    } else {
      const currencyCode =
        transferForm.selectedCurrency?.currency?.code || transferForm.selectedAccount?.currencyCode || '';
      amount = formatAmountByCurrencyCode(Number(transferForm.amount), currencyCode);
      accountName = transferForm.selectedAccount?.name || '';
    }

    if (operationType.value === 'deposit') {
      action = t('forms.directCashTransaction.confirmDialog.actionDeposit');
      fromName = accountName;
      toName = props.portfolio.name;
    } else {
      action = t('forms.directCashTransaction.confirmDialog.actionWithdrawal');
      fromName = props.portfolio.name;
      toName = accountName;
    }

    confirmDialogData.value = { from: fromName, to: toName, amount, action };
  };

  const onSubmit = async () => {
    if (methodType.value === 'direct') {
      touchDirectField('directForm.amount');
      touchDirectField('directForm.selectedCurrency');
      touchDirectField('directForm.date');

      if (!isDirectFormValid('directForm')) return;

      // Direct mode submits immediately without confirmation
      try {
        await directCashMutation.mutateAsync({
          portfolioId: props.portfolioId,
          type: operationType.value,
          amount: String(directForm.amount),
          currencyCode: directForm.selectedCurrency!.currencyCode,
          date: directForm.date.toISOString().split('T')[0]!,
          description: directForm.description || undefined,
          isAdjustment: directForm.isAdjustment,
        });

        addNotification({
          text: t('forms.directCashTransaction.notifications.success'),
          type: NotificationType.success,
        });

        resetDirectForm();
        onSuccess();
      } catch (error) {
        addNotification({
          text: error instanceof Error ? error.message : t('forms.directCashTransaction.notifications.error'),
          type: NotificationType.error,
        });
      }
    } else {
      // Transfer mode
      if (isLinkMode.value) {
        if (!linkedTransaction.value) return;
      } else {
        touchTransferField('transferForm.selectedAccount');
        touchTransferField('transferForm.amount');
        if (showTransferCurrency.value) {
          touchTransferField('transferForm.selectedCurrency');
        }

        if (!isTransferFormValid('transferForm')) return;
      }

      prepareConfirmationData();
      showConfirmDialog.value = true;
    }
  };

  const confirmTransfer = async () => {
    try {
      showConfirmDialog.value = false;

      if (isLinkMode.value && linkedTransaction.value) {
        await linkToPortfolioMutation.mutateAsync({
          transactionId: linkedTransaction.value.id,
          portfolioId: props.portfolioId,
          affectsCash: !linkedCashAlreadyReflected.value,
        });
      } else if (operationType.value === 'deposit') {
        // Account to portfolio transfer
        await accountToPortfolioMutation.mutateAsync({
          portfolioId: props.portfolioId,
          accountId: transferForm.selectedAccount!.id,
          amount: String(transferForm.amount),
          date: transferForm.date.toISOString().split('T')[0]!,
          description: transferForm.description || undefined,
        });
      } else {
        // Portfolio to account transfer
        await portfolioToAccountMutation.mutateAsync({
          portfolioId: props.portfolioId,
          accountId: transferForm.selectedAccount!.id,
          amount: String(transferForm.amount),
          currencyCode: transferForm.selectedCurrency!.currencyCode,
          date: transferForm.date.toISOString().split('T')[0]!,
          description: transferForm.description || undefined,
        });
      }

      addNotification({
        text: t('forms.directCashTransaction.notifications.success'),
        type: NotificationType.success,
      });

      resetTransferForm();
      linkedTransaction.value = null;
      linkedCashAlreadyReflected.value = false;
      refetchAccounts();
      onSuccess();
    } catch (error) {
      addNotification({
        text: error instanceof Error ? error.message : t('forms.directCashTransaction.notifications.error'),
        type: NotificationType.error,
      });
    }
  };

  const isAnyMutationPending = computed(
    () =>
      directCashMutation.isPending.value ||
      accountToPortfolioMutation.isPending.value ||
      portfolioToAccountMutation.isPending.value ||
      linkToPortfolioMutation.isPending.value,
  );

  const isSubmitDisabled = computed(() => {
    if (props.disabled || isAnyMutationPending.value) return true;

    if (methodType.value === 'direct') {
      return !directForm.amount || !directForm.selectedCurrency;
    }

    // Transfer mode
    if (isLinkMode.value) {
      return !linkedTransaction.value;
    }

    return (
      !transferForm.selectedAccount ||
      !transferForm.amount ||
      (showTransferCurrency.value && !transferForm.selectedCurrency)
    );
  });
  return { showConfirmDialog, confirmDialogData, isAnyMutationPending, isSubmitDisabled, onSubmit, confirmTransfer };
}
