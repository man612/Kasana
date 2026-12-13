import { isHttpUrl } from '@/common/utils/external-url';
import { isLoanOverpayment } from '@/common/utils/loan-payment';
import { useFormValidation } from '@/composable/form-validator';
import type { useFormatCurrency } from '@/composable/formatters';
import { between, helpers, maxLength, minValue, required } from '@vuelidate/validators';
import { endOfDay } from 'date-fns';
import { computed, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import type { UI_FORM_STRUCT } from '../types';
import { isPaymentLegIncomplete } from '../utils/payment-legs';

export function useTransactionValidation({
  form,
  t,
  formatAmountByCurrencyCode,
  loanOverpayMax,
  isAmountFieldDisabled,
  isTargetFieldVisible,
  isTargetAmountFieldDisabled,
  isCurrenciesDifferent,
  isLoanOverpayCheckActive,
  isPreAnchorLoanPayment,
  isTransferTx,
  isLoanDestination,
  isEditableAsManual,
  isPastDateRequired,
  showPaymentLegErrors,
  isRefundSharesOverAssigned,
}: {
  form: Ref<UI_FORM_STRUCT>;
  t: ReturnType<typeof useI18n>['t'];
  formatAmountByCurrencyCode: ReturnType<typeof useFormatCurrency>['formatAmountByCurrencyCode'];
  loanOverpayMax: Readonly<Ref<number>>;
  isAmountFieldDisabled: Readonly<Ref<boolean>>;
  isTargetFieldVisible: Readonly<Ref<boolean>>;
  isTargetAmountFieldDisabled: Readonly<Ref<boolean>>;
  isCurrenciesDifferent: Readonly<Ref<boolean>>;
  isLoanOverpayCheckActive: Readonly<Ref<boolean>>;
  isPreAnchorLoanPayment: Readonly<Ref<boolean>>;
  isTransferTx: Readonly<Ref<boolean>>;
  isLoanDestination: Readonly<Ref<boolean>>;
  isEditableAsManual: Readonly<Ref<boolean>>;
  isPastDateRequired: Readonly<Ref<boolean>>;
  showPaymentLegErrors: () => void;
  isRefundSharesOverAssigned: Readonly<Ref<boolean>>;
}) {
  const isAmountRequired = computed(() => !isAmountFieldDisabled.value);
  const isTargetAmountRequired = computed(
    () =>
      isTargetFieldVisible.value &&
      !isTargetAmountFieldDisabled.value &&
      // useTransactionTransferTransitions mirrors the missing side once both transfer accounts
      // are known and their currencies match. Do not require a second independently entered amount.
      isCurrenciesDifferent.value,
  );

  /**
   * Presence check for the amount fields. Vuelidate's `required` treats 0 as
   * empty, and a zero amount is a real transaction here — an imported Microsoft
   * Money voided cheque lands at 0 and must stay editable — so only a genuinely
   * blank field counts as missing.
   */
  const isAmountFilled = (value: unknown) => value !== null && value !== undefined && value !== '';

  // Wrap the entire structure in one computed so the rules lookup inside
  // `getFieldErrorMessage` (which uses lodash get on the original rules object)
  // resolves through `rules.value.form.amount` instead of failing on a nested
  // ComputedRef and silently dropping the error message.
  const validationRules = computed(() => {
    // Cross-currency loan payments validate targetAmount; same-currency ones validate Amount directly.
    const loanOverpayRule = helpers.withMessage(
      () =>
        t('dialogs.loanPayment.overpayError', {
          max: formatAmountByCurrencyCode(loanOverpayMax.value, form.value.toAccount?.currencyCode ?? ''),
        }),
      (value: unknown) => {
        if (value == null || value === '') return true;
        return !isLoanOverpayment({ amount: Number(value), maxPayment: loanOverpayMax.value });
      },
    );
    // A pre-anchor payment is exempt from the overpay guard on the backend (it never
    // enters the post-anchor balance sum), so mirror that and skip the rule here too.
    const overpayActive = isLoanOverpayCheckActive.value && !isPreAnchorLoanPayment.value;
    const overpayOnAmount = overpayActive && !isCurrenciesDifferent.value;
    const overpayOnTarget = overpayActive && isCurrenciesDifferent.value;

    return {
      form: {
        amount: {
          ...(isAmountRequired.value ? { required: isAmountFilled, minValue: minValue(0) } : {}),
          ...(overpayOnAmount ? { notOverpay: loanOverpayRule } : {}),
        },
        targetAmount: {
          ...(isTargetAmountRequired.value ? { required: isAmountFilled, minValue: minValue(0) } : {}),
          ...(overpayOnTarget ? { notOverpay: loanOverpayRule } : {}),
        },
        category: {
          ...(isTransferTx.value ? {} : { required }),
        },
        paymentType: {
          ...(!isTransferTx.value && !isLoanDestination.value && isEditableAsManual.value ? { required } : {}),
        },
        time: {
          ...(isPastDateRequired.value
            ? {
                notFutureDate: helpers.withMessage(
                  () => t('dialogs.manageTransaction.form.validation.futureDate'),
                  (value: unknown) => !(value instanceof Date) || value.getTime() <= endOfDay(new Date()).getTime(),
                ),
              }
            : {}),
        },
        note: {
          maxLength: maxLengthRule(1000),
        },
        externalUrl: {
          maxLength: maxLengthRule(2048),
          httpUrl: helpers.withMessage(
            () => t('dialogs.manageTransaction.form.validation.httpUrl'),
            (value: unknown) => !value || (typeof value === 'string' && isHttpUrl(value.trim())),
          ),
        },
        externalReference: {
          maxLength: maxLengthRule(255),
        },
        latitude: {
          pairedWithLongitude: locationPairRule(() => form.value.longitude),
          between: helpers.withMessage(
            () => t('dialogs.manageTransaction.form.validation.latitudeRange'),
            between(-90, 90),
          ),
        },
        longitude: {
          pairedWithLatitude: locationPairRule(() => form.value.latitude),
          between: helpers.withMessage(
            () => t('dialogs.manageTransaction.form.validation.longitudeRange'),
            between(-180, 180),
          ),
        },
      },
    };
  });

  function maxLengthRule(max: number) {
    return helpers.withMessage(() => t('dialogs.manageTransaction.form.validation.maxLength', { max }), maxLength(max));
  }

  // Latitude and longitude only make sense as a pair, so an empty one fails while its partner is filled.
  function locationPairRule(partner: () => number | null | undefined) {
    return helpers.withMessage(
      () => t('dialogs.manageTransaction.form.validation.locationPair'),
      (value: unknown) => value != null || partner() == null,
    );
  }

  const { isFormValid, getFieldErrorMessage, touchField } = useFormValidation(
    { form },
    validationRules,
    {},
    {
      customValidationMessages: {
        required: t('dialogs.manageTransaction.form.validation.required'),
        minValue: t('dialogs.manageTransaction.form.validation.minValue'),
      },
    },
  );

  const validateForSubmit = () => {
    touchField('form.amount');
    touchField('form.targetAmount');
    touchField('form.time');
    touchField('form.category');
    touchField('form.paymentType');
    touchField('form.note');
    touchField('form.externalUrl');
    touchField('form.externalReference');

    if (!isFormValid('form')) return false;
    if (
      form.value.paymentLegs?.some((leg) =>
        isPaymentLegIncomplete({
          leg,
          mainCurrencyCode: form.value.account?.currencyCode,
        }),
      )
    ) {
      showPaymentLegErrors();
      return false;
    }
    return !isRefundSharesOverAssigned.value;
  };

  const amountErrorMessage = computed(() => getFieldErrorMessage('form.amount'));
  const categoryErrorMessage = computed(() => getFieldErrorMessage('form.category'));
  const paymentTypeErrorMessage = computed(() => getFieldErrorMessage('form.paymentType'));
  const targetAmountErrorMessage = computed(() => getFieldErrorMessage('form.targetAmount'));
  const timeErrorMessage = computed(() => getFieldErrorMessage('form.time'));
  const noteErrorMessage = computed(() => getFieldErrorMessage('form.note'));
  const externalUrlErrorMessage = computed(() => getFieldErrorMessage('form.externalUrl'));
  const externalReferenceErrorMessage = computed(() => getFieldErrorMessage('form.externalReference'));
  const latitudeErrorMessage = computed(() => getFieldErrorMessage('form.latitude'));
  const longitudeErrorMessage = computed(() => getFieldErrorMessage('form.longitude'));

  return {
    validateForSubmit,
    touchField,
    amountErrorMessage,
    categoryErrorMessage,
    paymentTypeErrorMessage,
    targetAmountErrorMessage,
    timeErrorMessage,
    noteErrorMessage,
    externalUrlErrorMessage,
    externalReferenceErrorMessage,
    latitudeErrorMessage,
    longitudeErrorMessage,
  };
}
