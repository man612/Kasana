import { type SubscriptionDetail, unlinkTransactionsFromSubscription } from '@/api/subscriptions';
import { VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { type RecordId, SUBSCRIPTION_MATCH_SOURCE } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import { buildSubscription } from '../subscription-fixtures';
import LinkedTransactionsSection from './linked-transactions-section.vue';

const mocks = vi.hoisted(() => ({
  success: vi.fn(),
  error: vi.fn(),
  invalidateSubscriptions: vi.fn(),
  scroll: vi.fn(),
  route: vi.fn(),
}));
vi.mock('@/api/subscriptions', () => ({ unlinkTransactionsFromSubscription: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: mocks.success, addErrorNotification: mocks.error }),
}));
vi.mock('@/composable/data-queries/subscriptions', () => ({
  useInvalidateSubscriptionQueries: () => mocks.invalidateSubscriptions,
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: (value: number, code: string) => `${code}:${value}` }),
}));
vi.mock('vue-router', () => ({ useRoute: mocks.route }));
vi.mock('@/components/common/charts/chart-tooltip', () => ({
  ChartTooltipHeader: { template: '<span><slot /></span>' },
}));
vi.mock('@/components/lib/ui/tooltip', () => ({ DesktopOnlyTooltip: { template: '<div><slot /></div>' } }));
vi.mock('@/components/common/responsive-tooltip.vue', () => ({
  default: {
    template: '<span><slot /><Teleport to="body"><span role="tooltip"><slot name="content" /></span></Teleport></span>',
  },
}));
vi.mock('@/components/common/responsive-alert-dialog.vue', () => ({
  default: {
    props: ['open', 'confirmLabel'],
    emits: ['confirm', 'update:open'],
    template: `<div v-if="open" role="alertdialog"><slot name="title" /><slot name="description" />
      <button @click="$emit('confirm')">{{ confirmLabel }}</button></div>`,
  },
}));

