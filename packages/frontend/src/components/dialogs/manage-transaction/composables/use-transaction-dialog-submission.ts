import type { TransactionModel } from '@bt/shared/types';
import { type Ref, ref } from 'vue';

import type { TransactionPrefill, UI_FORM_STRUCT } from '../types';
import { formToCreateMorePrefill } from '../utils/form-to-create-more-prefill';
import { isPaymentLegIncomplete } from '../utils/payment-legs';
import { type SubmitTransactionParams, useSubmitTransaction } from './use-submit-transaction';
import type { useTransactionValidation } from './use-transaction-validation';

export function useTransactionDialogSubmission({
  form,
  isLoading,
  isSubmitBlocked,
  touchField,
  isFormValid,
  showPaymentLegErrors,
  isRefundSharesOverAssigned,
  isCreateMoreAvailable,
  shouldCreateMoreByDefault,
  usesLiveTransactionTime,
  isFormCreation,
  readSubmitContext,
  onCreated,
  onCommitted,
  notifyCreated,
  onKeepOpen,
  closeModal,
}: {
  form: Ref<UI_FORM_STRUCT>;
  isLoading: () => boolean;
  isSubmitBlocked: () => boolean;
  touchField: ReturnType<typeof useTransactionValidation>['touchField'];
  isFormValid: ReturnType<typeof useTransactionValidation>['isFormValid'];
  showPaymentLegErrors: () => void;
  isRefundSharesOverAssigned: () => boolean;
  isCreateMoreAvailable: () => boolean;
  shouldCreateMoreByDefault: () => boolean;
  usesLiveTransactionTime: () => boolean;
  isFormCreation: () => boolean;
  readSubmitContext: () => Omit<SubmitTransactionParams, 'form' | 'isFormCreation'>;
  onCreated: (result: { transaction: TransactionModel | undefined; attachmentsFailed: boolean }) => void;
  onCommitted: () => void;
  notifyCreated: () => void;
  onKeepOpen: (payload: { prefill: TransactionPrefill }) => void;
  closeModal: () => void;
}) {
  let shouldKeepOpen = false;
  let isHandedOffToNextEntry = false;
  const hasPersisted = ref(false);
  const closeAfterCommit = () => {
    hasPersisted.value = true;
    onCommitted();
    closeModal();
  };

  const submitMutation = useSubmitTransaction({
    onSuccess: ({ created, attachmentsFailed }) => {
      hasPersisted.value = true;
      // Emitted for every creation submit: only a plain creation answers with the new row, and a
      // listener that prefilled the form needs to know when it did not get one.
      if (isFormCreation()) onCreated({ transaction: created, attachmentsFailed: Boolean(attachmentsFailed) });
      onCommitted();
      if (shouldKeepOpen) {
        notifyCreated();
        isHandedOffToNextEntry = true;
        onKeepOpen({ prefill: formToCreateMorePrefill({ form: form.value, now: new Date() }) });
        return;
      }
      closeModal();
    },
  });
  const submit = ({ keepOpen = false }: { keepOpen?: boolean } = {}) => {
    if (isLoading() || hasPersisted.value || isSubmitBlocked()) return;
    touchField('form.amount');
    touchField('form.targetAmount');
    touchField('form.time');
    touchField('form.category');
    touchField('form.paymentType');
    touchField('form.note');
    touchField('form.externalUrl');
    touchField('form.externalReference');

    if (!isFormValid('form')) return;
    if (
      form.value.paymentLegs?.some((leg) =>
        isPaymentLegIncomplete({
          leg,
          mainCurrencyCode: form.value.account?.currencyCode,
        }),
      )
    ) {
      showPaymentLegErrors();
      return;
    }
    if (isRefundSharesOverAssigned()) return;

    shouldKeepOpen = isCreateMoreAvailable() && (keepOpen || shouldCreateMoreByDefault());
    submitMutation.mutate({
      form: usesLiveTransactionTime() ? { ...form.value, time: new Date() } : form.value,
      isFormCreation: isFormCreation(),
      ...readSubmitContext(),
    });
  };
  return {
    hasPersisted,
    submitMutation,
    submit,
    closeAfterCommit,
    handOffToNextEntry: () => {
      isHandedOffToNextEntry = true;
    },
    hasHandedOffToNextEntry: () => isHandedOffToNextEntry,
  };
}
