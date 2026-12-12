import { SCROLL_AREA_IDS } from '@/components/lib/ui/scroll-area/types';
import TransactionsList from '@/components/transactions-list/transactions-list.vue';
import TransactionsTable from '@/components/transactions-table/transactions-table.vue';
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD, type TransactionModel } from '@bt/shared/types';
import { mount } from '@vue/test-utils';

import RecordsListSurface from './records-list-surface.vue';
import RecordsTableSurface from './records-table-surface.vue';

const { listScroll, tableScroll, tableMounted, tableUnmounted } = vi.hoisted(() => ({
  listScroll: vi.fn(),
  tableScroll: vi.fn(),
  tableMounted: vi.fn(),
  tableUnmounted: vi.fn(),
}));

vi.mock('@/components/transactions-list/transactions-list.vue', async () => {
  const { defineComponent, h } = await import('vue');
  return {
    default: defineComponent({
      props: ['scrollAreaId', 'selectionScopeKey', 'transactions', 'timeGrouping'],
      emits: ['fetch-next-page'],
      setup(_props, { expose }) {
        expose({ scrollToIndex: listScroll });
        return () => h('div', { 'data-test-list': '' });
      },
    }),
  };
});
vi.mock('@/components/transactions-table/transactions-table.vue', async () => {
  const { defineComponent, h, onMounted, onUnmounted } = await import('vue');
  return {
    default: defineComponent({
      props: ['selectionScopeKey', 'transactions', 'sorting', 'isMobileMode', 'visibleColumns'],
      emits: ['resize-column', 'update:sorting', 'fetch-next-page', 'reset-filters'],
      setup(_props, { expose }) {
        expose({ scrollToTop: tableScroll });
        onMounted(tableMounted);
        onUnmounted(tableUnmounted);
        return () => h('input', { 'data-test-table': '' });
      },
    }),
  };
});

beforeEach(() => vi.clearAllMocks());

const transaction = { id: 'synthetic-tx' } as unknown as TransactionModel;
const sorting = { sortBy: TRANSACTION_SORT_FIELD.time, order: SORT_DIRECTIONS.asc };
const selectionScopeKey = 'synthetic-scope';

it('registers the actual list scroll handle only after fetch, with the existing scope and pinned viewport', async () => {
  const registerList = vi.fn();
  const view = mount(RecordsListSurface, {
    props: {
      isFetched: false,
      timeGrouping: 'day',
      showTime: true,
      showCheckboxes: true,
      timeAscending: true,
      contentFiltersActive: false,
      transactions: [transaction],
      hasNextPage: true,
      isFetchingNextPage: false,
      selectionScopeKey,
      registerList,
    },
  });
  expect(view.find('[data-test-list]').exists()).toBe(false);
  await view.setProps({ isFetched: true });
  const list = view.getComponent(TransactionsList);
  expect(list.props()).toMatchObject({
    scrollAreaId: SCROLL_AREA_IDS.transactionsPage,
    selectionScopeKey,
    transactions: [transaction],
    timeGrouping: 'day',
  });
  const handle = registerList.mock.lastCall?.[0];
  handle.scrollToIndex(0);
  expect(listScroll).toHaveBeenCalledExactlyOnceWith(0);
  list.vm.$emit('fetch-next-page');
  expect(view.emitted('fetchNextPage')).toEqual([[]]);
  view.unmount();
  expect(registerList).toHaveBeenLastCalledWith(null);
});

it('keeps the native table subtree and scroll API across inline, fullscreen and hidden modes', async () => {
  const host = document.createElement('div');
  document.body.append(host);
  const view = mount(RecordsTableSurface, {
    attachTo: host,
    props: {
      isFullscreen: false,
      showTable: true,
      transactions: [transaction],
      visibleColumns: [],
      sorting,
      hasNextPage: true,
      isFetchingNextPage: false,
      isFetched: true,
      isMobileMode: false,
      selectionScopeKey,
      alwaysShowLockedCells: true,
      showTime: true,
      showCheckboxes: true,
    },
    slots: {
      'focus-tools': '<div data-test-focus-tools />',
      upcoming: '<div data-test-upcoming />',
    },
  });

  try {
    const table = view.getComponent(TransactionsTable);
    const native = host.querySelector<HTMLInputElement>('[data-test-table]')!;
    expect(native).toBeDefined();
    native.value = 'same native subtree';
    expect(host.querySelector('[data-test-upcoming]')).not.toBeNull();
    expect(document.querySelector('[data-test-focus-tools]')).toBeNull();
    await view.setProps({ isFullscreen: true, isMobileMode: true });
    expect(host.querySelector('[data-test-table]')).toBeNull();
    expect(document.querySelector('[data-test-table]')).toBe(native);
    expect(native.value).toBe('same native subtree');
    expect(document.querySelector('[data-test-focus-tools]')).not.toBeNull();
    expect(table.props()).toMatchObject({
      isMobileMode: true,
      sorting,
      selectionScopeKey,
      transactions: [transaction],
    });
    const changed = { ...sorting, order: SORT_DIRECTIONS.desc };
    table.vm.$emit('update:sorting', changed);
    expect(view.emitted('sortingChange')).toEqual([[changed]]);
    view.vm.scrollToTop();
    expect(tableScroll).toHaveBeenCalledTimes(1);
    await view.setProps({ isFullscreen: false, showTable: false });
    expect(host.querySelector('[data-test-table]')).toBe(native);
    expect(document.querySelector('[data-test-focus-tools]')).toBeNull();
    expect(tableMounted).toHaveBeenCalledTimes(1);
    expect(tableUnmounted).not.toHaveBeenCalled();
  } finally {
    view.unmount();
    host.remove();
  }
});
