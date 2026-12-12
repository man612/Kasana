import SelectionTotals from '@/components/transactions-list/selection-totals.vue';
import type { MatchingTransactions } from '@/composable/use-bulk-transaction-actions';
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD, type TransactionModel } from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h, ref as vueRef, type PropType, type VNode } from 'vue';
import { createI18n } from 'vue-i18n';

import { type ColumnDefinition, DEFAULT_SORTING, TABLE_COLUMN } from './columns';
import TransactionsTable from './transactions-table.vue';

const selectedTotals = { income: 18, expense: 11, net: 7, transfers: 3 };
const matching: MatchingTransactions = {
  summary: { count: 8, income: 83, expense: 21, net: 62, transfers: 8 },
  filters: {},
};
const bulk = {
  selectedCount: vueRef(0),
  isGroupingBlocked: vueRef(false),
  selectedTotals: vueRef(selectedTotals),
  hasExternalSelected: vueRef(false),
  isBulkEditDialogOpen: vueRef(false),
  isCreateGroupDialogOpen: vueRef(false),
  isAddToGroupDialogOpen: vueRef(false),
  isBulkDeleteDialogOpen: vueRef(false),
  isBulkLoading: vueRef(false),
};
const spies = vi.hoisted(() => ({ save: vi.fn(), details: vi.fn(), clear: vi.fn() }));
vi.mock('./use-inline-transaction-edit', () => ({
  inlineCellKey: ({ txId, column }: { txId: string; column: string }) => `${txId}:${column}`,
  useInlineTransactionEdit: () => ({ cellStates: new Map(), save: spies.save }),
}));
vi.mock('@/components/transactions-list/use-manage-transaction-dialog', async () => {
  const { ref } = await import('vue');
  return {
    useManageTransactionDialog: () => ({
      isDialogVisible: ref(false),
      editSession: ref(),
      dialogProps: {},
      isCompactDialog: false,
      handleRecordClick: spies.details,
      closeDialog: vi.fn(),
    }),
  };
});
vi.mock('@/composable/data-queries/payees', () => ({ usePayeeLookup: () => ({ byId: new Map() }) }));
vi.mock('@/composable/use-bulk-transaction-actions', async () => {
  const { ref } = await import('vue');
  return {
    useBulkTransactionActions: () => ({
      ...bulk,
      getSelectedTransactionIds: () => [],
      isTransactionSelectable: () => true,
      isTransactionSelected: () => false,
      toggleTransaction: vi.fn(),
      clearSelection: spies.clear,
      getUnselectableReason: () => undefined,
      selectAllState: ref(false),
      handleSelectAllToggle: vi.fn(),
    }),
  };
});
vi.mock('@vueuse/core', async (importOriginal) => {
  const { ref } = await import('vue');
  return {
    ...(await importOriginal<typeof import('@vueuse/core')>()),
    useElementSize: () => ({ width: ref(500), height: ref(240) }),
  };
});
vi.mock('@tanstack/vue-virtual', async () => {
  const { computed } = await import('vue');
  return {
    useVirtualizer: (options: { value: { count: number } }) =>
      computed(() => ({
        getVirtualItems: () =>
          Array.from({ length: options.value.count }, (_, index) => ({
            index,
            start: index * 40,
            end: (index + 1) * 40,
          })),
        getTotalSize: () => options.value.count * 40,
        scrollToIndex: vi.fn(),
      })),
  };
});

const makeTx = (overrides: Partial<TransactionModel> = {}) =>
  ({
    id: 'synthetic-tx',
    updatedAt: '2026-10-09T00:00:00.000Z',
    isPlanned: false,
    note: 'Original',
    ...overrides,
  }) as TransactionModel;

const initial = makeTx();
const opposite = makeTx({ id: 'synthetic-opposite' as TransactionModel['id'] });
const columns = [
  { id: TABLE_COLUMN.date, sortField: TRANSACTION_SORT_FIELD.time, widthPx: 112, align: 'left', labelKey: 'tx-date' },
  { id: TABLE_COLUMN.note, sortField: TRANSACTION_SORT_FIELD.note, widthPx: 140, align: 'left', labelKey: 'tx-note' },
] satisfies ColumnDefinition[];

const ScrollViewport = defineComponent({
  setup(_props, { slots, expose }) {
    const target = vueRef<HTMLElement | null>(null);
    expose({
      viewportRef: {
        get viewportElement() {
          return target.value;
        },
      },
    });
    return () => h('div', { ref: target, 'data-scroll-viewport': '' }, slots.default?.());
  },
});

