import { type SubscriptionDetail, updateSubscription } from '@/api/subscriptions';
import type { LogoSelection } from '@/components/common/logo-selection';
import { type RecordId, SUBSCRIPTION_TYPES, TRANSACTION_TYPES } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import { buildSubscription } from '../subscription-fixtures';
import EditBasicsDialog from './edit-basics-dialog.vue';

const mocks = vi.hoisted(() => ({
  resetLogo: vi.fn(),
  notify: vi.fn(),
  invalidate: vi.fn(),
}));
vi.mock('@/api/subscriptions', () => ({ updateSubscription: vi.fn() }));
vi.mock('@/composable/data-queries/subscriptions', async () => {
  const { ref } = await import('vue');
  return {
    useInvalidateSubscriptionQueries: () => mocks.invalidate,
    useResetSubscriptionLogo: () => ({ isPending: ref(false), mutateAsync: mocks.resetLogo }),
  };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: mocks.notify }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: (amount: number, code: string) => `${code} ${amount}` }),
}));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: {
    name: 'SyntheticResponsiveDialog',
    props: { open: Boolean },
    emits: ['update:open', 'close-auto-focus'],
    template: '<div v-if="open"><slot /><slot name="footer" /></div>',
  },
}));
vi.mock('@/components/common/responsive-tooltip.vue', () => ({
  default: { template: '<div><slot /></div>' },
}));
vi.mock('@/components/common/logo-square-field.vue', () => ({
  default: { name: 'SyntheticLogo', props: ['modelValue'], emits: ['update:modelValue'], template: '<div />' },
}));
vi.mock('@/components/fields/date-field.vue', () => ({
  default: { name: 'SyntheticDate', props: ['modelValue'], emits: ['update:modelValue'], template: '<div />' },
}));
vi.mock('@/components/fields/select-field.vue', () => ({
  default: { name: 'SyntheticType', emits: ['update:modelValue'], template: '<div />' },
}));
vi.mock('@/components/fields/formatted-amount-field.vue', () => ({
  default: { props: ['modelValue'], emits: ['update:modelValue', 'blur'], template: '<div />' },
}));
vi.mock('@/components/fields/input-field.vue', () => ({
  default: {
    props: ['modelValue', 'label', 'type'],
    emits: ['update:modelValue', 'blur'],
    template: `<input :aria-label="label" :type="type ?? 'text'" :value="modelValue"
      @input="$emit('update:modelValue', $event.target.value)" />`,
  },
}));

const update = vi.mocked(updateSubscription);
const a = '00000000-0000-4000-8000-000000000001' as RecordId;
const b = '00000000-0000-4000-8000-000000000002' as RecordId;

function detail(overrides: Partial<SubscriptionDetail> = {}): SubscriptionDetail {
  return {
    ...buildSubscription({
      id: a,
      name: 'Synthetic recurring bill',
      expectedAmount: 92500.25,
      expectedCurrencyCode: 'IDR',
    }),
    nextExpectedDate: null,
    periods: [],
    tagIds: [],
    ...overrides,
  };
}

const disposers: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => disposers.splice(0).forEach((dispose) => dispose()));

function setup(subscription: SubscriptionDetail) {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const wrapper = mount(EditBasicsDialog, {
    props: { subscription, open: true },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', messages: { en: {} }, missingWarn: false, fallbackWarn: false }),
      ],
    },
  });
  disposers.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  const logo = () => wrapper.getComponent({ name: 'SyntheticLogo' });
  const logoSelect = (selection: LogoSelection | null) => logo().vm.$emit('update:modelValue', selection);
  const save = () => wrapper.get('form').trigger('submit');
  const rename = (name: string) =>
    wrapper.get('input[aria-label="planned.subscriptions.form.nameLabel"]').setValue(name);
  const nameField = () => wrapper.get('input[aria-label="planned.subscriptions.form.nameLabel"]').element;
  const submit = () => wrapper.get('button[type="submit"]').element;
  return { wrapper, logo, logoSelect, save, rename, nameField, submit };
}

