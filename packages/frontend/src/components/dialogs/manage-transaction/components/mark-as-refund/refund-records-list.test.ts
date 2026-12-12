import { loadRefundRecommendations, loadTransactions, loadTransferRecommendations } from '@/api/transactions';
import { TRANSACTION_TYPES, type RecordId, type TransactionModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { buildSystemExpenseTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { endOfDay, startOfDay } from 'date-fns';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import TransferRecordsList from '../transfer-records-list.vue';
import RefundRecordsList from './refund-records-list.vue';

const mocks = vi.hoisted(() => ({
  virtualContract: vi.fn(),
  selection: vi.fn(),
}));
vi.mock('@/api/transactions', () => ({
  loadRefundRecommendations: vi.fn(),
  loadTransferRecommendations: vi.fn(),
  loadTransactions: vi.fn(),
}));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: {
    props: ['open'],
    emits: ['update:open'],
    template:
      '<div><span @click="$emit(\'update:open\', true)"><slot name="trigger" /></span><div v-if="open"><slot name="title" /><slot /></div></div>',
  },
}));
vi.mock('@/components/fields/date-field.vue', () => ({
  default: {
    name: 'SyntheticRefundDateField',
    props: ['label', 'modelValue'],
    emits: ['update:modelValue'],
    template: '<i />',
  },
}));
vi.mock('@/components/fields/input-field.vue', () => ({
  default: {
    props: ['modelValue', 'placeholder'],
    emits: ['update:modelValue'],
    template: `<input type="text" :value="modelValue" :placeholder="placeholder"
      @input="$emit('update:modelValue', $event.target.value)" />`,
  },
}));
vi.mock('@/components/lib/ui/scroll-area', () => ({
  ScrollArea: { template: '<div><slot /></div>' },
}));
vi.mock('@/components/lib/ui/tooltip', () => ({
  DesktopOnlyTooltip: { template: '<div><slot /></div>' },
}));
vi.mock('@/components/transactions-list/transaction-record-skeleton.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/transactions-list/transaction-record.vue', () => ({
  default: {
    name: 'SyntheticTransactionRecord',
    props: ['tx', 'compact', 'showCheckbox', 'isSelectable', 'unselectableHint', 'isSelected'],
    emits: ['record-click', 'selection-change'],
    template: `<div :data-record="tx.id" :data-selected="Boolean(isSelected)" :data-selectable="Boolean(isSelectable)">
      <button type="button" @click="$emit('record-click', [tx, undefined])">{{ tx.note }}</button>
      <input type="checkbox" :checked="isSelected" @change="$emit('selection-change', { value: $event.target.checked, id: tx.id, index: 0 })" />
    </div>`,
  },
}));
vi.mock('@/composable/virtualized-infinite-scroll', async () => {
  const { computed } = await import('vue');
  type Params = {
    items: { value: TransactionModel[] };
    scrollMargin: { value: number };
    estimateSize: () => number;
    getItemKey?: (index: number) => string | number;
  };
  return {
    useVirtualizedInfiniteScroll: ({ items, estimateSize, getItemKey, scrollMargin }: Params) => {
      const virtualRows = computed(() => {
        const values = items.value.map((_, index) => ({
          index,
          key: getItemKey?.(index) ?? index,
          start: index * estimateSize() + scrollMargin.value,
        }));
        mocks.virtualContract(values, estimateSize());
        return values;
      });
      return { virtualRows, totalSize: computed(() => items.value.length * estimateSize()) };
    },
  };
});