const StubRow = defineComponent({
  props: {
    tx: { type: Object as PropType<TransactionModel>, required: true },
    editingColumn: { type: String, default: null },
  },
  emits: ['cell-click'],
  setup(props, { emit }) {
    return () =>
      h('tr', [
        h('td', [
          h(
            'button',
            {
              type: 'button',
              'data-inline-cell': `${props.tx.id}:note`,
              'data-current-editing': props.editingColumn,
              onClick: () =>
                emit('cell-click', { tx: props.tx, oppositeTx: opposite, column: TABLE_COLUMN.note, mode: 'edit' }),
            },
            props.tx.note,
          ),
        ]),
      ]);
  },
});

const StubCellEditor = defineComponent({
  props: {
    anchor: { type: Object as PropType<{ getBoundingClientRect: () => DOMRect }>, required: true },
    label: { type: String, required: true },
  },
  emits: ['save', 'close', 'open-details'],
  setup(props, { emit }) {
    return () =>
      h('div', { 'data-editor': props.label }, [
        h('button', { type: 'button', 'data-save': '', onClick: () => emit('save', { note: 'new synthetic text' }) }),
        h('button', { type: 'button', 'data-close': '', onClick: () => emit('close') }),
        h('button', { type: 'button', 'data-details': '', onClick: () => emit('open-details') }),
      ]);
  },
});

type TableProps = InstanceType<typeof TransactionsTable>['$props'];
type ToolbarSlotScope = Parameters<NonNullable<InstanceType<typeof TransactionsTable>['$slots']['toolbar']>>[0];
const passSlots = { template: '<span><slot /></span>' };
const mountTable = ({
  props,
  slots,
  toolbar = false,
}: {
  props?: Partial<TableProps>;
  slots?: { toolbar: (scope: ToolbarSlotScope) => VNode };
  toolbar?: boolean;
} = {}) =>
  mount(TransactionsTable, {
    attachTo: document.body,
    props: {
      transactions: [initial],
      visibleColumns: columns,
      sorting: DEFAULT_SORTING,
      hasNextPage: false,
      isFetchingNextPage: false,
      isFetched: true,
      isMobileMode: false,
      ...props,
    },
    slots,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          messages: { 'en-US': {} },
          missingWarn: false,
          fallbackWarn: false,
        }),
      ],
      stubs: {
        ScrollArea: ScrollViewport,
        ...(toolbar
          ? { SelectionTotals: true, DesktopOnlyTooltip: passSlots, ResponsiveTooltip: passSlots }
          : { LayoutCollapse: true }),
        TransactionTableRow: StubRow,
        TransactionDetailsModal: true,
        BulkActionDialogs: true,
        InlineCellEditor: StubCellEditor,
      },
    },
  });

const cellSelector = '[data-inline-cell="synthetic-tx:note"]';
const pointerEvent = ({ type, x }: { type: string; x: number }) => {
  const event = new MouseEvent(type, { bubbles: true, cancelable: true, clientX: x, button: 0 });
  Object.defineProperty(event, 'pointerId', { value: 4 });
  return event;
};

beforeEach(() => {
  bulk.selectedCount.value = 0;
  bulk.isGroupingBlocked.value = false;
  bulk.hasExternalSelected.value = false;
  bulk.isBulkEditDialogOpen.value = false;
  bulk.isCreateGroupDialogOpen.value = false;
  bulk.isAddToGroupDialogOpen.value = false;
  bulk.isBulkDeleteDialogOpen.value = false;
  bulk.isBulkLoading.value = false;
  vi.clearAllMocks();
  spies.save.mockResolvedValue(undefined);
});
afterEach(() => document.body.replaceChildren());

