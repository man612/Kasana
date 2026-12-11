import { useFormValidation } from '@/composable/form-validator';
import { SUBSCRIPTION_TYPES } from '@bt/shared/types';
import { describe, expect, it, vi } from 'vitest';
import { computed, ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import { buildSubscriptionFormRules, formatInstallmentTotal } from './subscription-form-rules';

const t = ((key: string) => key) as ReturnType<typeof useI18n>['t'];

const makeForm = () => ({
  name: 'Synthetic installment',
  type: SUBSCRIPTION_TYPES.subscription,
  expectedAmount: null as number | null,
  expectedCurrencyCode: '',
  dueDate: null as Date | null,
  nextPaymentDate: null as Date | null,
  maxOccurrences: null as number | null,
});

describe('shared subscription form rules', () => {
  it.each(['dueDate', 'nextPaymentDate'] as const)('keeps rule names and validation behavior for %s', (dateField) => {
    const form = ref(makeForm());
    const rules = computed(() => {
      const { name, expectedAmount, expectedCurrencyCode, installmentDate, maxOccurrences } =
        buildSubscriptionFormRules({ t });
      return { form: { name, expectedAmount, expectedCurrencyCode, [dateField]: installmentDate, maxOccurrences } };
    });
    const validation = useFormValidation({ form }, rules);
    expect(validation.isFormValidQuiet()).toBe(false);
    expect(validation.getFieldErrorMessage('form.expectedAmount')).toBe('');
    validation.touchField('form.expectedAmount');
    expect(validation.getFieldErrorMessage('form.expectedAmount')).toBe(
      'planned.subscriptions.form.validationSubscriptionRequiresAmount',
    );
    form.value.expectedAmount = 125.25;
    expect(validation.isFormValidQuiet()).toBe(false);
    validation.touchField('form.expectedCurrencyCode');
    expect(validation.getFieldErrorMessage('form.expectedCurrencyCode')).toBe(
      'planned.subscriptions.form.validationAmountCurrency',
    );
    form.value.expectedCurrencyCode = 'IDR';
    expect(validation.isFormValidQuiet()).toBe(true);
    form.value.type = SUBSCRIPTION_TYPES.bill;
    form.value.expectedAmount = null;
    form.value.expectedCurrencyCode = '';
    expect(validation.isFormValidQuiet()).toBe(true);
    form.value.type = SUBSCRIPTION_TYPES.installment;
    expect(validation.isFormValidQuiet()).toBe(false);
    form.value[dateField === 'dueDate' ? 'nextPaymentDate' : 'dueDate'] = new Date(2026, 11, 31);
    form.value.maxOccurrences = 12;
    expect(validation.isFormValidQuiet()).toBe(false);
    form.value[dateField] = new Date(2026, 11, 31);
    expect(validation.isFormValidQuiet()).toBe(true);
    form.value.maxOccurrences = 0;
    expect(validation.isFormValidQuiet()).toBe(false);
    validation.resetValidation();
    expect(validation.getFieldErrorMessage('form.maxOccurrences')).toBe('');
  });

  it('rebuilds translated messages when the caller recomputes the rules', () => {
    const locale = ref('en');
    const translate = ((key: string) => `${locale.value}:${key}`) as typeof t;
    const rules = computed(() => buildSubscriptionFormRules({ t: translate }));
    expect(rules.value.installmentDate.requiredForInstallment.$message).toContain('en:');
    locale.value = 'id';
    expect(rules.value.installmentDate.requiredForInstallment.$message).toContain('id:');
  });

  it('delegates the unchanged installment total to the existing currency formatter', () => {
    const formatAmountByCurrencyCode = vi.fn(() => 'formatted');
    const form = { expectedAmount: 12.5, maxOccurrences: 3, expectedCurrencyCode: 'USD' };
    expect(formatInstallmentTotal({ isInstallment: true, form, formatAmountByCurrencyCode })).toBe('formatted');
    expect(formatAmountByCurrencyCode).toHaveBeenCalledExactlyOnceWith(37.5, 'USD');
    for (const patch of [{ expectedAmount: null }, { maxOccurrences: 0 }, { expectedCurrencyCode: '' }]) {
      expect(
        formatInstallmentTotal({ isInstallment: true, form: { ...form, ...patch }, formatAmountByCurrencyCode }),
      ).toBeNull();
    }
    expect(formatInstallmentTotal({ isInstallment: false, form, formatAmountByCurrencyCode })).toBeNull();
    expect(formatAmountByCurrencyCode).toHaveBeenCalledTimes(1);
  });
});
