// @vitest-environment jsdom
import type { RecordId } from '@bt/shared/types';
import {
  buildSystemExpenseTransaction,
  buildSystemTransferExpenseTransaction,
  buildSystemTransferOppositeTransaction,
} from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import TransactionsList from './transactions-list.vue';

interface VirtualListOptions {
  count: number;
  getItemKey: (index: number) => string | number;
  estimateSize: (index: number) => number;
  getScrollElement: () => HTMLElement | null | undefined;
}
const virtualItems = ref<{ index: number; start: number; end: number; key: string }[]>([]);
let virtualOptions: { readonly value: VirtualListOptions };
let visibleForBulk: () => { id: string }[];
let viewport: HTMLDivElement | undefined;
let scrollOffset = 0;
const getOffsetForIndex = vi.fn();
const scrollToOffset = vi.fn();
const measureElement = vi.fn();
vi.mock('@/composable/scroll-area-container', () => ({
  useScrollAreaContainer: () => ref(viewport ? { viewportElement: viewport } : undefined),
}));
vi.mock('@tanstack/vue-virtual', () => ({
  useVirtualizer: (options: typeof virtualOptions) => {
    virtualOptions = options;
    return ref({
      scrollOffset,
      getVirtualItems: () => virtualItems.value,
      getTotalSize: () => 240,
      measureElement,
      scrollToIndex: vi.fn(),
      scrollToOffset,
      getOffsetForIndex,
    });
  },
}));
vi.mock('@/composable/use-bulk-transaction-actions', () => ({
  useBulkTransactionActions: ({ getTransactions }: { getTransactions: typeof visibleForBulk }) => {
    visibleForBulk = getTransactions;
    return {
      selectedCount: ref(0),
      isAllSelected: ref(false),
      isGroupingBlocked: ref(false),
      isTransactionSelectable: () => true,
      isTransactionSelected: () => false,
      toggleTransaction: vi.fn(),
      clearSelection: vi.fn(),
      getUnselectableReason: () => null,
      hasExternalSelected: ref(false),
      selectedTotals: ref([]),
      handleSelectAllToggle: vi.fn(),
      isBulkEditDialogOpen: ref(false),
      isCreateGroupDialogOpen: ref(false),
      isAddToGroupDialogOpen: ref(false),
      isBulkDeleteDialogOpen: ref(false),
      isBulkLoading: ref(false),
    };
  },
}));
const openRow = vi.fn();
vi.mock('./use-manage-transaction-dialog', () => ({
  useManageTransactionDialog: () => ({
    isDialogVisible: ref(false),
    editSession: ref(),
    dialogProps: ref({}),
    isCompactDialog: ref(false),
    handleRecordClick: openRow,
    closeDialog: vi.fn(),
  }),
}));

const id = (value: string) => `synthetic-${value}` as RecordId;
const at = (day: number) => new Date(2026, 10, day, 12);
const checkDay = (day: number) => `date-${day}`;
const mounts: (() => void)[] = [];
afterEach(() => {
  mounts.splice(0).forEach((dispose) => dispose());
  virtualItems.value = [];
  viewport = undefined;
  scrollOffset = 0;
  getOffsetForIndex.mockReset();
  scrollToOffset.mockReset();
  measureElement.mockReset();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

function render(props: InstanceType<typeof TransactionsList>['$props']) {
  const view = mount(TransactionsList, {
    props: { paginate: false, ...props },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              transactions: {
                list: { loadingMore: 'Loading next page', empty: 'No records yet' },
                table: { emptyTitle: 'No matching records', emptyDescription: 'Try changing the filters' },
              },
            },
          },
        }),
      ],
      stubs: {
        LayoutCollapse: { template: '<div><slot/></div>' },
        BulkEditToolbar: true,
        BulkActionDialogs: true,
        TransactionDetailsModal: true,
        TransactionGroupDialog: true,
        TransactionRecord: {
          props: ['tx', 'showDivider', 'showTime', 'hideDate', 'hidePlannedMarker'],
          template:
            '<button :data-sequence="tx.id" :data-day-time="showTime" :data-divider="showDivider" :data-marker="hidePlannedMarker" @click="$emit(\'record-click\', [tx, undefined])">{{ tx.note }}</button>',
        },
        TransactionGroupRecord: {
          props: ['group'],
          template: '<button :data-sequence="group.groupId">{{ group.groupName }}</button>',
        },
        TransactionTimeHeading: {
          props: ['section', 'today'],
          template: '<span :data-sequence="\'date-\' + section.start.getDate()" :data-today="today.getDate()" />',
        },
        PlannedRowsToggle: {
          props: ['modelValue', 'count'],
          template:
            '<button data-sequence="planned" :data-count="count" @click="$emit(\'update:modelValue\', !modelValue)">Planned</button>',
        },
      },
    },
  });
  mounts.push(() => view.unmount());
  const sequence = () => view.findAll('[data-sequence]').map((node) => node.attributes('data-sequence'));
  return { view, sequence };
}