describe('transactions table mounted boundaries', () => {
  it('retains native sort/selection controls and commits resize only after pointer release', async () => {
    const view = mountTable();
    try {
      const [dateSort, noteSort] = view.findAll('th button').filter((button) => button.text());
      expect(noteSort!.element).toBeInstanceOf(HTMLButtonElement);
      await noteSort!.trigger('click');
      expect(view.emitted('update:sorting')).toEqual([
        [{ sortBy: TRANSACTION_SORT_FIELD.note, order: SORT_DIRECTIONS.asc }],
      ]);
      await view.setProps({ sorting: { sortBy: TRANSACTION_SORT_FIELD.note, order: SORT_DIRECTIONS.asc } });
      expect(view.findAll('th button').find((button) => button.text() === 'tx-note')?.element).toBe(noteSort!.element);
      await dateSort!.trigger('click');
      expect(view.emitted('update:sorting')?.at(-1)).toEqual([
        { sortBy: TRANSACTION_SORT_FIELD.time, order: SORT_DIRECTIONS.desc },
      ]);

      const handle = noteSort!.element.parentElement!.querySelector<HTMLElement>('div[aria-hidden="true"]')!;
      const captured = vi.fn();
      Object.defineProperty(handle, 'setPointerCapture', { value: captured });
      Object.defineProperty(handle.parentElement, 'getBoundingClientRect', { value: () => new DOMRect(0, 0, 140, 30) });
      handle.dispatchEvent(pointerEvent({ type: 'pointerdown', x: 10 }));
      handle.dispatchEvent(pointerEvent({ type: 'pointermove', x: 82 }));
      expect(captured).toHaveBeenCalledExactlyOnceWith(4);
      expect(view.emitted('resize-column')).toBeUndefined();
      handle.dispatchEvent(pointerEvent({ type: 'pointerup', x: 82 }));
      expect(view.emitted('resize-column')).toEqual([[{ id: TABLE_COLUMN.note, widthPx: 212 }]]);
      handle.dispatchEvent(new MouseEvent('dblclick', { bubbles: true }));
      expect(view.emitted('resize-column')?.at(-1)).toEqual([{ id: TABLE_COLUMN.note, widthPx: null }]);

      await view.setProps({ showCheckboxes: false });
      expect(view.get('thead th').attributes('aria-hidden')).toBe('true');
      expect(view.get('thead label').attributes('inert')).toBeDefined();
      expect(spies.clear).toHaveBeenCalledOnce();
    } finally {
      view.unmount();
    }
  });

  it('rebinds the anchor to an updated native row and saves exactly the current record/body and restores focus', async () => {
    const view = mountTable();
    try {
      const opener = view.get(cellSelector).element;
      const rect = new DOMRect(10, 20, 30, 40);
      Object.defineProperty(opener, 'getBoundingClientRect', { value: () => rect });
      await view.get(cellSelector).trigger('click');
      const editor = view.getComponent(StubCellEditor);
      expect(editor.props('label')).toBe('tx-note');
      expect(editor.props('anchor').getBoundingClientRect()).toBe(rect);

      const current = makeTx({ updatedAt: new Date('2026-10-10T00:00:00.000Z'), note: 'New current record' });
      await view.setProps({ transactions: [current] });
      const replacement = view.get(cellSelector).element;
      const newRect = new DOMRect(11, 21, 31, 41);
      Object.defineProperty(replacement, 'getBoundingClientRect', { value: () => newRect });
      expect(replacement).not.toBe(opener);
      expect(editor.props('anchor').getBoundingClientRect()).toBe(newRect);

      await view.get('[data-save]').trigger('click');
      await flushPromises();
      expect(spies.save).toHaveBeenCalledExactlyOnceWith({
        tx: current,
        column: TABLE_COLUMN.note,
        columnLabel: 'tx-note',
        body: { note: 'new synthetic text' },
      });
      expect(view.find('[data-editor]').exists()).toBe(false);
      expect(document.activeElement).toBe(replacement);
    } finally {
      view.unmount();
    }
  });

  it('dismisses on scroll without a save and forwards the initiating pair through the full-details intent', async () => {
    const view = mountTable();
    try {
      await view.get(cellSelector).trigger('click');
      expect(view.find('[data-editor]').exists()).toBe(true);
      await view.get('[data-scroll-viewport]').trigger('scroll');
      expect(view.find('[data-editor]').exists()).toBe(false);
      expect(spies.save).not.toHaveBeenCalled();

      await view.get(cellSelector).trigger('click');
      await view.get('[data-details]').trigger('click');
      expect(spies.details).toHaveBeenCalledExactlyOnceWith([initial, opposite]);
      expect(view.find('[data-editor]').exists()).toBe(false);
    } finally {
      view.unmount();
    }
  });
});

