// @vitest-environment jsdom
import { formatUIAmount } from '@/js/helpers';
import { TRANSACTION_TYPES, type RecordId, type TransactionModel, type TransactionSplitModel } from '@bt/shared/types';
import { USER_CATEGORIES, buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { type DOMWrapper, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { type PropType, defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';

import RefundDialog from './mark-as-refund-dialog.vue';

vi.mock('@/stores/categories/categories', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  const { USER_CATEGORIES: categories } = await import('@tests/mocks');
  return {
    useCategoriesStore: defineStore('test-refund-categories', () => ({
      categoriesMap: ref(Object.fromEntries(categories.map((item) => [item.id, item]))),
    })),
  };
});
vi.mock('@/composable/data-queries/currencies', async (load) => ({
  ...(await load<typeof import('@/composable/data-queries/currencies')>()),
  useExchangeRates: () => ({ convert: () => null }),
}));
vi.mock('@/composable/window-breakpoints', async (load) => {
  const { ref } = await import('vue');
  return {
    ...(await load<typeof import('@/composable/window-breakpoints')>()),
    useWindowBreakpoints: () => ref(false),
  };
});

const date = new Date(2026, 11, 20, 12);
const mainCategory = USER_CATEGORIES[0]!;
const knownCategory = USER_CATEGORIES[1]!;
const validId = (tail: string) => `10abcdef-1234-4abc-8000-${tail.padStart(12, '0')}` as RecordId;
const original = buildSystemExpenseTransaction({
  id: validId('10'),
  time: new Date(2026, 11, 10, 12),
  amount: 115,
  currencyCode: 'USD',
  categoryId: mainCategory.id,
});
const split = ({
  id,
  categoryId,
  amount,
}: {
  id: RecordId;
  categoryId: RecordId;
  amount: number;
}): TransactionSplitModel => ({
  id,
  transactionId: original.id,
  userId: original.userId!,
  categoryId,
  amount,
  refAmount: amount,
  note: null,
});
const knownSplit = split({ id: validId('101'), categoryId: knownCategory.id, amount: 35 });
const unknownSplit = split({ id: validId('102'), categoryId: validId('999'), amount: 15 });
const splitRow: TransactionModel = { ...original, splits: [knownSplit, unknownSplit] };
const linkedRefund = buildSystemIncomeTransaction({
  id: validId('20'),
  time: new Date(2026, 11, 21, 12),
  amount: 20,
  currencyCode: 'USD',
});

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
});

function setup(
  overrides: Partial<InstanceType<typeof RefundDialog>['$props']> = {},
  candidates = [splitRow, linkedRefund],
) {
  const view = mount(RefundDialog, {
    props: {
      transactionType: TRANSACTION_TYPES.expense,
      currentTime: date,
      currentCurrencyCode: 'USD',
      currentAmount: 20,
      isRecordCreation: false,
      refunds: undefined,
      refundedBy: undefined,
      ...overrides,
    },
    slots: { trigger: '<template #trigger="{ open }"><button @click="open">Open refund picker</button></template>' },
    global: {
      plugins: [
        createPinia(),
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              common: { ui: { close: 'Close links' } },
              dialogs: {
                manageTransaction: {
                  markAsRefund: {
                    linkRefund: 'Link refunds',
                    selectWhichPartToRefund: 'Choose purchase part',
                    mainCategoryLabel: 'Main',
                    confirmButton: 'Confirm part',
                    saveButton: 'Save links',
                  },
                },
              },
            },
          },
        }),
      ],
      stubs: {
        ResponsiveDialog: defineComponent({
          props: { open: Boolean },
          emits: { 'update:open': (_value: boolean) => true },
          setup(props, { slots, emit }) {
            return () =>
              props.open
                ? h('section', { role: 'dialog' }, [
                    h('h2', slots.title?.()),
                    ...(slots.default?.() ?? []),
                    h('button', { onClick: () => emit('update:open', false) }, 'Dismiss'),
                  ])
                : null;
          },
        }),
        MarkAsRefundInfo: true,
        RefundShareMeter: true,
        RefundSharesAdjustDialog: true,
        RecordsList: defineComponent({
          props: {
            onSelect: { type: Function as PropType<(row: TransactionModel) => void>, required: true },
            selectedTransactions: { type: Array as PropType<TransactionModel[]>, required: true },
          },
          setup(props) {
            return () =>
              h('div', [
                h('output', { 'data-test': 'selected' }, props.selectedTransactions.map(({ id }) => id).join('|')),
                ...candidates.map((row, index) =>
                  h('button', { onClick: () => props.onSelect(row) }, `Candidate ${index + 1}`),
                ),
              ]);
          },
        }),
      },
    },
  });
  cleanup.push(() => view.unmount());
  const button = (label: string, where: { findAll: (selector: string) => DOMWrapper<Element>[] } = view) => {
    const match = where.findAll('button').find((item) => item.text() === label);
    expect(match, label).toBeDefined();
    return match!;
  };
  const chooser = () => view.findAll('section').find((item) => item.get('h2').text() === 'Choose purchase part');
  return { view, button, chooser, open: () => button('Open refund picker').trigger('click') };
}

