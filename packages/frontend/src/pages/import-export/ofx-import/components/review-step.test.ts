import { TRANSACTION_TYPES, type OfxParseResult, type OfxParseTransaction } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick, reactive } from 'vue';
import { createI18n } from 'vue-i18n';

import ReviewStep from './review-step.vue';

const mocks = vi.hoisted(() => ({
  store: vi.fn(),
  execute: vi.fn(),
  goBack: vi.fn(),
  toggleDuplicateUnmark: vi.fn(),
}));
vi.mock('@/stores/import-ofx', () => ({ useImportOfxStore: mocks.store }));
vi.mock('@/pages/import-export/components/review-duplicates-step/duplicates-table.vue', () => ({
  default: {
    name: 'SyntheticDuplicatesTable',
    props: ['duplicates', 'unmarkedIndices'],
    emits: ['toggle'],
    template: '<button @click="$emit(\'toggle\', duplicates[0].rowIndex)">Synthetic unmark</button>',
  },
}));

const buildRow = (rowIndex: number, sourceAccountKey: string, amount: string): OfxParseTransaction => ({
  rowIndex,
  sourceAccountKey,
  date: '2026-03-23T12:00:00.000Z',
  amount,
  type: TRANSACTION_TYPES.expense,
  payeeName: null,
  note: 'Synthetic row',
  transactionType: 'DEBIT',
});
const original = buildRow(13, 'opaque-retained', '-9007199254740993.19');
const sameAccount = buildRow(41, 'opaque-retained', '-33.14');
const skipped = buildRow(42, 'opaque-skipped', '-12.25');
const parsed: OfxParseResult = {
  accounts: [],
  transactions: [original, skipped, sameAccount],
  warnings: [
    { code: 'fitid-duplicate', count: 3 },
    { code: 'date-user-fallback', count: 1 },
    { code: 'fitid-missing', count: 2 },
  ],
  dateRange: { from: '2026-03-23', to: '2026-03-26' },
  formatVersion: 'synthetic',
  financialInstitutionName: 'Synthetic Institution',
};

const cleanups: (() => void)[] = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => cleanups.splice(0).forEach((dispose) => dispose()));

function fixture() {
  const state = reactive({
    skippedAccountKeys: ['opaque-skipped'],
    skipDuplicateIndices: [13],
    parsedResult: parsed as OfxParseResult | null,
    isDetectingDuplicates: false,
    detectError: null as string | null,
    executeError: null as string | null,
    isExecuting: false,
    duplicates: [{ rowIndex: 13 }],
    unmarkedDuplicateIndices: new Set<number>(),
    execute: mocks.execute,
    goBack: mocks.goBack,
    toggleDuplicateUnmark: mocks.toggleDuplicateUnmark,
  });
  mocks.store.mockReturnValue(state);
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
              pages: {
                importExport: {
                  ofxImport: {
                    review: {
                      dateRange: 'Between {from} and {to}',
                      warnings: {
                        dateUserFallback: 'Dates: {count}',
                        fitidMissing: 'Missing IDs: {count}',
                        fitidDuplicate: 'Duplicate IDs: {count}',
                      },
                      importButton: 'Confirm {count}',
                      importing: 'Importing',
                    },
                  },
                },
              },
            },
          },
        }),
      ],
    },
  });
  cleanups.push(() => wrapper.unmount());
  const counts = () => wrapper.findAll('.tabular-nums').map((label) => label.text());
  const button = (name: string) => {
    const found = wrapper.findAll('button').find((control) => control.text() === name);
    if (!found) throw new Error(`Missing button ${name}`);
    return found;
  };
  return { wrapper, state, counts, button };
}

describe('OFX confirmation view only projects retained store state', () => {
  it('preserves the included/skipped counts, warning order, date range and store-owned manual intents', async () => {
    const { wrapper, state, counts, button } = fixture();

    expect(counts()).toEqual(['2', '1', '1', '1']);
    expect(wrapper.text()).toContain('Between 23 Mar 2026 and 26 Mar 2026');
    expect(wrapper.findAll('ul li').map((li) => li.text())).toEqual(['Duplicate IDs: 3', 'Dates: 1', 'Missing IDs: 2']);
    expect(wrapper.getComponent({ name: 'SyntheticDuplicatesTable' }).props()).toMatchObject({
      duplicates: state.duplicates,
      unmarkedIndices: state.unmarkedDuplicateIndices,
    });
    expect(original.amount).toBe('-9007199254740993.19');
    expect(mocks.execute).not.toHaveBeenCalled();
    await button('Synthetic unmark').trigger('click');
    expect(mocks.toggleDuplicateUnmark).toHaveBeenCalledExactlyOnceWith({ rowIndex: 13 });
    expect(counts()).toEqual(['2', '1', '1', '1']);

    state.skipDuplicateIndices = [];
    await nextTick();
    expect(counts()).toEqual(['2', '1', '0', '2']);
    await button('pages.importExport.ofxImport.review.back').trigger('click');
    expect(mocks.goBack).toHaveBeenCalledTimes(1);
    expect(mocks.execute).not.toHaveBeenCalled();
    await button('Confirm 2').trigger('click');
    expect(mocks.execute).toHaveBeenCalledExactlyOnceWith();

    state.isExecuting = true;
    await nextTick();
    const pending = button('Importing');
    expect(pending.attributes('disabled')).toBeDefined();
    await pending.trigger('click');
    expect(mocks.execute).toHaveBeenCalledTimes(1);
  });

  it('preserves positive-clamped display, absent details and loading/error precedence', async () => {
    const { wrapper, state, counts } = fixture();
    state.skippedAccountKeys = ['opaque-retained', 'opaque-skipped'];
    state.skipDuplicateIndices = [13, 41, 42];
    await nextTick();
    expect(counts()).toEqual(['0', '2', '3', '0']);
    expect(wrapper.text()).toContain('Confirm 0');

    state.parsedResult = null;
    state.duplicates = [];
    await nextTick();
    expect(counts()).toEqual(['0', '2', '3', '0']);
    expect(wrapper.text()).not.toContain('Between');
    expect(wrapper.find('ul').exists()).toBe(false);
    expect(wrapper.findComponent({ name: 'SyntheticDuplicatesTable' }).exists()).toBe(false);

    state.detectError = 'Synthetic validation error';
    state.isDetectingDuplicates = true;
    await nextTick();
    expect(wrapper.find('.animate-pulse').exists()).toBe(true);
    expect(wrapper.text()).not.toContain('Synthetic validation error');
    expect(counts()).toEqual([]);
    state.isDetectingDuplicates = false;
    await nextTick();
    expect(wrapper.text()).toContain('Synthetic validation error');
    expect(counts()).toEqual([]);
    expect(wrapper.find('button').exists()).toBe(false);
    expect(mocks.execute).not.toHaveBeenCalled();
  });
});
