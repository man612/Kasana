import {
  ACCESS_SOURCES,
  ACCOUNT_TYPES,
  SHARE_PERMISSIONS,
  TRANSACTIONS_WRITE_SCOPES,
  type AccountModel,
  type RecordId,
  type TagModel,
  type TransactionModel,
} from '@bt/shared/types';
import { ACCOUNTS, USER, buildSystemExpenseTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import { type ColumnDefinition, TABLE_COLUMN } from './columns';
import Row from './transaction-table-row.vue';
import { type InlineCellSaveState, inlineCellKey } from './use-inline-transaction-edit';

const accountRecords = ref<Record<string, AccountModel>>({});
const oppositeRecord = ref<TransactionModel>();
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  return { useAccountsStore: defineStore('table-row-fixture-accounts', () => ({ accountsRecord: accountRecords })) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { defineStore } = await import('pinia');
  return { useCategoriesStore: defineStore('table-row-fixture-categories', () => ({ categoriesMap: {} })) };
});
vi.mock('@/stores/user', async () => {
  const { defineStore } = await import('pinia');
  const { ref: makeRef } = await import('vue');
  const { USER: fixtureUser } = await import('@tests/mocks');
  return { useUserStore: defineStore('table-row-fixture-user', () => ({ user: makeRef(fixtureUser) })) };
});
vi.mock('@/composable/data-queries/opposite-tx-record', () => ({
  useOppositeTxRecord: () => ({ data: oppositeRecord }),
}));
vi.mock('@/composable/data-queries/portfolio-transfers', async () => {
  const { ref: makeRef } = await import('vue');
  return { useTransactionPortfolioLink: () => ({ data: makeRef(undefined) }) };
});
vi.mock('@/composable/data-queries/venture/events', async () => {
  const { ref: makeRef } = await import('vue');
  return { useTransactionVentureLink: () => ({ data: makeRef(undefined) }) };
});
vi.mock('@/composable/formatters', () => ({ useFormatCurrency: () => ({ formatBaseCurrency: String }) }));

const id = (suffix: string) => `10abcdef-1234-4abc-8000-${suffix.padStart(12, '0')}` as RecordId;
const ownerAccount: AccountModel = { ...ACCOUNTS[0]!, type: ACCOUNT_TYPES.system, id: id('21') };
const dates = new Date('2026-12-12T04:00:00.000Z');
const makeTag = (suffix: string, name: string, color: string): TagModel => ({
  id: id(suffix),
  userId: USER.id,
  name,
  color,
  createdAt: dates,
  description: null,
  icon: null,
});
const tags = [
  makeTag('1', 'Morning', '#ff0000'),
  makeTag('2', 'Office', '#00ff00'),
  makeTag('3', 'Journey', '#0000ff'),
];
const tx = buildSystemExpenseTransaction({
  id: id('1'),
  accountId: ownerAccount.id,
  userId: USER.id + 1,
  tags,
  time: dates,
  note: 'Synthetic note',
});
const opposite = buildSystemExpenseTransaction({ id: id('2') });
const tagsColumn: ColumnDefinition = { id: TABLE_COLUMN.tags, labelKey: 'Tags', widthPx: 130, align: 'left' };
const noteColumn: ColumnDefinition = { id: TABLE_COLUMN.note, labelKey: 'Note', widthPx: 134, align: 'left' };
const stateKey = inlineCellKey({ txId: tx.id, column: TABLE_COLUMN.tags });

const pendingObservers = new Map<Element, () => void>();
class FixtureResizeObserver {
  private targets = new Set<Element>();
  constructor(private handle: ResizeObserverCallback) {}
  observe(target: Element) {
    this.targets.add(target);
    pendingObservers.set(target, () => this.handle([], this));
  }
  unobserve(target: Element) {
    this.targets.delete(target);
    pendingObservers.delete(target);
  }
  disconnect() {
    for (const target of this.targets) pendingObservers.delete(target);
    this.targets.clear();
  }
}

const disposers: Array<() => void> = [];
afterEach(() => {
  disposers.splice(0).forEach((fn) => fn());
  pendingObservers.clear();
  accountRecords.value = {};
  oppositeRecord.value = undefined;
  vi.unstubAllGlobals();
});

function setup() {
  vi.stubGlobal('ResizeObserver', FixtureResizeObserver);
  accountRecords.value = { [ownerAccount.id]: ownerAccount };
  oppositeRecord.value = opposite;
  const props = reactive({
    tx,
    index: 19,
    visibleColumns: [tagsColumn, noteColumn] as ColumnDefinition[],
    isSelected: false,
    isSelectable: true,
    showCheckbox: true,
    rowClickSelects: false,
    payee: undefined,
    cellStates: new Map<string, InlineCellSaveState>(),
    editingColumn: null as TABLE_COLUMN | null,
  });
  const harness = defineComponent(() => () => h('table', [h('tbody', [h(Row, props)])]));
  const view = mount(harness, {
    attachTo: document.body,
    global: {
      plugins: [createPinia(), createI18n({ legacy: false, locale: 'en', messages: { en: {} }, missingWarn: false })],
      stubs: {
        PlannedIndicator: true,
        DesktopOnlyTooltip: defineComponent({
          props: { disabled: Boolean },
          setup:
            (input, { slots }) =>
            () =>
              h('div', { 'data-test': 'tooltip', 'data-disabled': String(input.disabled) }, [
                slots.default?.(),
                h('div', { 'data-test': 'tooltip-full-list' }, slots.content?.()),
              ]),
        }),
        ScrollArea: { template: '<div><slot /></div>' },
      },
    },
  });
  disposers.push(() => view.unmount());
  const row = view.getComponent(Row);
  const tagCell = () => view.get(`td[data-inline-cell="${stateKey}"]`);
  return { view, row, props, tagCell };
}

