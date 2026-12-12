import {
  AccountOptionValue,
  CategoryOptionValue,
  CurrencyOptionValue,
  TransactionTypeOptionValue,
} from '@bt/shared/types';
import { type VueWrapper, flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { type PropType, defineComponent, h, nextTick, reactive, ref } from 'vue';

import ColumnMappingStep from './index.vue';

const api = vi.hoisted(() => ({
  detectDuplicates: vi.fn<() => Promise<void>>(),
  goNext: vi.fn(),
  goBack: vi.fn(),
  loadCategories: vi.fn<() => Promise<void>>(),
  getAllCurrencies: vi.fn<() => Promise<{ code: string; currency: string }[]>>(),
  readImport: vi.fn(),
  readAccounts: vi.fn(),
  readCategories: vi.fn(),
}));

vi.mock('@/stores/import-export', () => ({ useImportExportStore: api.readImport }));
vi.mock('@/stores/accounts', () => ({ useAccountsStore: api.readAccounts }));
vi.mock('@/stores/categories/categories', () => ({ useCategoriesStore: api.readCategories }));
vi.mock('@/api/currencies', () => ({ getAllCurrencies: api.getAllCurrencies }));
vi.mock('./date-format-expansion.vue', () => ({ default: { template: '<span data-date-expansion />' } }));
vi.mock('./transaction-type-expansion.vue', () => ({
  default: { props: ['usedByOthers'], template: '<span data-type-expansion>{{ usedByOthers.join(",") }}</span>' },
}));
vi.mock('@/components/lib/ui/status-indicator', () => ({
  StatusIndicator: { props: ['status'], template: '<span :data-status="status" />' },
}));

interface Row {
  id: string;
}

vi.mock('@/components/lib/ui/mapping-table', () => ({
  MappingTable: defineComponent({
    props: {
      columns: { type: Array as PropType<{ key: string }[]>, required: true },
      items: { type: Array as PropType<Row[]>, required: true },
      rowKey: { type: Function as PropType<(item: Row) => string>, required: true },
      isRowExpanded: { type: Function as PropType<(item: Row) => boolean>, required: true },
      getRowClass: { type: Function as PropType<(item: Row) => string>, required: true },
    },
    setup:
      (props, { slots }) =>
      () =>
        h(
          'section',
          props.items.map((item) =>
            h('div', { 'data-row': props.rowKey(item), class: props.getRowClass(item) }, [
              ...props.columns.map(({ key }) => h('div', { 'data-cell': key }, slots[`cell:${key}`]?.({ item }))),
              props.isRowExpanded(item) && slots.expansion?.({ item }),
            ]),
          ),
        ),
  }),
}));

function mockSelectModule(name: string) {
  return {
    default: {
      name,
      props: ['modelValue', 'values', 'accounts', 'required', 'clearable'],
      emits: ['update:modelValue'],
      template: '<span />',
    },
  };
}

vi.mock('@/components/fields/select-field.vue', () => mockSelectModule('GenericSelect'));
vi.mock('@/components/fields/account-select-field.vue', () => mockSelectModule('AccountSelect'));
vi.mock('@/components/fields/category-select-field.vue', () => mockSelectModule('CategorySelect'));
vi.mock('@/components/common/docs-link.vue', () => ({ default: { template: '<span />' } }));

const translate = (key: string, p?: Record<string, unknown>) => {
  const replacements = p ? Object.values(p).join(' ') : '';
  return replacements ? `${key}: ${replacements}` : key;
};

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: translate }) }));

