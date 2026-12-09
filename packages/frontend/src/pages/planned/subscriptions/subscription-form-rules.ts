import { helpers, required } from '@/js/helpers/validators';
import { SUBSCRIPTION_TYPES } from '@bt/shared/types';
import type { useI18n } from 'vue-i18n';

interface SubscriptionRuleSiblings {
  type: SUBSCRIPTION_TYPES;
  expectedAmount: number | null;
}

/** Shared rules for create and basics edit. Callers retain their own date field name and validation lifecycle. */
export function buildSubscriptionFormRules({ t }: { t: ReturnType<typeof useI18n>['t'] }) {
  return {
    name: { required },
    expectedAmount: {
      requiredForSubscription: helpers.withMessage(
        t('planned.subscriptions.form.validationSubscriptionRequiresAmount'),
        (value: number | null, siblings: SubscriptionRuleSiblings) => {
          if (siblings.type !== SUBSCRIPTION_TYPES.subscription) return true;
          return value !== null && value > 0;
        },
      ),
    },
    expectedCurrencyCode: {
      requiredWithAmount: helpers.withMessage(
        t('planned.subscriptions.form.validationAmountCurrency'),
        (value: string, siblings: SubscriptionRuleSiblings) => {
          if (siblings.expectedAmount === null || siblings.expectedAmount <= 0) return true;
          return !!value;
        },
      ),
    },
    installmentDate: {
      requiredForInstallment: helpers.withMessage(
        t('planned.subscriptions.form.validationInstallmentRequiresSchedule'),
        (value: Date | null, siblings: SubscriptionRuleSiblings) => {
          if (siblings.type !== SUBSCRIPTION_TYPES.installment) return true;
          return value != null;
        },
      ),
    },
    maxOccurrences: {
      requiredForInstallment: helpers.withMessage(
        t('planned.subscriptions.form.validationInstallmentRequiresCount'),
        (value: number | null, siblings: SubscriptionRuleSiblings) => {
          if (siblings.type !== SUBSCRIPTION_TYPES.installment) return true;
          return value != null && value > 0;
        },
      ),
    },
  };
}

export function formatInstallmentTotal({
  isInstallment,
  form,
  formatAmountByCurrencyCode,
}: {
  isInstallment: boolean;
  form: { expectedAmount: number | null; maxOccurrences: number | null; expectedCurrencyCode: string };
  formatAmountByCurrencyCode: (amount: number, currencyCode: string) => string;
}): string | null {
  if (!isInstallment) return null;
  const { expectedAmount, maxOccurrences, expectedCurrencyCode } = form;
  if (!expectedAmount || !maxOccurrences || !expectedCurrencyCode) return null;
  return formatAmountByCurrencyCode(expectedAmount * maxOccurrences, expectedCurrencyCode);
}
