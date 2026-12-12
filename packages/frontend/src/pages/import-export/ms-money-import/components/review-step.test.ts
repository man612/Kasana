// @vitest-environment jsdom
import { Checkbox } from '@/components/lib/ui/checkbox';
import { StatCard } from '@/components/lib/ui/stat-card';
import moneyEn from '@/i18n/locales/chunks/en/pages/import-ms-money.json';
import DuplicatesTable from '@/pages/import-export/components/review-duplicates-step/duplicates-table.vue';
import {
  TRANSACTION_TYPES,
  type Cents,
  type DuplicateMatch,
  type MsMoneyParseResult,
  type MsMoneyParseTransaction,
  type MsMoneyParseTransfer,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { computed, nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import ReviewStep from './review-step.vue';

vi.mock('@/stores/import-ms-money', async () => {
  const { defineStore } = await import('pinia');
  return { useImportMsMoneyStore: defineStore('synthetic-ms-money-review', () => ({ ...state })) };
});

const date = '2026-04-02T00:00:00.000Z';
const transaction = (
  rowIndex: number,
  accountName: string,
  overrides: Partial<MsMoneyParseTransaction> = {},
): MsMoneyParseTransaction => ({
  rowIndex,
  sourceId: rowIndex,
  date,
  accountName,
  categoryName: null,
  payeeName: null,
  note: 'Synthetic note',
  amount: -7,
  type: TRANSACTION_TYPES.expense,
  referenceNumber: null,
  reconciled: false,
  outOfWallet: false,
  fromSplit: false,
  isVoid: false,
  voidedAmount: null,
  ...overrides,
});
const transfer = (sourceAccountName: string, destinationAccountName: string, seed: number): MsMoneyParseTransfer => ({
  sourceAccountName,
  destinationAccountName,
  date,
  sourceAmount: 2,
  destinationAmount: 2,
  sourceCurrency: 'USD',
  destinationCurrency: 'USD',
  note: '',
  payeeName: null,
  rowIndices: [seed, seed + 1],
  sourceIds: [seed, seed + 1],
});
const parsed: MsMoneyParseResult = {
  accounts: [],
  categories: [],
  payees: [],
  transactions: [
    transaction(1, 'Main'),
    transaction(2, 'Savings', { outOfWallet: true }),
    transaction(3, 'Main', { isVoid: true, amount: 0, voidedAmount: -7, type: TRANSACTION_TYPES.income }),
    transaction(4, 'Skip', { isVoid: true, amount: 0, voidedAmount: -7, type: TRANSACTION_TYPES.income }),
    transaction(5, 'Skip'),
  ],
  transfers: [transfer('Main', 'Savings', 11), transfer('Main', 'Skip', 13), transfer('Skip', 'Savings', 15)],
  warnings: [],
  dateRange: null,
  baseCurrency: 'USD',
  encryption: 'new-sha1',
};

const duplicate: DuplicateMatch = {
  rowIndex: 1,
  importedTransaction: {
    rowIndex: 1,
    date,
    amount: -700 as Cents,
    description: 'Synthetic note',
    accountName: 'Main',
    currencyCode: 'USD',
    transactionType: 'expense',
  },
  existingTransaction: {
    id: 'synthetic-row',
    date,
    amount: -700 as Cents,
    note: 'Synthetic note',
    accountId: 'synthetic-account',
  },
  matchType: 'exact',
  confidence: 100,
};

const createState = () => {
  const duplicates = ref<DuplicateMatch[]>([duplicate]);
  const unmarkedDuplicateIndices = ref(new Set<number>());
  return {
    parsedResult: ref<MsMoneyParseResult | null>(parsed),
    skippedAccountNames: ref(['Skip']),
    includeVoidedTransactions: ref(false),
    duplicates,
    unmarkedDuplicateIndices,
    skipDuplicateIndices: computed(() =>
      duplicates.value
        .filter(({ rowIndex }) => !unmarkedDuplicateIndices.value.has(rowIndex))
        .map(({ rowIndex }) => rowIndex),
    ),
    toggleDuplicateUnmark: vi.fn(({ rowIndex }: { rowIndex: number }) => {
      if (unmarkedDuplicateIndices.value.has(rowIndex)) unmarkedDuplicateIndices.value.delete(rowIndex);
      else unmarkedDuplicateIndices.value.add(rowIndex);
    }),
    isDetectingDuplicates: ref(false),
    detectError: ref<string | null>(null),
    executeError: ref<string | null>(null),
    isExecuting: ref(false),
    goBack: vi.fn(),
    execute: vi.fn(),
  };
};
let state: ReturnType<typeof createState>;

it('keeps MS Money preview counts synchronized with void opt-in, skipped accounts and duplicate choices without starting import', async () => {
  state = createState();
  const view = mount(ReviewStep, {
    global: {
      plugins: [createPinia(), createI18n({ legacy: false, locale: 'en', messages: { en: moneyEn } })],
      stubs: { DuplicatesTable: true },
    },
  });
  const counts = () =>
    Object.fromEntries(view.findAllComponents(StatCard).map((card) => [card.props('label'), card.props('value')]));
  const button = (name: string) => view.findAll('button').find((item) => item.text().trim() === name);
  try {
    expect(counts()).toEqual({
      Transactions: 2,
      Transfers: 1,
      'Out-of-wallet': 1,
      'Duplicates skipped': 1,
      'Will import': 2,
    });
    expect(view.text()).toContain('Import 1 voided transaction(s)');
    expect(button('Import 2 transactions')).toBeDefined();

    await view.getComponent(Checkbox).find('button[role="checkbox"]').trigger('click');
    expect(state.includeVoidedTransactions.value).toBe(true);
    expect(counts()).toEqual({
      Transactions: 3,
      Transfers: 1,
      'Out-of-wallet': 1,
      'Duplicates skipped': 1,
      'Will import': 3,
    });
    expect(button('Import 3 transactions')).toBeDefined();

    const duplicateTable = view.getComponent(DuplicatesTable);
    duplicateTable.vm.$emit('toggle', 1);
    await nextTick();
    expect(state.toggleDuplicateUnmark).toHaveBeenCalledExactlyOnceWith({ rowIndex: 1 });
    expect(counts()).toEqual({
      Transactions: 3,
      Transfers: 1,
      'Out-of-wallet': 1,
      'Duplicates skipped': 0,
      'Will import': 4,
    });
    expect(button('Import 4 transactions')).toBeDefined();
    expect(state.execute).not.toHaveBeenCalled();
    await button('Import 4 transactions')!.trigger('click');
    expect(state.execute).toHaveBeenCalledOnce();

    duplicateTable.vm.$emit('toggle', 1);
    state.skippedAccountNames.value = ['Main', 'Savings', 'Skip'];
    await nextTick();
    expect(counts()).toEqual({
      Transactions: 0,
      Transfers: 0,
      'Out-of-wallet': 0,
      'Duplicates skipped': 1,
      'Will import': 0,
    });
    expect(view.findComponent(Checkbox).exists()).toBe(false);

    state.parsedResult.value = null;
    state.duplicates.value = [];
    await nextTick();
    expect(counts()).toEqual({
      Transactions: 0,
      Transfers: 0,
      'Out-of-wallet': 0,
      'Duplicates skipped': 0,
      'Will import': 0,
    });
    expect(state.execute).toHaveBeenCalledOnce();
  } finally {
    view.unmount();
  }
});