function fixture({ emptyCategories = false } = {}) {
  const csvHeaders = ['posted', 'amount', 'memo', 'new date', 'kind', 'wallet', 'ccy'];
  const account = { id: 'wallet-1', name: 'Sample wallet' };
  const nestedCategory = { id: 'category-2', name: 'Sample child', subCategories: [] };
  const category = { id: 'category-1', name: 'Sample parent', subCategories: [nestedCategory] };
  const store = reactive({
    uploadedFiles: [{ name: 'synthetic.csv' }],
    totalRows: 4,
    detectedDelimiter: ';',
    csvHeaders,
    csvPreview: [
      { memo: '', amount: '50.25' },
      { memo: 'erste', amount: '99' },
      { memo: 'zweite', amount: '0' },
      { memo: 'dritte', amount: '7' },
    ],
    columnMapping: {
      date: 'posted' as string | null,
      dateFieldOrder: 'DMY' as string | null,
      amount: 'amount',
      description: 'memo',
      payee: null as string | null,
      category: { option: CategoryOptionValue.existingCategory, categoryId: nestedCategory.id },
      account: { option: AccountOptionValue.existingAccount, accountId: account.id },
      currency: { option: CurrencyOptionValue.existingCurrency, currencyCode: 'IDR' },
      transactionType: { option: TransactionTypeOptionValue.amountSign },
    },
    columnMatch: null,
    uncoveredTransactionTypeValues: [] as string[],
    isMapStepValid: true,
    isDetectingDuplicates: false,
    detectError: null as string | null,
    needsAccountResolution: false,
    needsCategoriesResolveStep: false,
    detectDuplicates: api.detectDuplicates,
    goNext: api.goNext,
    goBack: api.goBack,
  });
  api.readImport.mockReturnValue(store);
  api.readAccounts.mockReturnValue(reactive({ importLinkableAccounts: ref([account]) }));
  api.readCategories.mockReturnValue(
    reactive({
      categories: ref(emptyCategories ? [] : [category]),
      formattedCategories: ref([category]),
      categoriesMap: ref({ [category.id]: category, [nestedCategory.id]: nestedCategory }),
      loadCategories: api.loadCategories,
    }),
  );
  const wrapper = mount(ColumnMappingStep, { global: { mocks: { $t: translate } } });
  return { wrapper, store, account, nestedCategory };
}

const row = (wrapper: VueWrapper, id: string) => wrapper.get(`[data-row="${id}"]`);

const pick = (wrapper: VueWrapper, id: string, cell: string, select: string = 'GenericSelect') => {
  const cellElement = row(wrapper, id).get(`[data-cell="${cell}"]`);
  return wrapper
    .findAllComponents({ name: select })
    .find((candidate) => cellElement.element.contains(candidate.element))!;
};

const change = async (component: VueWrapper, value: unknown) => {
  component.vm.$emit('update:modelValue', value);
  await nextTick();
};

const button = (wrapper: VueWrapper, suffix: string) =>
  wrapper.findAll('button').find((candidate) => candidate.text().includes(`mapColumns.${suffix}`))!;

beforeEach(() => {
  vi.resetAllMocks();
  api.detectDuplicates.mockResolvedValue(undefined);
  api.loadCategories.mockResolvedValue(undefined);
  api.getAllCurrencies.mockResolvedValue([{ code: 'IDR', currency: 'Indonesian Rupiah' }]);
});

