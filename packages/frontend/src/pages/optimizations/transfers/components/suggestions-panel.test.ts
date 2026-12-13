import {
  ACCOUNT_TYPES,
  PAYMENT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type BulkTransferScanItem,
  type RecordId,
  type TransactionModel,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';

import SuggestionsPanel from './suggestions-panel.vue';

const idFor = (value: number) => `00000000-0000-4000-8000-${String(value).padStart(12, '0')}` as RecordId;

vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  return {
    useAccountsStore: defineStore('synthetic-accounts', {
      state: () => ({
        accountsRecord: {
          '00000000-0000-4000-8000-000000000091': { name: 'Dompet' },
          '00000000-0000-4000-8000-000000000092': { name: 'Rekening pertama' },
          '00000000-0000-4000-8000-000000000093': { name: 'Rekening kedua' },
        },
      }),
    }),
  };
});

vi.mock('@/js/helpers', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/js/helpers')>()),
  formatUIAmount: (amount: number, { currency }: { currency: string }) => `${currency} ${amount}`,
}));

const date = new Date(2026, 3, 16, 12);
const transaction = ({
  id,
  type,
  amount,
  currencyCode,
  account,
}: {
  id: number;
  type: TRANSACTION_TYPES;
  amount: number;
  currencyCode: string;
  account: number;
}): TransactionModel => ({
  id: idFor(id),
  amount,
  refAmount: 999.99,
  note: 'Synthetic transaction',
  externalUrl: null,
  externalReference: null,
  location: null,
  time: date,
  userId: 1,
  creatorSnapshot: null,
  transactionType: type,
  paymentType: PAYMENT_TYPES.bankTransfer,
  accountId: idFor(account),
  categoryId: idFor(101),
  currencyCode,
  accountType: ACCOUNT_TYPES.system,
  refCurrencyCode: 'EUR',
  transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
  transferId: idFor(102),
  originalId: '',
  externalData: {},
  commissionRate: 0,
  refCommissionRate: 0,
  cashbackAmount: 0,
  originalAmount: null,
  originalCurrencyCode: null,
  refundLinked: false,
  isPlanned: false,
  createdAt: date,
  updatedAt: date,
});

const fixture: BulkTransferScanItem = {
  expense: transaction({ id: 1, type: TRANSACTION_TYPES.expense, amount: 132.61, currencyCode: 'IDR', account: 91 }),
  // The panel renders server order, which need not be sorted by descending score.
  matches: [
    {
      transaction: transaction({
        id: 2,
        type: TRANSACTION_TYPES.income,
        amount: 8.14,
        currencyCode: 'SGD',
        account: 92,
      }),
      confidence: 61,
    },
    {
      transaction: transaction({
        id: 3,
        type: TRANSACTION_TYPES.income,
        amount: -7.04,
        currencyCode: 'USD',
        account: 93,
      }),
      confidence: 88,
      ai: { verdict: 'likely', reason: 'Synthetic match explanation' },
    },
  ],
};

function setup({ selectedItem }: { selectedItem: BulkTransferScanItem | null }) {
  return mount(SuggestionsPanel, {
    attachTo: document.body,
    props: { selectedItem, isLinking: false, isSkipping: false },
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
              common: { actions: { link: 'Link' } },
              optimizations: {
                transferSuggestions: {
                  suggestionsFor: 'Suggestions for',
                  selectExpense: 'Select an expense',
                  matchScore: '{score}%',
                  matchBasis: 'Rule-based match',
                  aiReview: { verdict: { likely: 'Likely' } },
                },
              },
            },
          },
        }),
      ],
      stubs: {
        ScrollArea: { template: '<section data-match-list><slot /></section>' },
        DesktopOnlyTooltip: { inheritAttrs: false, template: '<slot />' },
        ResponsiveAlertDialog: {
          props: ['open', 'confirmLabel', 'confirmDisabled'],
          emits: ['confirm', 'update:open'],
          template: `<section v-if="open" data-confirm role="alertdialog">
            <slot name="title" /><slot name="description" />
            <button type="button" :disabled="confirmDisabled" @click="$emit('confirm')">{{ confirmLabel }}</button>
          </section>`,
        },
        TransactionRecord: defineComponent({
          props: { tx: { type: Object, required: true }, asButton: { type: Boolean, default: true } },
          setup: (props) => () => h(props.asButton ? 'button' : 'div', { 'data-transaction-id': props.tx.id }),
        }),
      },
    },
  });
}

it('retains rank order, contrast roles and disclosure, and renders the exact passive pair before confirmation', async () => {
  const wrapper = setup({ selectedItem: fixture });
  try {
    const list = wrapper.get('[data-match-list]');
    expect(list.findAll('[data-transaction-id]').map((row) => row.attributes('data-transaction-id'))).toEqual([
      idFor(2),
      idFor(3),
    ]);
    expect(list.get('.text-warning-text.tabular-nums').text()).toBe('61%');
    expect(list.get('.text-success-text.tabular-nums').text()).toBe('88%');
    expect(list.text()).toContain('Rule-based match');
    expect(list.text()).toContain('Synthetic match explanation');
    const link = list
      .findAll('button')
      .filter((button) => button.text() === 'Link')
      .at(1);
    if (!link) throw new Error('Expected the second match action');
    await link.trigger('click');

    const preview = wrapper.get('[data-confirm]');
    expect(
      preview
        .findAll('[data-transaction-id]')
        .map((record) => [record.element.tagName, record.attributes('data-transaction-id')]),
    ).toEqual([
      ['DIV', idFor(1)],
      ['DIV', idFor(3)],
    ]);
    expect(preview.findAll('.text-app-transfer-color').map((account) => account.text())).toEqual([
      'Dompet',
      'Rekening kedua',
    ]);
    expect(preview.get('.text-app-expense-color').text()).toBe('IDR -132.61');
    expect(preview.get('.text-app-income-color').text()).toBe('USD 7.04');
    expect(preview.text()).toContain('16 Apr 2026');
    expect(preview.text()).not.toContain('Rekening pertama');
    expect(wrapper.emitted('link')).toBeUndefined();

    await wrapper.setProps({ actionsDisabled: true });
    expect(preview.get('button').attributes('disabled')).toBeDefined();
    await preview.get('button').trigger('click');
    expect(wrapper.emitted('link')).toBeUndefined();
    await wrapper.setProps({ actionsDisabled: false });
    await preview.get('button').trigger('click');
    expect(wrapper.emitted('link')).toEqual([[{ expenseId: idFor(1), incomeId: idFor(3) }]]);
    expect(wrapper.find('[data-confirm]').exists()).toBe(false);
  } finally {
    wrapper.unmount();
  }
});

it('keeps the no-selection placeholder passive and without any pair preview', () => {
  const wrapper = setup({ selectedItem: null });
  try {
    expect(wrapper.text()).toContain('Select an expense');
    expect(wrapper.find('[data-match-list]').exists()).toBe(false);
    expect(wrapper.find('[data-confirm]').exists()).toBe(false);
    expect(wrapper.emitted('skip')).toBeUndefined();
    expect(wrapper.emitted('link')).toBeUndefined();
  } finally {
    wrapper.unmount();
  }
});