it('shows a group using the latest in-range loaded member without losing filter, date or transfer representation', async () => {
  const marker = { id: id('group'), name: 'Synthetic group', latestTime: at(10).toISOString(), transactionCount: 3 };
  const member = buildSystemExpenseTransaction({ id: id('member'), time: at(6), transactionGroups: [marker] });
  const olderMember = buildSystemExpenseTransaction({
    id: id('member-old'),
    time: at(4),
    transactionGroups: [marker],
  });
  const transfer = buildSystemTransferExpenseTransaction({ id: id('expense'), time: at(7) });
  const opposite = buildSystemTransferOppositeTransaction({
    id: id('income'),
    time: at(8),
    transferId: transfer.transferId,
  });
  const standalone = buildSystemExpenseTransaction({ id: id('standalone'), time: at(5) });
  const { view, sequence } = render({
    transactions: [opposite, transfer, member, standalone, olderMember],
    timeGrouping: 'day',
    timeGroupRange: { to: at(8) },
  });
  expect(sequence()).toEqual([checkDay(7), transfer.id, checkDay(6), marker.id, checkDay(5), standalone.id]);
  expect(visibleForBulk().map((tx) => tx.id)).toEqual([transfer.id, standalone.id]);
  expect(view.get(`[data-sequence="${transfer.id}"]`).attributes('data-day-time')).toBe('true');
  await view.get(`[data-sequence="${transfer.id}"]`).trigger('click');
  expect(openRow).toHaveBeenLastCalledWith([transfer, undefined]);

  await view.setProps({ contentFiltersActive: true, timeAscending: true });
  expect(sequence()).toEqual([
    checkDay(4),
    olderMember.id,
    checkDay(5),
    standalone.id,
    checkDay(6),
    member.id,
    checkDay(7),
    transfer.id,
  ]);
  await view.setProps({ contentFiltersActive: false, maxDisplay: 2 });
  expect(sequence()).toEqual([checkDay(6), marker.id, checkDay(7), transfer.id]);
  await view.setProps({ disableGrouping: true });
  expect(sequence()).toEqual([checkDay(6), member.id, checkDay(7), transfer.id]);
});

it('keeps planned rows at their existing header position, selection source and raw-list visibility', async () => {
  const first = buildSystemExpenseTransaction({ id: id('first'), time: at(8) });
  const planned = buildSystemExpenseTransaction({ id: id('planned'), time: at(7), isPlanned: true });
  const last = buildSystemExpenseTransaction({ id: id('last'), time: at(6) });
  const { view, sequence } = render({ transactions: [first, planned, last] });
  expect(sequence()).toEqual([first.id, 'planned', last.id]);
  expect(view.get('[data-sequence="planned"]').attributes('data-count')).toBe('1');
  expect(visibleForBulk().map((tx) => tx.id)).toEqual([first.id, last.id]);
  expect(view.get(`[data-sequence="${first.id}"]`).attributes('data-divider')).toBe('false');
  await view.get('[data-sequence="planned"]').trigger('click');
  expect(sequence()).toEqual([first.id, 'planned', planned.id, last.id]);
  expect(visibleForBulk().map((tx) => tx.id)).toEqual([first.id, planned.id, last.id]);
  expect(view.get(`[data-sequence="${planned.id}"]`).attributes('data-marker')).toBe('true');

  await view.setProps({ timeGrouping: 'day' });
  expect(sequence()).toEqual(['planned', checkDay(8), first.id, checkDay(7), planned.id, checkDay(6), last.id]);
  await view.setProps({ rawList: true });
  expect(sequence()).toEqual([checkDay(8), first.id, checkDay(7), planned.id, checkDay(6), last.id]);
  expect(view.get(`[data-sequence="${planned.id}"]`).attributes('data-marker')).toBe('false');
});