const money = (value: number) => formatUIAmount(value, { currency: 'USD' });

it('shows split-first picker choices in their retained order, and saves only the confirmed split', async () => {
  const { view, button, chooser, open } = setup();
  await open();
  expect(button('Save links').attributes('disabled')).toBeDefined();
  await button('Candidate 1').trigger('click');
  const partPicker = chooser();
  expect(partPicker).toBeDefined();
  const options = partPicker!.get('.space-y-2').findAll('button');
  expect(options).toHaveLength(3);
  expect(options[0]!.text()).toContain(mainCategory.name);
  expect(options[0]!.text()).toContain('Main');
  expect(options[0]!.text()).toContain(money(65));
  expect(options[1]!.text()).toContain(knownCategory.name);
  expect(options[1]!.text()).toContain(money(35));
  expect(options[2]!.text()).toContain('Unknown');
  expect(options[2]!.text()).toContain(money(15));
  expect((options[2]!.get('.rounded-full').element as HTMLElement).style.backgroundColor).toBe('rgb(102, 102, 102)');
  expect(button('Confirm part').attributes('disabled')).toBeDefined();

  await options[1]!.trigger('click');
  expect(options[1]!.classes()).toContain('border-primary');
  expect(options[1]!.find('svg').exists()).toBe(true);
  expect(options[0]!.classes()).not.toContain('border-primary');
  await button('Confirm part').trigger('click');
  expect(chooser()).toBeUndefined();
  expect(view.get('[data-test=selected]').text()).toBe(splitRow.id);
  expect(view.emitted('update:refunds')).toBeUndefined();
  await button('Save links').trigger('click');
  expect(view.emitted('update:refunds')).toEqual([
    [
      [
        {
          transaction: splitRow,
          splitId: knownSplit.id,
          amount: null,
          isAdjusted: false,
        },
      ],
    ],
  ]);
  expect(view.emitted('update:refundedBy')).toBeUndefined();
});

it('dismisses a pending split without adding it, then accepts the explicit main-category option', async () => {
  const { view, button, chooser, open } = setup();
  await open();
  await button('Candidate 1').trigger('click');
  await chooser()!.get('.space-y-2').findAll('button')[1]!.trigger('click');
  await button('Dismiss', chooser()).trigger('click');
  expect(chooser()).toBeUndefined();
  expect(view.get('[data-test=selected]').text()).toBe('');
  expect(button('Save links').attributes('disabled')).toBeDefined();

  await button('Candidate 1').trigger('click');
  expect(button('Confirm part').attributes('disabled')).toBeDefined();
  const mainOption = chooser()!.get('.space-y-2').findAll('button')[0]!;
  await mainOption.trigger('click');
  expect(mainOption.classes()).toContain('border-primary');
  expect(button('Confirm part').attributes('disabled')).toBeUndefined();
  await button('Confirm part').trigger('click');
  await button('Save links').trigger('click');
  expect(view.emitted('update:refunds')).toEqual([
    [
      [
        {
          transaction: splitRow,
          splitId: undefined,
          amount: null,
          isAdjusted: false,
        },
      ],
    ],
  ]);
  expect(view.emitted('update:refundedBy')).toBeUndefined();
});

it.each([
  { side: 'refunds', event: 'update:refunds', other: 'update:refundedBy', item: splitRow, buttonName: 'Candidate 1' },
  {
    side: 'refundedBy',
    event: 'update:refundedBy',
    other: 'update:refunds',
    item: linkedRefund,
    buttonName: 'Candidate 2',
  },
])(
  'saves an intentional empty selection only on the original $side side',
  async ({ side, event, other, item, buttonName }) => {
    const { view, button, chooser, open } = setup({ [side]: [{ transaction: item, amount: 7 }] });
    await open();
    expect(view.get('[data-test=selected]').text()).toBe(item.id);
    await button(buttonName).trigger('click');
    expect(chooser()).toBeUndefined();
    expect(view.get('[data-test=selected]').text()).toBe('');
    expect(view.emitted(event)).toBeUndefined();
    expect(button('Save links').attributes('disabled')).toBeUndefined();

    await button('Save links').trigger('click');
    expect(view.emitted(event)).toEqual([[[]]]);
    expect(view.emitted(other)).toBeUndefined();
  },
);
