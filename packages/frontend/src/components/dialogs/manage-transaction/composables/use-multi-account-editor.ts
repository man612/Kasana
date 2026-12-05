import type { TransactionModel } from '@bt/shared/types';
import { computed, ref, watch, type Ref } from 'vue';

import type { FormPaymentLeg, UI_FORM_STRUCT } from '../types';
import { hasPaymentParts, sumMainWithCreatedLegs } from '../utils/payment-legs';

export function useMultiAccountEditor({
  form,
  transaction,
  isEditableAsManual,
}: {
  form: Ref<UI_FORM_STRUCT>;
  transaction: Readonly<Ref<TransactionModel | null | undefined>>;
  isEditableAsManual: () => boolean;
}) {
  const isMultiAccount = computed(() => form.value.paymentLegs !== undefined);
  const lastPaymentLegs = ref<FormPaymentLeg[]>([]);
  watch(
    () => form.value.paymentLegs,
    (legs) => {
      if (legs) lastPaymentLegs.value = legs;
    },
    { flush: 'sync', immediate: true },
  );
  const hasUsedMultiAccount = ref(false);
  // Do not autofocus the numeric input when a previously visible multi-account
  // editor is removed; on phones this would reopen the virtual keyboard.
  watch(
    isMultiAccount,
    (active) => {
      if (active) hasUsedMultiAccount.value = true;
    },
    { immediate: true },
  );
  const isSavedMultiAccount = computed(() => hasPaymentParts({ transaction: transaction.value }));
  const hasLinkedPaymentLegs = computed(() => Boolean(form.value.paymentLegs?.some((leg) => leg.isLinked)));
  const showLegErrors = ref(false);
  const confirmDisableMultiAccountOpen = ref(false);
  const setPaymentLegs = (legs: FormPaymentLeg[]) => {
    if (!isMultiAccount.value) return;
    form.value.paymentLegs = legs.length ? legs : undefined;
  };
  const disableMultiAccount = () => {
    // Existing bank-linked transactions retain their recorded amounts.
    if (isEditableAsManual()) {
      form.value.amount = sumMainWithCreatedLegs({
        mainAmount: form.value.amount,
        legs: form.value.paymentLegs ?? [],
        mainCurrencyCode: form.value.account?.currencyCode,
      });
    }
    form.value.paymentLegs = undefined;
    showLegErrors.value = false;
  };
  const toggleMultiAccount = () => {
    if (isMultiAccount.value) {
      if (form.value.paymentLegs?.some((leg) => leg.account || leg.amount != null || leg.isLinked)) {
        confirmDisableMultiAccountOpen.value = true;
        return;
      }
      disableMultiAccount();
    } else {
      showLegErrors.value = false;
      form.value.paymentLegs = [{ account: null, amount: null }];
    }
  };

  return {
    isMultiAccount,
    lastPaymentLegs,
    hasUsedMultiAccount,
    isSavedMultiAccount,
    hasLinkedPaymentLegs,
    showLegErrors,
    confirmDisableMultiAccountOpen,
    setPaymentLegs,
    disableMultiAccount,
    toggleMultiAccount,
  };
}
