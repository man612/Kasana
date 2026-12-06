import type { SubscriptionDetail } from '@/api/subscriptions';
import { REMIND_BEFORE_PRESETS, SUBSCRIPTION_TYPES, TRANSACTION_TYPES, type RecordId } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import { defineComponent, nextTick, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { AUTOMATION_MODES } from './automation-editor-state';
import { buildSubscription } from './subscription-fixtures';
import { useSubscriptionDetailPresentation } from './use-subscription-detail-presentation';

const detail = (overrides: Partial<SubscriptionDetail> = {}): SubscriptionDetail => ({
  ...buildSubscription(),
  periods: [],
  nextExpectedDate: null,
  tagIds: [],
  ...overrides,
});
const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup(initial?: SubscriptionDetail) {
  const subscription = ref(initial);
  const tags = ref(new Map<string, { id: string }>());
  const payeesById = ref(new Map<string, { name: string }>());
  let state!: ReturnType<typeof useSubscriptionDetailPresentation<{ id: string }, { name: string }>>;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useSubscriptionDetailPresentation({
          subscription,
          getTagById: (id) => tags.value.get(id),
          payeesById,
          t,
          formatAmountByCurrencyCode: (amount, code) => `${code} ${amount}`,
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
  return { subscription, tags, payeesById, state };
}

describe('subscription detail presentation', () => {
  it('retains missing, variable and zero amount presentation, with the existing income prefix', () => {
    const s = setup();
    expect(s.state.formattedAmount.value).toBeNull();
    s.subscription.value = detail({ expectedAmount: null });
    expect(s.state.formattedAmount.value).toBeNull();
    s.subscription.value = detail({ expectedAmount: 0, expectedCurrencyCode: 'IDR' });
    expect(s.state.formattedAmount.value).toBeNull();
    s.subscription.value = detail({
      expectedAmount: 12345.25,
      expectedCurrencyCode: 'IDR',
      transactionType: TRANSACTION_TYPES.income,
    });
    expect(s.state.formattedAmount.value).toBe('+IDR 12345.25');
    s.subscription.value.transactionType = TRANSACTION_TYPES.expense;
    expect(s.state.formattedAmount.value).toBe('IDR 12345.25');
  });

  it('retains reminder order and automation/type label mapping', () => {
    const presets = Object.values(REMIND_BEFORE_PRESETS).slice(0, 2).reverse();
    const s = setup(detail({ type: SUBSCRIPTION_TYPES.installment, remindBefore: presets, autoRecord: true }));
    expect(s.state.remindersSummary.value).toBe(
      presets.map((preset) => `planned.subscriptions.form.remindPresets.${preset}`).join(', '),
    );
    expect(s.state.automationMode.value).toBe(AUTOMATION_MODES.record);
    expect(s.state.KIND_LABEL_KEYS[SUBSCRIPTION_TYPES.installment]).toBe('planned.subscriptions.typeInstallment');
    expect(s.state.AUTOMATION_MODE_LABEL_KEYS[AUTOMATION_MODES.record]).toBe(
      'planned.subscriptions.editors.automation.modeRecordLabel',
    );
  });

  it('preserves resolved-tag order, overflow convention and late payee hydration', () => {
    const s = setup(detail({ tagIds: ['b', 'missing', 'a', 'c'] as RecordId[], payeeId: 'payee' as RecordId }));
    expect(s.state.resolvedTags.value).toEqual([]);
    expect(s.state.resolvedPayee.value).toBeNull();
    s.tags.value = new Map(['a', 'b', 'c'].map((id) => [id, { id }]));
    expect(s.state.resolvedTags.value.map((tag) => tag.id)).toEqual(['b', 'a', 'c']);
    expect(s.state.visibleTags.value.map((tag) => tag.id)).toEqual(['b']);
    expect(s.state.hiddenTagsCount.value).toBe(2);
    s.payeesById.value.set('payee', { name: 'Synthetic payee' });
    expect(s.state.resolvedPayee.value?.name).toBe('Synthetic payee');
    s.tags.value.delete('c');
    expect(s.state.visibleTags.value.map((tag) => tag.id)).toEqual(['b', 'a']);
    expect(s.state.hiddenTagsCount.value).toBe(0);
  });

  it('does not retain a failed flag across currency changes', async () => {
    const s = setup(detail({ expectedCurrencyCode: 'USD' }));
    s.state.currencyFlagFailed.value = true;
    s.subscription.value = detail({ expectedCurrencyCode: 'IDR' });
    await nextTick();
    expect(s.state.currencyFlagFailed.value).toBe(false);
  });
});