it('preserves virtual keys, estimated sizes, pending tail and later fetch event', async () => {
  const tx = buildSystemExpenseTransaction({ id: id('virtual'), time: at(8), updatedAt: at(9) });
  virtualItems.value = [
    { index: 0, start: 0, end: 36, key: 'heading' },
    { index: 1, start: 36, end: 96, key: 'record' },
    { index: 2, start: 96, end: 156, key: 'pending' },
  ];
  const { view } = render({
    transactions: [tx],
    paginate: true,
    timeGrouping: 'day',
    hasNextPage: true,
    isFetchingNextPage: true,
  });
  expect(virtualOptions.value.count).toBe(3);
  expect(virtualOptions.value.getItemKey(0)).toMatch(/^time-day-/);
  expect(virtualOptions.value.getItemKey(1)).toBe(`${tx.id}-${tx.updatedAt}`);
  expect(virtualOptions.value.getItemKey(2)).toBe(2);
  expect([0, 1, 2].map(virtualOptions.value.estimateSize)).toEqual([36, 60, 60]);
  expect(view.get('[role="status"]').text()).toBe('Loading next page');
  expect(view.emitted('fetch-next-page')).toBeUndefined();

  await view.setProps({ rawList: true });
  expect(view.find('[role="status"]').exists()).toBe(false);
  await view.setProps({ isFetchingNextPage: false });
  expect(view.emitted('fetch-next-page')).toHaveLength(1);
  await view.setProps({ hasNextPage: false });
  expect(virtualOptions.value.count).toBe(2);
  expect(view.emitted('fetch-next-page')).toHaveLength(1);
});

it('only advances the local grouped date label while visible and refreshes on visibility resume', async () => {
  vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] });
  vi.setSystemTime(at(8));
  const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
  const tx = buildSystemExpenseTransaction({ id: id('clock'), time: at(8) });
  const { view } = render({ transactions: [tx], timeGrouping: 'day' });
  const today = () => view.get('[data-today]').attributes('data-today');
  expect(today()).toBe('8');
  vi.setSystemTime(at(9));
  vi.advanceTimersByTime(60_000);
  await nextTick();
  expect(today()).toBe('9');

  visibility.mockReturnValue('hidden');
  document.dispatchEvent(new Event('visibilitychange'));
  await nextTick();
  vi.setSystemTime(at(10));
  vi.advanceTimersByTime(60_000);
  await nextTick();
  expect(today()).toBe('9');
  visibility.mockReturnValue('visible');
  document.dispatchEvent(new Event('visibilitychange'));
  await nextTick();
  expect(today()).toBe('10');
});

it('preserves the current date section and transaction anchor using the virtualizer model and native scroll event', async () => {
  const first = buildSystemExpenseTransaction({ id: id('anchor'), time: at(8) });
  const tail = buildSystemExpenseTransaction({ id: id('later'), time: at(7) });
  viewport = document.createElement('div');
  scrollOffset = 73;
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) =>
      Object.assign(new EventTarget(), { media, matches: media === '(prefers-reduced-motion: reduce)' }),
    ),
  );
  virtualItems.value = [
    { index: 0, start: 0, end: 36, key: 'time-first' },
    { index: 1, start: 36, end: 96, key: `${first.id}-${first.updatedAt}` },
    { index: 2, start: 96, end: 132, key: 'time-last' },
    { index: 3, start: 132, end: 192, key: `${tail.id}-${tail.updatedAt}` },
  ];
  getOffsetForIndex.mockReturnValue([20, 'start']);

  const { view } = render({ transactions: [first, tail], paginate: true, timeGrouping: 'day' });
  await nextTick();
  viewport.scrollTop = scrollOffset;
  viewport.dispatchEvent(new Event('scroll'));
  await nextTick();
  const sticky = view.get('[data-testid="transaction-time-sticky"]');
  expect(sticky.attributes('aria-hidden')).toBe('true');
  expect(sticky.get('[data-sequence]').attributes('data-sequence')).toBe(checkDay(8));
  expect(sticky.get('[data-sequence]').attributes('style')).toContain('translateY(-13px)');

  await view.setProps({ timeGrouping: 'none' });
  await nextTick();
  expect(view.find('[data-testid="transaction-time-sticky"]').exists()).toBe(false);
  expect(getOffsetForIndex).toHaveBeenCalledExactlyOnceWith(0, 'start');
  expect(scrollToOffset).toHaveBeenCalledExactlyOnceWith(57);
});

