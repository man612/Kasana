import {
  TRANSACTION_TYPES,
  asCents,
  type BudgetBakersWalletParseResult,
  type BudgetBakersWalletParseTransaction,
  type BudgetBakersWalletParseTransfer,
  type DuplicateMatch,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { nextTick, reactive } from 'vue';
import { createI18n } from 'vue-i18n';

import ReviewStep from './review-step.vue';

const mockStore = vi.hoisted(() => vi.fn());
vi.mock('@/stores/import-budget-bakers-wallet', () => ({ useImportBudgetBakersWalletStore: mockStore }));
vi.mock('@/pages/import-export/components/review-duplicates-step/duplicates-table.vue', () => ({
  default: {
    props: ['duplicates', 'unmarkedIndices'],
    emits: ['toggle'],
    template: `<div>
      <button v-for="row in duplicates" :key="row.rowIndex" :data-duplicate="row.rowIndex"
        @click="$emit('toggle', row.rowIndex)">Synthetic duplicate</button>
    </div>`,
  },
}));

const date = '2026-06-02T10:00:00.000Z';
const transaction = (
  rowIndex: number,
  accountName: string,
  outOfWallet: boolean,
): BudgetBakersWalletParseTransaction => ({
  rowIndex,
  accountName,
  outOfWallet,
  date,
  categoryName: outOfWallet ? null : 'Food',
  payeeName: null,
  amount: -122.34,
  type: TRANSACTION_TYPES.expense,
  paymentType: outOfWallet ? 'Transfer' : 'Cash',
  note: 'Synthetic row',
  tags: [],
});
const transfer = (
  rowIndices: [number, number],
  sourceAccountName: string,
  destinationAccountName: string,
): BudgetBakersWalletParseTransfer => ({
  rowIndices,
  date,
  sourceAccountName,
  destinationAccountName,
  sourceAmount: 123.45,
  destinationAmount: 18.17,
  sourceCurrency: 'IDR',
  destinationCurrency: 'USD',
  note: 'Synthetic pair',
});
const duplicate = (rowIndex: number): DuplicateMatch => ({
  rowIndex,
  importedTransaction: {
    rowIndex,
    date,
    amount: asCents(-12234),
    description: 'Synthetic row',
    accountName: 'Cash',
    currencyCode: 'IDR',
    transactionType: 'expense',
  },
  existingTransaction: {
    id: `existing-${rowIndex}`,
    date,
    amount: asCents(-12234),
    note: 'Synthetic',
    accountId: 'cash',
  },
  matchType: 'exact',
  confidence: 100,
});

const parsed: BudgetBakersWalletParseResult = {
  accounts: [],
  categories: [{ name: 'Food', transactionCount: 2 }],
  tags: [],
  transactions: [
    transaction(1, 'Cash', false),
    transaction(2, 'Cash', true),
    transaction(3, 'Savings', false),
    transaction(4, 'Savings', true),
  ],
  transfers: [
    transfer([5, 6], 'Cash', 'Broker'),
    transfer([7, 8], 'Savings', 'Cash'),
    transfer([9, 10], 'Cash', 'Savings'),
  ],
  warnings: [{ rowIndex: 2, code: 'transfer-counterpart-missing', message: 'Synthetic unmatched transfer warning' }],
  dateRange: null,
  detectedBaseCurrency: null,
};

function fixture() {
  const state = reactive({
    skippedAccountNames: ['Savings'],
    parsedResult: parsed as BudgetBakersWalletParseResult | null,
    skipDuplicateIndices: [1, 4],
    duplicates: [duplicate(1), duplicate(4)],
    unmarkedDuplicateIndices: new Set<number>(),
    isDetectingDuplicates: false,
    detectError: null as string | null,
    executeError: null as string | null,
    execute: vi.fn(),
    goBack: vi.fn(),
    toggleDuplicateUnmark: vi.fn(),
  });
  mockStore.mockReturnValue(state);
  const wrapper = mount(ReviewStep, {
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              pages: { importExport: { budgetBakersWalletImport: { review: { importButton: 'Import {count}' } } } },
            },
          },
        }),
      ],
    },
  });
  const counts = () => wrapper.findAllComponents({ name: 'StatCard' }).map((card) => card.props('value'));
  const importButtonText = () =>
    wrapper
      .findAll('button')
      .find((button) => button.text().startsWith('Import '))
      ?.text();
  return { state, wrapper, counts, importButtonText };
}

it('preserves both transfer-account guards and the unpaired subset without dispatching an import', async () => {
  const { state, wrapper, counts, importButtonText } = fixture();
  try {
    // Wallet shows ordinary rows (including unmatched legs), paired transfers, unmatched subset, duplicates, total.
    expect(counts()).toEqual([2, 1, 1, 2, 1]);
    expect(importButtonText()).toBe('Import 1');
    expect(wrapper.text()).toContain('Synthetic unmatched transfer warning');
    expect(wrapper.findAll('[data-duplicate]').map((row) => row.attributes('data-duplicate'))).toEqual(['1', '4']);

    await wrapper.get('[data-duplicate="4"]').trigger('click');
    expect(state.toggleDuplicateUnmark).toHaveBeenCalledExactlyOnceWith({ rowIndex: 4 });
    state.skipDuplicateIndices = [1];
    await nextTick();
    expect(counts()).toEqual([2, 1, 1, 1, 2]);
    expect(importButtonText()).toBe('Import 2');

    state.skippedAccountNames = ['Savings', 'Cash'];
    await nextTick();
    expect(counts()).toEqual([0, 0, 0, 1, 0]);
    expect(importButtonText()).toBe('Import 0');
    state.skippedAccountNames = [];
    await nextTick();
    expect(counts()).toEqual([4, 3, 2, 1, 6]);
    expect(state.execute).not.toHaveBeenCalled();
    expect(state.goBack).not.toHaveBeenCalled();
  } finally {
    wrapper.unmount();
  }
});

it('retains pending and detection error precedence over a stale readout', async () => {
  const { state, wrapper, counts, importButtonText } = fixture();
  try {
    state.isDetectingDuplicates = true;
    state.detectError = 'Synthetic detection failure';
    await nextTick();
    expect(counts()).toEqual([]);
    expect(wrapper.text()).not.toContain('Synthetic detection failure');
    expect(importButtonText()).toBeUndefined();

    state.isDetectingDuplicates = false;
    await nextTick();
    expect(wrapper.get('[role="alert"]').text()).toBe('Synthetic detection failure');
    expect(counts()).toEqual([]);
    expect(importButtonText()).toBeUndefined();

    state.detectError = null;
    state.parsedResult = null;
    state.skipDuplicateIndices = [];
    await nextTick();
    expect(counts()).toEqual([0, 0, 0, 0, 0]);
    expect(state.execute).not.toHaveBeenCalled();
  } finally {
    wrapper.unmount();
  }
});