it('keeps tag clipping, hidden count, tooltip order and observer ownership on the real table row', async () => {
  const { view, row, props, tagCell } = setup();
  const originalRow = view.get('tr').element;
  const tagList = tagCell().get<HTMLDivElement>('div.overflow-hidden').element;
  expect(view.get('tr').attributes('data-index')).toBe('19');
  expect(tagCell().get('[data-test=tooltip]').attributes('data-disabled')).toBe('true');
  const chips = Array.from(tagList.children) as HTMLElement[];
  expect(chips.map((item) => item.textContent)).toEqual(tags.map((tag) => tag.name));
  expect(chips.map((item) => item.style.backgroundColor)).toEqual([
    'rgb(255, 0, 0)',
    'rgb(0, 255, 0)',
    'rgb(0, 0, 255)',
  ]);
  chips.forEach((chip, index) =>
    Object.defineProperty(chip, 'offsetTop', { configurable: true, value: index >= 1 ? 20 : 0 }),
  );
  await vi.waitFor(() => expect(pendingObservers.has(tagList)).toBe(true));
  pendingObservers.get(tagList)!();
  await nextTick();
  expect(tagCell().get('[data-test=tooltip]').attributes('data-disabled')).toBe('false');
  expect(tagCell().text()).toContain('+2');
  expect(
    tagCell()
      .get('[data-test=tooltip-full-list]')
      .findAll('span')
      .map((item) => item.text()),
  ).toEqual(tags.map((tag) => tag.name));
  expect(row.emitted('cell-click')).toBeUndefined();
  expect(row.emitted('record-click')).toBeUndefined();

  props.visibleColumns = [noteColumn];
  await vi.waitFor(() => expect(pendingObservers.has(tagList)).toBe(false));
  expect(view.find(`td[data-inline-cell="${stateKey}"]`).exists()).toBe(false);
  expect(view.get('tr').element).toBe(originalRow);
  props.visibleColumns = [tagsColumn, noteColumn];
  await nextTick();
  const nextList = tagCell().get('div.overflow-hidden').element;
  expect(nextList).not.toBe(tagList);
  await vi.waitFor(() => expect(pendingObservers.has(nextList)).toBe(true));
  expect(view.get('tr').element).toBe(originalRow);
  expect(
    tagCell()
      .get('[data-test=tooltip-full-list]')
      .findAll('span')
      .map((item) => item.text()),
  ).toEqual(tags.map((tag) => tag.name));
});

it('keeps pending, write scope, keyboard and group selection events anchored to the row', async () => {
  const { row, props, tagCell } = setup();
  const originalCell = tagCell().element;
  expect(tagCell().attributes('tabindex')).toBe('0');
  await tagCell().trigger('keydown', { key: 'Enter' });
  expect(row.emitted('cell-click')).toEqual([[{ tx, oppositeTx: opposite, column: TABLE_COLUMN.tags, mode: 'edit' }]]);
  expect(row.emitted('record-click')).toBeUndefined();

  props.cellStates.set(stateKey, 'pending');
  await nextTick();
  await tagCell().trigger('click');
  expect(row.emitted('cell-click')).toHaveLength(1);
  expect(row.emitted('record-click')).toBeUndefined();
  props.cellStates.delete(stateKey);
  accountRecords.value = {
    [ownerAccount.id]: {
      ...ownerAccount,
      share: {
        isOwner: false,
        owner: { id: 99, username: 'fixture-owner', avatar: null },
        permission: SHARE_PERMISSIONS.write,
        policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.own },
        accessSource: ACCESS_SOURCES.share,
      },
    },
  };
  await nextTick();
  expect(tagCell().element).toBe(originalCell);
  expect(tagCell().attributes('tabindex')).toBeUndefined();
  await tagCell().trigger('click');
  expect(row.emitted('cell-click')).toHaveLength(1);
  expect(row.emitted('record-click')).toEqual([[[tx, opposite]]]);

  props.rowClickSelects = true;
  await nextTick();
  await tagCell().trigger('click');
  expect(row.emitted('selection-change')).toEqual([[{ value: true, id: tx.id, index: 19 }]]);
  expect(row.emitted('record-click')).toHaveLength(1);
  props.isSelectable = false;
  await nextTick();
  await tagCell().trigger('click');
  expect(row.emitted('selection-change')).toHaveLength(1);
  expect(row.emitted('record-click')).toHaveLength(1);
});
