import type { SubscriptionDetail } from '@/api/subscriptions';
import type { useFormatCurrency } from '@/composable/formatters';
import { SUBSCRIPTION_TYPES } from '@bt/shared/types';
import { computed, ref, watch, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import { AUTOMATION_MODES, type AutomationMode, deriveAutomationMode } from './automation-editor-state';
import { getTransactionTypePrefix } from './utils';

const KIND_LABEL_KEYS: Record<SUBSCRIPTION_TYPES, string> = {
  [SUBSCRIPTION_TYPES.subscription]: 'planned.subscriptions.typeSubscription',
  [SUBSCRIPTION_TYPES.bill]: 'planned.subscriptions.typeBill',
  [SUBSCRIPTION_TYPES.installment]: 'planned.subscriptions.typeInstallment',
};

const AUTOMATION_MODE_LABEL_KEYS: Record<AutomationMode, string> = {
  [AUTOMATION_MODES.match]: 'planned.subscriptions.editors.automation.modeMatchLabel',
  [AUTOMATION_MODES.record]: 'planned.subscriptions.editors.automation.modeRecordLabel',
  [AUTOMATION_MODES.manual]: 'planned.subscriptions.editors.automation.modeManualLabel',
};

export function useSubscriptionDetailPresentation<Tag, Payee>({
  subscription,
  getTagById,
  payeesById,
  t,
  formatAmountByCurrencyCode,
}: {
  subscription: Readonly<Ref<SubscriptionDetail | undefined>>;
  getTagById: (id: string) => Tag | undefined;
  payeesById: Readonly<Ref<ReadonlyMap<string, Payee>>>;
  t: ReturnType<typeof useI18n>['t'];
  formatAmountByCurrencyCode: ReturnType<typeof useFormatCurrency>['formatAmountByCurrencyCode'];
}) {
  const currencyFlagFailed = ref(false);
  watch([() => subscription.value?.id, () => subscription.value?.expectedCurrencyCode], () => {
    currencyFlagFailed.value = false;
  });
  const hasMatchingRules = computed(() => (subscription.value?.matchingRules?.rules?.length ?? 0) > 0);
  const formattedAmount = computed(() => {
    const sub = subscription.value;
    if (!sub?.expectedAmount || !sub.expectedCurrencyCode) return null;
    return `${getTransactionTypePrefix(sub.transactionType)}${formatAmountByCurrencyCode(sub.expectedAmount, sub.expectedCurrencyCode)}`;
  });
  const remindersSummary = computed(() => {
    const presets = subscription.value?.remindBefore ?? [];
    if (!presets.length) return null;
    return presets.map((preset) => t(`planned.subscriptions.form.remindPresets.${preset}`)).join(', ');
  });
  const automationMode = computed(() =>
    deriveAutomationMode({
      autoRecord: subscription.value?.autoRecord ?? false,
      rules: subscription.value?.matchingRules?.rules ?? [],
    }),
  );
  // Tag chips render from the store, so an unloaded store degrades to a plain count.
  const resolvedTags = computed(() =>
    (subscription.value?.tagIds ?? []).flatMap((id) => {
      const tag = getTagById(id);
      return tag ? [tag] : [];
    }),
  );
  const MAX_VISIBLE_TAGS = 2;
  const visibleTags = computed(() =>
    resolvedTags.value.length > MAX_VISIBLE_TAGS ? resolvedTags.value.slice(0, 1) : resolvedTags.value,
  );
  const hiddenTagsCount = computed(() => resolvedTags.value.length - visibleTags.value.length);
  const resolvedPayee = computed(() => {
    const payeeId = subscription.value?.payeeId;
    if (!payeeId) return null;
    return payeesById.value.get(payeeId) ?? null;
  });

  return {
    currencyFlagFailed,
    hasMatchingRules,
    KIND_LABEL_KEYS,
    formattedAmount,
    remindersSummary,
    automationMode,
    AUTOMATION_MODE_LABEL_KEYS,
    resolvedTags,
    visibleTags,
    hiddenTagsCount,
    resolvedPayee,
  };
}