describe('subscription Basics editor draft boundaries', () => {
  it('omits unchanged and structurally equivalent logos, while saving only the admitted Basics fields', async () => {
    const original = detail({ logoDomain: 'original.example.invalid', transactionType: TRANSACTION_TYPES.income });
    const s = setup(original);
    expect(s.submit()).toHaveProperty('disabled', true);
    s.logoSelect({ kind: 'brand', domain: 'original.example.invalid' });
    await s.save();
    expect(update).not.toHaveBeenCalled();
    expect(mocks.resetLogo).not.toHaveBeenCalled();
    expect(s.wrapper.text()).toContain('planned.subscriptions.form.transactionTypeIncome');

    await s.rename('Renamed synthetic subscription');
    update.mockResolvedValueOnce(original);
    await s.save();
    await vi.waitFor(() =>
      expect(update).toHaveBeenCalledExactlyOnceWith({
        id: a,
        payload: {
          name: 'Renamed synthetic subscription',
          type: SUBSCRIPTION_TYPES.subscription,
          expectedAmount: 92500.25,
          expectedCurrencyCode: 'IDR',
        },
      }),
    );
    expect(mocks.resetLogo).not.toHaveBeenCalled();
  });

  it('writes a replacement logo, but runs the separate reset before PATCH and keeps the captured ID on retry', async () => {
    const original = detail({ logoDomain: 'original.example.invalid' });
    const s = setup(original);
    update.mockResolvedValueOnce(original);
    s.logoSelect({ kind: 'brand', domain: 'replacement.example.invalid' });
    await s.save();
    await vi.waitFor(() =>
      expect(update).toHaveBeenCalledExactlyOnceWith({
        id: a,
        payload: {
          name: original.name,
          type: SUBSCRIPTION_TYPES.subscription,
          expectedAmount: 92500.25,
          expectedCurrencyCode: 'IDR',
          logoDomain: 'replacement.example.invalid',
        },
      }),
    );
    await vi.waitFor(() => expect(s.wrapper.emitted('update:open')).toEqual([[false]]));
    await s.wrapper.setProps({ open: false });
    await s.wrapper.setProps({ open: true });
    s.logoSelect(null);
    mocks.resetLogo.mockRejectedValueOnce(new Error('synthetic reset failure'));
    await s.save();
    await vi.waitFor(() => expect(s.wrapper.text()).toContain('planned.subscriptions.updateError'));
    expect(update).toHaveBeenCalledTimes(1);

    const reset = Promise.withResolvers<void>();
    mocks.resetLogo.mockReturnValueOnce(reset.promise);
    update.mockResolvedValueOnce(original);
    await s.save();
    await vi.waitFor(() => expect(mocks.resetLogo.mock.calls).toEqual([[{ id: a }], [{ id: a }]]));
    expect(update).toHaveBeenCalledTimes(1);

    await s.wrapper.setProps({
      open: false,
      subscription: detail({ id: b, logoInitials: 'SB', logoColor: '#000000' }),
    });
    await s.wrapper.setProps({ open: true });
    expect(s.logo().props('modelValue')).toEqual({ kind: 'monogram', initials: 'SB', color: '#000000' });
    reset.resolve();
    await vi.waitFor(() => expect(update).toHaveBeenCalledTimes(2));
    expect(update.mock.calls[1]?.[0]).toEqual({
      id: a,
      payload: {
        name: original.name,
        type: SUBSCRIPTION_TYPES.subscription,
        expectedAmount: 92500.25,
        expectedCurrencyCode: 'IDR',
      },
    });
    expect(s.wrapper.emitted('update:open')).toEqual([[false]]);
    expect(s.wrapper.text()).not.toContain('planned.subscriptions.updateError');
  });

  it('keeps dirty input during a source refresh, reseeds on reopen and preserves exact date-only installment wire values', async () => {
    const original = detail({ type: SUBSCRIPTION_TYPES.installment, dueDate: '2027-01-01', maxOccurrences: 12 });
    const s = setup(original);
    await s.rename('Draft survives');
    await s.wrapper.setProps({ subscription: detail({ ...original, name: 'Saved elsewhere' }) });
    expect(s.nameField()).toHaveProperty('value', 'Draft survives');
    expect(s.wrapper.findComponent({ name: 'SyntheticDate' }).exists()).toBe(false);
    update.mockResolvedValueOnce(original);
    await s.save();
    await vi.waitFor(() =>
      expect(update).toHaveBeenCalledExactlyOnceWith({
        id: a,
        payload: {
          name: 'Draft survives',
          type: SUBSCRIPTION_TYPES.installment,
          expectedAmount: 92500.25,
          expectedCurrencyCode: 'IDR',
          dueDate: '2027-01-01',
          maxOccurrences: 12,
        },
      }),
    );
    await s.wrapper.setProps({ open: false });
    await s.wrapper.setProps({ open: true });
    expect(s.nameField()).toHaveProperty('value', 'Saved elsewhere');
    expect(s.submit()).toHaveProperty('disabled', true);
  });
});