type Linked = NonNullable<SubscriptionDetail['transactions']>[number];
const id = (n: number) => `30000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
const subId = id(1);
const tx = ({
  num,
  note,
  time,
  currencyCode,
  amount,
  refAmount,
  isPlanned = false,
  income = false,
}: {
  num: number;
  note: string;
  time: Date;
  currencyCode: string;
  amount: number;
  refAmount: number;
  isPlanned?: boolean;
  income?: boolean;
}): Linked => ({
  ...(income ? buildSystemIncomeTransaction : buildSystemExpenseTransaction)({
    id: id(num),
    note,
    time,
    currencyCode,
    refCurrencyCode: 'IDR',
    amount,
    refAmount,
    isPlanned,
  }),
  SubscriptionTransactions: {
    matchSource: income ? SUBSCRIPTION_MATCH_SOURCE.ai : SUBSCRIPTION_MATCH_SOURCE.rule,
    matchedAt: time.toISOString(),
  },
});
const euro = tx({
  num: 2,
  note: 'Synthetic old euro',
  time: new Date(2025, 0, 1, 12),
  currencyCode: 'EUR',
  amount: 10,
  refAmount: 160000,
});
const native = tx({
  num: 3,
  note: 'Synthetic income',
  time: new Date(2026, 1, 1, 12),
  currencyCode: 'IDR',
  amount: 2000,
  refAmount: 2000,
  income: true,
});
const dollar1 = tx({
  num: 4,
  note: 'Synthetic April dollar',
  time: new Date(2026, 3, 1, 12),
  currencyCode: 'USD',
  amount: 12,
  refAmount: 180000,
});
const dollar2 = tx({
  num: 5,
  note: 'Synthetic May dollar',
  time: new Date(2026, 4, 1, 12),
  currencyCode: 'USD',
  amount: 13,
  refAmount: 195000,
});
const planned = tx({
  num: 6,
  note: 'Synthetic June planned',
  time: new Date(2026, 5, 1, 12),
  currencyCode: 'USD',
  amount: 99,
  refAmount: 1485000,
  isPlanned: true,
});

const disposers: Array<() => void> = [];
const realScroll = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'scrollIntoView');
beforeEach(() => {
  vi.resetAllMocks();
  mocks.route.mockReturnValue({ hash: '#linked-transactions' });
  Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', { value: mocks.scroll, configurable: true });
});
afterEach(() => {
  disposers.splice(0).forEach((dispose) => dispose());
  if (realScroll) Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', realScroll);
  else Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
});

function fixture(transactions: Linked[]) {
  const subscription: SubscriptionDetail = {
    ...buildSubscription({ id: subId }),
    transactions,
    periods: [],
    tagIds: [],
    nextExpectedDate: null,
  };
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const invalidations = vi.spyOn(client, 'invalidateQueries');
  const wrapper = mount(LinkedTransactionsSection, {
    props: { subscription },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: { en: { planned: { subscriptions: { unlinkConfirmDescription: 'Unlink {payment}' } } } },
        }),
      ],
    },
  });
  disposers.push(() => {
    wrapper.unmount();
    client.clear();
  });
  const rows = () => wrapper.findAll('[class~="group/row"]');
  const row = (text: string) => {
    const match = rows().find((item) => item.text().includes(text));
    expect(match).toBeDefined();
    return match!;
  };
  const metrics = () =>
    wrapper
      .findAll('.text-amount')
      .slice(0, 3)
      .map((item) => item.text());
  return { subscription, wrapper, invalidations, rows, row, metrics };
}

describe('linked subscription ledger presentation boundary', () => {
  it('shows converted totals, stable ledger order, untouched display signs and the exact single unlink action', async () => {
    const pending = Promise.withResolvers<{ unlinked: number }>();
    vi.mocked(unlinkTransactionsFromSubscription).mockReturnValueOnce(pending.promise);
    const s = fixture([dollar1, native, euro, dollar2, planned]);
    expect(mocks.scroll).toHaveBeenCalledExactlyOnceWith({ behavior: 'smooth' });
    expect(mocks.scroll.mock.contexts[0]).toBe(s.rows()[0]?.element.parentElement?.parentElement);
    expect(s.metrics()).toEqual(['≈ IDR:537000', '≈ IDR:134250', '1 May 2026']);
    expect(document.body.textContent).toContain('USD:25');
    expect(document.body.textContent).toContain('EUR:10');
    expect(s.wrapper.get('[role="img"]').attributes('aria-label')).toBe('planned.subscriptions.linked.chartLabel');
    expect(document.body.textContent).not.toContain('USD:99');
    expect(s.rows().map((item) => item.get('span.truncate').text())).toEqual([
      planned.note,
      dollar2.note,
      dollar1.note,
      native.note,
      euro.note,
    ]);
    expect(s.row(native.note).text()).toContain('IDR:2000');
    expect(s.row(dollar2.note).text()).toContain('USD:-13');
    expect(s.row(planned.note).text()).toContain('USD:-99');
    expect(unlinkTransactionsFromSubscription).not.toHaveBeenCalled();

    await s.row(dollar2.note).get('button').trigger('click');
    const confirmation = s.wrapper.get('[role="alertdialog"]');
    expect(confirmation.text()).toContain('Unlink 1 May 2026 · USD:-13');
    expect(unlinkTransactionsFromSubscription).not.toHaveBeenCalled();
    await confirmation.get('button').trigger('click');
    await flushPromises();
    expect(unlinkTransactionsFromSubscription).toHaveBeenCalledTimes(1);
    expect(vi.mocked(unlinkTransactionsFromSubscription).mock.calls[0]?.[0]).toEqual({
      id: subId,
      transactionIds: [dollar2.id],
    });
    expect(s.row(native.note).get('button').element).toHaveProperty('disabled', true);
    expect(mocks.invalidateSubscriptions).not.toHaveBeenCalled();

    pending.resolve({ unlinked: 1 });
    await vi.waitFor(() => expect(mocks.invalidateSubscriptions).toHaveBeenCalledTimes(1));
    expect(s.invalidations).toHaveBeenCalledExactlyOnceWith({
      queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange],
    });
    await vi.waitFor(() => expect(s.row(native.note).get('button').element).toHaveProperty('disabled', false));
  });

  it('keeps missing-rate native totals, then empty presence without synthesizing an aggregate', async () => {
    const s = fixture([
      { ...dollar2, refAmount: 0 },
      { ...euro, refAmount: 0 },
    ]);
    expect(s.metrics()).toEqual(['USD:13 · EUR:10', '–', '1 May 2026']);
    expect(s.metrics().some((value) => value.includes('≈'))).toBe(false);
    expect(s.wrapper.find('[role="img"]').exists()).toBe(false);
    await s.wrapper.setProps({ subscription: { ...s.subscription, transactions: [] } });
    expect(s.metrics()).toEqual([]);
    expect(s.wrapper.text()).toContain('planned.subscriptions.noLinkedTransactions');
    expect(unlinkTransactionsFromSubscription).not.toHaveBeenCalled();
  });
});
