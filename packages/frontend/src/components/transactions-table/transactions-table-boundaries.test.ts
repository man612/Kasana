import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD, type TransactionModel } from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h, ref as vueRef, type PropType } from 'vue';
import { createI18n } from 'vue-i18n';

import { type ColumnDefinition, DEFAULT_SORTING, TABLE_COLUMN } from './columns';
import TransactionsTable from './transactions-table.vue';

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
      selectedCount: ref(0),
      isGroupingBlocked: ref(false),
      getSelectedTransactionIds: () => [],
      isTransactionSelectable: () => true,
      isTransactionSelected: () => false,
      toggleTransaction: vi.fn(),
      clearSelection: spies.clear,
      getUnselectableReason: () => undefined,
      hasExternalSelected: ref(false),
      selectedTotals: ref(),
      selectAllState: ref(false),
      handleSelectAllToggle: vi.fn(),
      isBulkEditDialogOpen: ref(false),
      isCreateGroupDialogOpen: ref(false),
      isAddToGroupDialogOpen: ref(false),
      isBulkDeleteDialogOpen: ref(false),
      isBulkLoading: ref(false),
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

const mountTable = () =>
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
    },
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
        LayoutCollapse: true,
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