const id = (n: number) => `20000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
const pivot = new Date(2026, 11, 20, 12);
const originId = id(1);
const recommended = buildSystemExpenseTransaction({
  id: id(2),
  time: new Date(2026, 11, 17, 12),
  amount: 3000.45,
  currencyCode: 'IDR',
  note: 'synthetic recommended',
});
const saved = buildSystemExpenseTransaction({
  id: id(3),
  time: new Date(2026, 11, 18, 12),
  amount: 2000.25,
  currencyCode: 'IDR',
  note: 'synthetic saved',
});
const fetched = buildSystemExpenseTransaction({
  id: id(4),
  time: new Date(2026, 11, 19, 12),
  amount: 1000.5,
  currencyCode: 'IDR',
  note: 'synthetic fetched',
});
const future = buildSystemExpenseTransaction({
  id: id(5),
  time: new Date(2026, 11, 21, 12),
  amount: 10,
  currencyCode: 'IDR',
  note: 'synthetic later',
});
const disposers: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => {
  vi.useRealTimers();
  disposers.splice(0).forEach((dispose) => dispose());
});

async function fixture({ withRecommendations = true } = {}) {
  vi.mocked(loadTransactions).mockImplementation(async ({ noteSearch, from }) => {
    if (!withRecommendations) return noteSearch || from ? [] : [fetched];
    return noteSearch
      ? [recommended, fetched]
      : [recommended, { ...saved, note: 'fetched-empty-copy' }, fetched, future];
  });
  vi.mocked(loadRefundRecommendations).mockResolvedValue(withRecommendations ? [recommended] : []);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = mount(RefundRecordsList, {
    props: {
      transactionType: TRANSACTION_TYPES.expense,
      selectedTransactions: [recommended, saved],
      savedTransactions: withRecommendations ? [saved] : [],
      onSelect: mocks.selection,
      role: null,
      currentTime: pivot,
      originTransactionId: originId,
      isRecordCreation: true,
    },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({ legacy: false, locale: 'en', messages: {}, missingWarn: false, fallbackWarn: false }),
      ],
    },
  });
  disposers.push(() => {
    wrapper.unmount();
    client.clear();
  });
  const records = () => wrapper.findAll('[data-record]').map((node) => node.attributes('data-record'));
  const row = (item: TransactionModel) => wrapper.get(`[data-record="${item.id}"]`);
  const initial = withRecommendations ? [recommended.id, saved.id, fetched.id, future.id] : [fetched.id];
  await vi.waitFor(() => expect(records()).toEqual(initial));
  return { wrapper, records, row };
}

const params = {
  refundPivotFrom: startOfDay(pivot).toISOString(),
  refundPivotTo: endOfDay(pivot).toISOString(),
};
const defaultQuery = {
  limit: 15,
  offset: 0,
  transactionType: TRANSACTION_TYPES.expense,
  excludeTransfer: true,
  includeRefundedAmount: true,
  isPlanned: false,
  keepRefundsForTxId: originId,
  ...params,
};

describe('refund picker mixed-group row presentation', () => {
  it('preserves recommendation precedence, saved row identity, virtual positioning and gated single selection', async () => {
    const { wrapper, row } = await fixture();
    expect(loadRefundRecommendations).toHaveBeenCalledExactlyOnceWith({
      transactionId: originId,
      refundRole: undefined,
      includeRefundedAmount: true,
      ...params,
    });
    expect(loadTransactions).toHaveBeenCalledExactlyOnceWith(defaultQuery);
    expect(row(recommended).attributes('data-selected')).toBe('true');
    expect(row(saved).attributes('data-selected')).toBe('true');
    expect(row(saved).text()).toBe('synthetic saved');
    expect(row(saved).element.parentElement?.parentElement?.style.transform).toBe('translateY(0px)');
    expect(row(fetched).element.parentElement?.parentElement?.style.transform).toBe('translateY(34px)');
    expect(mocks.virtualContract).toHaveBeenLastCalledWith(
      [
        { index: 0, key: saved.id, start: 0 },
        { index: 1, key: fetched.id, start: 34 },
        { index: 2, key: future.id, start: 68 },
      ],
      34,
    );
    expect(row(future).attributes('data-selectable')).toBe('false');
    const item = wrapper
      .findAllComponents({ name: 'SyntheticTransactionRecord' })
      .find((match) => match.props('tx').id === future.id);
    expect(item?.props('unselectableHint')).toBe('dialogs.manageTransaction.markAsRefund.refundedByCreationHint');

    await row(recommended).get('button').trigger('click');
    await row(saved).get('input').setValue(false);
    await row(fetched).get('button').trigger('click');
    await row(future).get('button').trigger('click');
    await row(future).get('input').setValue(true);
    expect(mocks.selection.mock.calls).toEqual([[recommended], [saved], [fetched]]);
  });

  it('retains 350ms note debounce and puts matching recommendations back in the fetched group during search', async () => {
    const { wrapper, records } = await fixture();
    vi.useFakeTimers();
    try {
      await wrapper.get('input[type="text"]').setValue('  synthetic  ');
      await vi.advanceTimersByTimeAsync(349);
      expect(loadTransactions).toHaveBeenCalledTimes(1);
      await vi.advanceTimersByTimeAsync(1);
    } finally {
      vi.useRealTimers();
    }
    await vi.waitFor(() => expect(records()).toEqual([recommended.id, fetched.id]));
    expect(wrapper.text()).not.toContain('dialogs.manageTransaction.refundRecordsList.recommendedLabel');
    expect(wrapper.text()).not.toContain('synthetic saved');
    expect(loadRefundRecommendations).toHaveBeenCalledTimes(1);
    expect(vi.mocked(loadTransactions).mock.calls[1]?.[0]).toEqual({ ...defaultQuery, noteSearch: 'synthetic' });
    expect(mocks.selection).not.toHaveBeenCalled();
  });
});

it('shows the terminal state and clears a genuinely empty debounced search without selecting or refetching cached rows', async () => {
  const { wrapper, records } = await fixture({ withRecommendations: false });
  const key = 'dialogs.manageTransaction.refundRecordsList.';
  const button = (suffix: string) => {
    const node = wrapper.findAll('button').find((candidate) => candidate.text() === key + suffix);
    if (!node) throw new Error(`Missing result action ${suffix}`);
    return node;
  };
  expect(wrapper.text()).toContain(key + 'noMoreTransactions');
  await wrapper.get('input[type="text"]').setValue('  no synthetic matches  ');
  await vi.waitFor(() => expect(wrapper.text()).toContain(key + 'noSearchResults'));
  expect(records()).toEqual([]);
  expect(loadTransactions).toHaveBeenLastCalledWith({ ...defaultQuery, noteSearch: 'no synthetic matches' });
  await button('clearSearchButton').trigger('click');
  await vi.waitFor(() => expect(records()).toEqual([fetched.id]));
  expect(wrapper.text()).toContain(key + 'noMoreTransactions');
  expect(wrapper.text()).not.toContain(key + 'noSearchResults');
  expect(loadTransactions).toHaveBeenCalledTimes(2);
  expect(mocks.selection).not.toHaveBeenCalled();
});

it('preserves the filter-specific empty hint and resets the original applied date/filter state', async () => {
  const { wrapper, records } = await fixture({ withRecommendations: false });
  const key = 'dialogs.manageTransaction.refundRecordsList.';
  await wrapper.get(`button[aria-label="${key}filtersLabel"]`).trigger('click');
  const date = new Date(2026, 11, 18, 12);
  wrapper.getComponent({ name: 'SyntheticRefundDateField' }).vm.$emit('update:modelValue', date);
  await wrapper.vm.$nextTick();
  const button = (suffix: string) => {
    const node = wrapper.findAll('button').find((candidate) => candidate.text() === key + suffix);
    if (!node) throw new Error(`Missing result action ${suffix}`);
    return node;
  };
  expect(loadTransactions).toHaveBeenCalledTimes(1);
  await button('applyButton').trigger('click');
  await vi.waitFor(() => expect(wrapper.text()).toContain(key + 'resetFiltersButton'));
  expect(wrapper.text()).toContain(key + 'noExpenseTransactions');
  expect(records()).toEqual([]);
  expect(loadTransactions).toHaveBeenLastCalledWith({ ...defaultQuery, from: date.toISOString() });
  await button('resetFiltersButton').trigger('click');
  await vi.waitFor(() => expect(records()).toEqual([fetched.id]));
  expect(wrapper.text()).toContain(key + 'noMoreTransactions');
  expect(wrapper.text()).not.toContain(key + 'resetFiltersButton');
  expect(loadTransactions).toHaveBeenCalledTimes(2);
  expect(mocks.selection).not.toHaveBeenCalled();
});

it('isolates transfer draft filters from its request until apply, preserves raw numeric text and resets from cache', async () => {
  vi.mocked(loadTransactions).mockResolvedValue([recommended, fetched]);
  vi.mocked(loadTransferRecommendations).mockResolvedValue([recommended]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = mount(TransferRecordsList, {
    props: {
      transactionType: TRANSACTION_TYPES.expense,
      originTransactionId: originId,
      originAccountId: id(9),
    },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({ legacy: false, locale: 'en', messages: {}, missingWarn: false, fallbackWarn: false }),
      ],
    },
  });
  disposers.push(() => {
    wrapper.unmount();
    client.clear();
  });

  const key = 'dialogs.manageTransaction.transferRecordsList.';
  const transferParams = {
    limit: 15,
    offset: 0,
    transactionType: TRANSACTION_TYPES.expense,
    excludeTransfer: true,
    excludeRefunds: true,
    excludeAccountIds: [id(9)],
  };
  const button = (suffix: string) => {
    const node = wrapper.findAll('button').find((candidate) => candidate.text() === key + suffix);
    if (!node) throw new Error(`Missing transfer filter action ${suffix}`);
    return node;
  };
  const open = () => wrapper.get('svg.lucide-list-filter').trigger('click');
  await vi.waitFor(() => expect(wrapper.text()).toContain(key + 'recommendedLabel'));
  expect(loadTransactions).toHaveBeenCalledExactlyOnceWith(transferParams);
  expect(loadTransferRecommendations).toHaveBeenCalledExactlyOnceWith({ transactionId: originId });

  await open();
  const date = new Date(2026, 11, 18, 12);
  wrapper.getComponent({ name: 'SyntheticRefundDateField' }).vm.$emit('update:modelValue', date);
  await wrapper.get(`input[placeholder="${key}amountFromPlaceholder"]`).setValue('0012.50');
  await wrapper.get(`input[placeholder="${key}amountToPlaceholder"]`).setValue('250.00');
  expect(loadTransactions).toHaveBeenCalledTimes(1);
  await button('applyButton').trigger('click');
  await vi.waitFor(() =>
    expect(loadTransactions).toHaveBeenLastCalledWith({
      ...transferParams,
      from: date.toISOString(),
      amountGte: '0012.50',
      amountLte: '250.00',
    }),
  );
  expect(wrapper.text()).not.toContain(key + 'recommendedLabel');
  expect(loadTransactions).toHaveBeenCalledTimes(2);
  expect(loadTransferRecommendations).toHaveBeenCalledTimes(1);
  expect(loadRefundRecommendations).not.toHaveBeenCalled();

  await open();
  expect(wrapper.findAll('button').some((candidate) => candidate.text() === key + 'applyButton')).toBe(false);
  await button('resetButton').trigger('click');
  await vi.waitFor(() => expect(wrapper.text()).toContain(key + 'recommendedLabel'));
  expect(loadTransactions).toHaveBeenCalledTimes(2);
  expect(wrapper.emitted('select')).toBeUndefined();
});