it('keeps toolbar summary, native action availability and requests tied to the existing table selection owner', async () => {
  const table = mountTable({ toolbar: true, props: { isMobileMode: true } });
  const edit = () => table.get<HTMLButtonElement>('button[aria-label="transactions.bulkEdit.editButton"]');
  const group = () =>
    table.get<HTMLButtonElement>('button[aria-label="transactions.transactionGroups.bulkActions.groupButton"]');
  const remove = () => table.get<HTMLButtonElement>('button[aria-label="transactions.bulkDelete.button"]');
  const cancel = () => table.get<HTMLButtonElement>('button[aria-label="transactions.bulkEdit.cancelSelection"]');
  const findMenu = (text: string) =>
    [...document.querySelectorAll<HTMLElement>('[role="menuitem"]')].find((item) => item.textContent?.trim() === text);
  const summary = () => table.getComponent(SelectionTotals);
  try {
    expect(table.text()).toContain('transactions.table.hint');
    expect(table.findComponent(SelectionTotals).exists()).toBe(false);
    await table.setProps({ matching });
    expect(summary().props()).toMatchObject({ totals: matching.summary, selectedCount: 8, matching: true });

    bulk.selectedCount.value = 1;
    await flushPromises();
    expect(summary().props()).toMatchObject({ totals: selectedTotals, selectedCount: 1, matching: false });
    expect(edit().element.disabled).toBe(false);
    edit().element.click();
    expect(bulk.isBulkEditDialogOpen.value).toBe(true);

    // Activate the real keyboard-triggered menu within the original toolbar.
    await group().trigger('keydown', { key: 'ArrowDown' });
    const createLabel = 'transactions.transactionGroups.bulkActions.createNewGroup';
    const addLabel = 'transactions.transactionGroups.bulkActions.addToExistingGroup';
    await vi.waitFor(() => expect(findMenu(createLabel)).toBeDefined());
    expect(findMenu(createLabel)?.getAttribute('aria-disabled')).toBe('true');
    findMenu(createLabel)!.click();
    expect(bulk.isCreateGroupDialogOpen.value).toBe(false);
    findMenu(addLabel)!.click();
    await vi.waitFor(() => expect(bulk.isAddToGroupDialogOpen.value).toBe(true));
    await vi.waitFor(() => expect(findMenu(createLabel)).toBeUndefined());

    bulk.selectedCount.value = 2;
    await flushPromises();
    await group().trigger('keydown', { key: 'ArrowDown' });
    await vi.waitFor(() => expect(findMenu(createLabel)).toBeDefined());
    expect(findMenu(createLabel)?.getAttribute('aria-disabled')).toBeNull();
    findMenu(createLabel)!.click();
    await vi.waitFor(() => expect(bulk.isCreateGroupDialogOpen.value).toBe(true));

    bulk.hasExternalSelected.value = true;
    bulk.isGroupingBlocked.value = true;
    await flushPromises();
    expect(group().element.disabled).toBe(true);
    expect(remove().element.disabled).toBe(true);
    remove().element.click();
    expect(bulk.isBulkDeleteDialogOpen.value).toBe(false);

    bulk.hasExternalSelected.value = false;
    bulk.isGroupingBlocked.value = false;
    bulk.isBulkLoading.value = true;
    await flushPromises();
    expect([edit(), group(), remove(), cancel()].every((button) => button.element.disabled)).toBe(true);
    cancel().element.click();
    expect(spies.clear).not.toHaveBeenCalled();

    bulk.isBulkLoading.value = false;
    await flushPromises();
    remove().element.click();
    expect(bulk.isBulkDeleteDialogOpen.value).toBe(true);
    cancel().element.click();
    expect(spies.clear).toHaveBeenCalledOnce();
    expect(bulk.selectedCount.value).toBe(2); // The fallback never rewrites the owner's data.
    await table.setProps({ showCheckboxes: false });
    expect(
      [
        bulk.isBulkEditDialogOpen,
        bulk.isCreateGroupDialogOpen,
        bulk.isAddToGroupDialogOpen,
        bulk.isBulkDeleteDialogOpen,
      ].every(({ value }) => !value),
    ).toBe(true);
  } finally {
    table.unmount();
  }
});

it('leaves the public toolbar override and its selection-owner callbacks intact', async () => {
  let slotData: ToolbarSlotScope | undefined;
  bulk.selectedCount.value = 2;
  const table = mountTable({
    toolbar: true,
    slots: {
      toolbar: (scope) => {
        slotData = scope;
        return h('button', { type: 'button', 'data-custom-bar': '', onClick: scope?.clearSelection });
      },
    },
  });
  try {
    expect(table.findComponent(SelectionTotals).exists()).toBe(false);
    expect(table.text()).not.toContain('transactions.bulkEdit.editButton');
    expect(slotData?.selectedCount).toBe(2);
    expect(slotData?.getSelectedTransactionIds()).toEqual([]);
    expect(slotData?.isBulkLoading).toBe(false);
    await table.get('[data-custom-bar]').trigger('click');
    expect(spies.clear).toHaveBeenCalledOnce();
  } finally {
    table.unmount();
  }
});
