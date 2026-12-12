import { PAYMENT_TYPES } from '@bt/shared/types';
import { ACCOUNTS } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { computed, defineComponent, nextTick, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useTransactionValidation } from './use-transaction-validation';

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const form = ref<UI_FORM_STRUCT>({
    amount: 0,
    targetAmount: null,
    account: null,
    category: null,
    time: new Date(2025, 0, 1),
    paymentType: { value: PAYMENT_TYPES.cash, label: 'Cash' },
    type: FORM_TYPES.transfer,
    refundsTx: undefined,
    refundedByTxs: undefined,
    originalCurrency: null,
  });
  const isTransferTx = ref(true);
  const isCurrenciesDifferent = ref(false);
  const isLoanOverpayCheckActive = ref(false);
  const isPreAnchorLoanPayment = ref(false);
  const isPastDateRequired = ref(false);
  const isAmountFieldDisabled = ref(false);
  const loanOverpayMax = ref(100);
  const showPaymentLegErrors = vi.fn();
  const refundOverAssigned = vi.fn(() => false);
  let validation: ReturnType<typeof useTransactionValidation> | undefined;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        validation = useTransactionValidation({
          form,
          t,
          formatAmountByCurrencyCode: (amount, code) => code + ' ' + amount,
          loanOverpayMax,
          isAmountFieldDisabled,
          isTargetFieldVisible: ref(true),
          isTargetAmountFieldDisabled: ref(false),
          isCurrenciesDifferent,
          isLoanOverpayCheckActive,
          isPreAnchorLoanPayment,
          isTransferTx,
          isLoanDestination: ref(false),
          isEditableAsManual: ref(true),
          isPastDateRequired,
          showPaymentLegErrors,
          isRefundSharesOverAssigned: computed(refundOverAssigned),
        });
        return () => null;
      },
    }),
    {
      global: {
        plugins: [
          createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
        ],
      },
    },
  );
  cleanup.push(() => wrapper.unmount());
  return {
    form,
    validation: validation!,
    isTransferTx,
    isCurrenciesDifferent,
    isLoanOverpayCheckActive,
    isPreAnchorLoanPayment,
    isPastDateRequired,
    isAmountFieldDisabled,
    loanOverpayMax,
    showPaymentLegErrors,
    refundOverAssigned,
  };
}

describe('transaction validation boundary', () => {
  it('touches invalid fields, then checks payment legs before refund shares', async () => {
    const { form, validation, showPaymentLegErrors, refundOverAssigned } = setup();
    form.value.account = ACCOUNTS[2]!;
    form.value.amount = null;
    form.value.externalReference = 'x'.repeat(256);
    form.value.paymentLegs = [{ account: ACCOUNTS[0]!, amount: null }];
    await nextTick();
    expect(validation.amountErrorMessage.value).toBe('');
    expect(validation.externalReferenceErrorMessage.value).toBe('');

    expect(validation.validateForSubmit()).toBe(false);
    expect(validation.amountErrorMessage.value).not.toBe('');
    expect(validation.externalReferenceErrorMessage.value).not.toBe('');
    expect(showPaymentLegErrors).not.toHaveBeenCalled();
    expect(refundOverAssigned).not.toHaveBeenCalled();

    form.value.amount = 12_500;
    form.value.externalReference = '';
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(showPaymentLegErrors).toHaveBeenCalledOnce();
    expect(refundOverAssigned).not.toHaveBeenCalled();

    form.value.paymentLegs = undefined;
    refundOverAssigned.mockReturnValue(true);
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(refundOverAssigned).toHaveBeenCalledOnce();
    expect(showPaymentLegErrors).toHaveBeenCalledOnce();
  });

  it('accepts a zero amount, rejects a missing or negative amount, and removes the requirement when disabled', async () => {
    const { form, validation, isAmountFieldDisabled } = setup();
    expect(validation.validateForSubmit()).toBe(true);
    form.value.amount = null;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(validation.amountErrorMessage.value).not.toBe('');
    form.value.amount = -1;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    isAmountFieldDisabled.value = true;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(true);
  });

  it('requires the target amount only when currencies differ', async () => {
    const { form, validation, isCurrenciesDifferent } = setup();
    expect(validation.validateForSubmit()).toBe(true);
    isCurrenciesDifferent.value = true;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(validation.targetAmountErrorMessage.value).not.toBe('');
    form.value.targetAmount = 0;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(true);
  });

  it('moves the overpayment rule from source to target and exempts pre-anchor payments', async () => {
    const { form, validation, isLoanOverpayCheckActive, isCurrenciesDifferent, isPreAnchorLoanPayment } = setup();
    form.value.amount = 101;
    isLoanOverpayCheckActive.value = true;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(validation.amountErrorMessage.value).not.toBe('');
    isCurrenciesDifferent.value = true;
    form.value.targetAmount = 100;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(true);
    form.value.targetAmount = 101;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(validation.targetAmountErrorMessage.value).not.toBe('');
    isPreAnchorLoanPayment.value = true;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(true);
  });

  it('requires paired coordinates, enforces ranges, and rejects non-HTTP URLs', async () => {
    const { form, validation } = setup();
    form.value.latitude = 0;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    form.value.longitude = 0;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(true);
    form.value.latitude = 91;
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    form.value.latitude = -90;
    form.value.longitude = 180;
    form.value.externalUrl = 'javascript:alert(1)';
    await nextTick();
    expect(validation.validateForSubmit()).toBe(false);
    expect(validation.externalUrlErrorMessage.value).not.toBe('');
    form.value.externalUrl = ' https://example.com/receipt ';
    await nextTick();
    expect(validation.validateForSubmit()).toBe(true);
  });
});