describe('CSV column mapping step boundaries', () => {
  it('preserves row order, first two nonempty examples, optional columns and reuse ordering', async () => {
    const { wrapper, store } = fixture();
    expect(wrapper.text()).toContain('synthetic.csv');
    expect(wrapper.findAll('[data-row]').map((entry) => entry.attributes('data-row'))).toEqual([
      'date',
      'amount',
      'description',
      'payee',
      'category',
      'account',
      'currency',
      'transactionType',
    ]);
    expect(row(wrapper, 'description').get('[data-cell="example"]').text()).toBe('erste · zweite');
    expect(row(wrapper, 'payee').get('[data-cell="example"]').text()).toBe('—');

    const payee = pick(wrapper, 'payee', 'column');
    expect(payee.props('values')).toEqual([
      { column: 'new date', alreadyMatched: false },
      { column: 'kind', alreadyMatched: false },
      { column: 'wallet', alreadyMatched: false },
      { column: 'ccy', alreadyMatched: false },
      { column: 'posted', alreadyMatched: true },
      { column: 'amount', alreadyMatched: true },
      { column: 'memo', alreadyMatched: true },
    ]);
    await change(payee, { column: 'memo', alreadyMatched: true });
    expect(store.columnMapping.payee).toBe('memo');
    expect(pick(wrapper, 'description', 'column').props('modelValue')).toEqual({
      column: 'memo',
      alreadyMatched: true,
    });
    await change(payee, null);
    expect(store.columnMapping.payee).toBeNull();
    expect(pick(wrapper, 'description', 'column').props('modelValue')).toEqual({
      column: 'memo',
      alreadyMatched: false,
    });
    wrapper.unmount();
  });

  it('demotes a CSV column only while a column-based assignment actually selects it', async () => {
    const { wrapper } = fixture();
    const offeredWallet = () =>
      pick(wrapper, 'payee', 'column')
        .props('values')
        .find(({ column }: { column: string }) => column === 'wallet');
    try {
      expect(offeredWallet()).toEqual({ column: 'wallet', alreadyMatched: false });
      for (const option of [CategoryOptionValue.mapDataSourceColumn, CategoryOptionValue.createNewCategories]) {
        await change(pick(wrapper, 'category', 'method'), { value: option });
        const column = pick(wrapper, 'category', 'decision');
        expect(column.props('modelValue')).toBeNull();
        expect(offeredWallet()).toEqual({ column: 'wallet', alreadyMatched: false });
        await change(column, { column: 'wallet' });
        expect(offeredWallet()).toEqual({ column: 'wallet', alreadyMatched: true });
      }
      await change(pick(wrapper, 'category', 'method'), { value: CategoryOptionValue.existingCategory });
      expect(offeredWallet()).toEqual({ column: 'wallet', alreadyMatched: false });
    } finally {
      wrapper.unmount();
    }
  });

  it('keeps confirmed date for the same column, and flags and expands a newly selected date pending confirmation', async () => {
    const { wrapper, store } = fixture();
    const date = pick(wrapper, 'date', 'column');
    expect(date.props('required')).toBe(true);
    expect(row(wrapper, 'date').find('[data-date-expansion]').exists()).toBe(true);
    await change(date, { column: 'posted' });
    expect(store.columnMapping.dateFieldOrder).toBe('DMY');
    store.isMapStepValid = false;
    await change(date, { column: 'new date' });
    expect(store.columnMapping.dateFieldOrder).toBeNull();
    expect(row(wrapper, 'date').find('[data-date-expansion]').exists()).toBe(true);
    expect(row(wrapper, 'date').find('[data-status]').attributes('data-status')).toBe('needs-attention');
    expect(wrapper.get('[aria-live="polite"]').text()).toContain('mapColumns.dateFormat.label');
    expect(button(wrapper, 'next').attributes('disabled')).toBeDefined();
    await change(date, null);
    expect(row(wrapper, 'date').find('[data-date-expansion]').exists()).toBe(false);
    expect(wrapper.get('[aria-live="polite"]').text()).toContain('mapColumns.fields.date');
    wrapper.unmount();
  });

  it('uses existing entity identities and resets editable decisions on strategy changes', async () => {
    const { wrapper, store, account, nestedCategory } = fixture();
    await flushPromises();
    expect(pick(wrapper, 'category', 'decision', 'CategorySelect').props('modelValue')).toEqual(nestedCategory);
    expect(pick(wrapper, 'account', 'decision', 'AccountSelect').props('modelValue')).toEqual(account);
    expect(pick(wrapper, 'currency', 'decision').props('modelValue')).toEqual({
      code: 'IDR',
      currency: 'Indonesian Rupiah',
      displayName: 'IDR - Indonesian Rupiah',
    });

    await change(pick(wrapper, 'category', 'method'), { value: CategoryOptionValue.createNewCategories });
    expect(store.columnMapping.category).toEqual({ option: CategoryOptionValue.createNewCategories, columnName: '' });
    expect(row(wrapper, 'category').find('[data-status]').attributes('data-status')).toBe('needs-attention');
    await change(pick(wrapper, 'category', 'decision'), { column: 'memo' });
    expect(store.columnMapping.category).toEqual({
      option: CategoryOptionValue.createNewCategories,
      columnName: 'memo',
    });
    await change(pick(wrapper, 'category', 'method'), { value: CategoryOptionValue.existingCategory });
    expect(pick(wrapper, 'category', 'decision', 'CategorySelect').props('modelValue')).toBeNull();
    await change(pick(wrapper, 'category', 'decision', 'CategorySelect'), nestedCategory);
    expect(store.columnMapping.category).toEqual({
      option: CategoryOptionValue.existingCategory,
      categoryId: nestedCategory.id,
    });

    await change(pick(wrapper, 'account', 'method'), { value: AccountOptionValue.dataSourceColumn });
    await change(pick(wrapper, 'account', 'decision'), { column: 'wallet' });
    expect(store.columnMapping.account).toEqual({ option: AccountOptionValue.dataSourceColumn, columnName: 'wallet' });
    await change(pick(wrapper, 'currency', 'method'), { value: CurrencyOptionValue.dataSourceColumn });
    await change(pick(wrapper, 'currency', 'decision'), { column: 'ccy' });
    expect(store.columnMapping.currency).toEqual({ option: CurrencyOptionValue.dataSourceColumn, columnName: 'ccy' });

    await change(pick(wrapper, 'transactionType', 'method'), { value: TransactionTypeOptionValue.dataSourceColumn });
    expect(store.columnMapping.transactionType).toEqual({
      option: TransactionTypeOptionValue.dataSourceColumn,
      columnName: '',
      incomeValues: [],
      expenseValues: [],
    });
    expect(row(wrapper, 'transactionType').find('[data-type-expansion]').text()).toBe('posted,amount,memo,wallet,ccy');
    store.uncoveredTransactionTypeValues = ['unassigned type'];
    store.isMapStepValid = false;
    await nextTick();
    expect(wrapper.get('[aria-live="polite"]').text()).toContain('mapColumns.fields.transactionType');
    await change(pick(wrapper, 'transactionType', 'method'), { value: TransactionTypeOptionValue.amountSign });
    expect(store.columnMapping.transactionType).toEqual({ option: TransactionTypeOptionValue.amountSign });
    expect(row(wrapper, 'transactionType').find('[data-type-expansion]').exists()).toBe(false);
    wrapper.unmount();
  });

  it('loads empty category inventory before requesting currencies and does not reload a warm inventory', async () => {
    const pendingCategories = Promise.withResolvers<void>();
    api.loadCategories.mockReturnValueOnce(pendingCategories.promise);
    const { wrapper } = fixture({ emptyCategories: true });
    expect(api.loadCategories).toHaveBeenCalledTimes(1);
    expect(api.getAllCurrencies).not.toHaveBeenCalled();
    pendingCategories.resolve();
    await flushPromises();
    expect(api.getAllCurrencies).toHaveBeenCalledTimes(1);
    wrapper.unmount();

    const warm = fixture();
    await flushPromises();
    expect(api.loadCategories).toHaveBeenCalledTimes(1);
    expect(api.getAllCurrencies).toHaveBeenCalledTimes(2);
    warm.wrapper.unmount();
  });

  it.each(['needsAccountResolution', 'needsCategoriesResolveStep'] as const)(
    'advances without duplicate detection when %s is set',
    async (key) => {
      const { wrapper, store } = fixture();
      store[key] = true;
      await button(wrapper, 'next').trigger('click');
      expect(api.goNext).toHaveBeenCalledTimes(1);
      expect(api.detectDuplicates).not.toHaveBeenCalled();
      wrapper.unmount();
    },
  );

  it('uses store-owned duplicate detection and renders busy/transport failure without navigating a second time', async () => {
    const { wrapper, store } = fixture();
    const deferred = Promise.withResolvers<void>();
    api.detectDuplicates.mockImplementationOnce(() => {
      store.isDetectingDuplicates = true;
      return deferred.promise;
    });
    await button(wrapper, 'next').trigger('click');
    expect(api.detectDuplicates).toHaveBeenCalledTimes(1);
    expect(api.goNext).not.toHaveBeenCalled();
    expect(button(wrapper, 'back').attributes('disabled')).toBeDefined();
    const detecting = wrapper.findAll('button').find((entry) => entry.text().includes('columnMapping.detecting'));
    expect(detecting?.attributes('disabled')).toBeDefined();

    store.isDetectingDuplicates = false;
    store.detectError = 'Synthetic network failure';
    deferred.reject(new Error('Synthetic network failure'));
    await flushPromises();
    expect(wrapper.get('[role="alert"]').text()).toBe('Synthetic network failure');
    await button(wrapper, 'back').trigger('click');
    expect(api.goBack).toHaveBeenCalledTimes(1);
    wrapper.unmount();
  });
});