it('keeps the measured margin and real-heading boundary when projecting the visual sticky copy', async () => {
  const first = buildSystemExpenseTransaction({ id: id('previous-day'), time: at(8) });
  const second = buildSystemExpenseTransaction({ id: id('next-day'), time: at(7) });
  viewport = document.createElement('div');
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
    return new DOMRect(0, this === viewport ? 10 : 50, 320, 240);
  });
  virtualItems.value = [
    { index: 0, start: 40, end: 76, key: 'time-first' },
    { index: 1, start: 76, end: 136, key: `${first.id}-${first.updatedAt}` },
    { index: 2, start: 136, end: 172, key: 'time-second' },
    { index: 3, start: 172, end: 232, key: `${second.id}-${second.updatedAt}` },
  ];

  const { view } = render({ transactions: [first, second], paginate: true, timeGrouping: 'day' });
  const scrollTo = async (top: number) => {
    viewport!.scrollTop = top;
    viewport!.dispatchEvent(new Event('scroll'));
    await nextTick();
  };
  const sticky = () => view.find('[data-testid="transaction-time-sticky"]');
  await nextTick();
  await scrollTo(40);
  expect(sticky().exists()).toBe(false);
  expect(view.get('[data-index="0"]').find('[data-sequence="date-8"]').exists()).toBe(true);

  await scrollTo(135);
  expect(sticky().get('[data-sequence]').attributes('data-sequence')).toBe(checkDay(8));
  expect(sticky().get('[data-sequence]').attributes('style')).toContain('translateY(-35px)');

  await scrollTo(136);
  expect(sticky().exists()).toBe(false);
  expect(view.get('[data-index="2"]').find('[data-sequence="date-7"]').exists()).toBe(true);

  await scrollTo(137);
  expect(sticky().attributes('aria-hidden')).toBe('true');
  expect(sticky().get('[data-sequence]').attributes('data-sequence')).toBe(checkDay(7));
  expect(sticky().get('[data-sequence]').attributes('style')).toContain('translateY(0px)');
  expect(scrollToOffset).not.toHaveBeenCalled();
});

it('keeps the Records empty and pending branches inside the pinned viewport and measures only virtual rows', async () => {
  viewport = document.createElement('div');
  virtualItems.value = [{ index: 0, start: 0, end: 60, key: 'pending' }];
  const { view } = render({
    transactions: [],
    paginate: true,
    pinBulkToolbar: true,
    enableBulkEdit: true,
    animateChanges: true,
    contentFiltersActive: true,
    hasNextPage: true,
    isFetchingNextPage: true,
  });
  await nextTick();

  const ownedViewport = view.get('[data-reka-scroll-area-viewport]').element;
  expect(virtualOptions.value.getScrollElement()).toBe(ownedViewport);
  expect(virtualOptions.value.getScrollElement()).not.toBe(viewport);
  const sentinel = view.get('[data-index="0"]');
  expect(ownedViewport.contains(sentinel.element)).toBe(true);
  expect(sentinel.get('[role="status"]').text()).toBe('Loading next page');
  expect(measureElement).toHaveBeenCalledWith(sentinel.element);
  expect(view.text()).not.toContain('No matching records');
  expect(view.emitted('fetch-next-page')).toBeUndefined();

  virtualItems.value = [];
  await view.setProps({ hasNextPage: false, isFetchingNextPage: false });
  const localSurface = view.get('[data-reka-scroll-area-viewport]');
  expect(localSurface.element).toBe(ownedViewport);
  expect(localSurface.text()).toContain('No matching records');
  expect(localSurface.text()).toContain('Try changing the filters');
  expect(localSurface.find('[data-index]').exists()).toBe(false);
  expect(localSurface.find('[role="status"]').exists()).toBe(false);
  expect(virtualOptions.value.count).toBe(0);
  expect(view.emitted('fetch-next-page')).toBeUndefined();

  await view.setProps({ contentFiltersActive: false });
  expect(localSurface.text()).toContain('No records yet');
  expect(localSurface.text()).not.toContain('Try changing the filters');
});
