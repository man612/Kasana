// @vitest-environment jsdom
import { TRANSACTION_TYPES, type AccountModel, type RecordId, type TransactionModel } from '@bt/shared/types';
import { ACCOUNTS, buildSystemExpenseTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { type PropType, defineComponent, h, nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import type { FormPaymentLeg } from '../types';
import PaymentLegsField from './payment-legs-field.vue';

const validId = (tail: string) => `10abcdef-1234-4abc-8000-${tail.padStart(12, '0')}` as RecordId;
const account = (id: string, name: string, currencyCode: string): AccountModel => ({
  ...ACCOUNTS[0]!,
  id: validId(id),
  name,
  currencyCode,
});
const main = account('11', 'Main Wallet', 'USD');
const secondary = account('12', 'Second Wallet', 'USD');
const spare = account('13', 'Spare Wallet', 'USD');
const euro = account('14', 'EUR Wallet', 'EUR');
const mainTxId = validId('100');
const hiddenAccountId = validId('999');
const linkedTx = buildSystemExpenseTransaction({
  id: validId('104'),
  accountId: hiddenAccountId,
  amount: 18,
  currencyCode: 'USD',
});
const { convert, rates } = vi.hoisted(() => ({
  convert: vi.fn(),
  rates: { value: {} as Record<string, { rate: number }> },
}));
vi.mock('@/composable/data-queries/currencies', async (original) => {
  const { computed } = await import('vue');
  return {
    ...(await original<typeof import('@/composable/data-queries/currencies')>()),
    useExchangeRates: () => ({ convert, ratesMap: computed(() => rates.value) }),
  };
});
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { ref: fixtureRef } = await import('vue');
  return {
    useAccountsStore: defineStore('payment-field-fixture-accounts', () => ({
      accountsRecord: fixtureRef(Object.fromEntries([main, secondary, spare, euro].map((item) => [item.id, item]))),
    })),
  };
});

const dispose: (() => void)[] = [];
afterEach(() => {
  dispose.splice(0).forEach((close) => close());
  convert.mockReset();
  rates.value = {};
});

function setup(config: { initialLegs?: FormPaymentLeg[]; isMainLocked?: boolean; disabled?: boolean } = {}) {
  const selected = ref<AccountModel | null>(main);
  const amount = ref<number | null>(40);
  const legs = ref(config.initialLegs ?? []);
  const history: Array<{ field: string; value: unknown }> = [];
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      en: {
        common: { transactions: { record: { hiddenAccount: 'Hidden account' } } },
        dialogs: {
          manageTransaction: {
            form: {
              amountLabel: 'Leg amount',
              selectAccountPlaceholder: 'Choose an account',
              validation: { required: 'Leg incomplete' },
              paymentLegs: {
                syncedLock: 'Synced lock',
                removeRow: 'Remove row',
                unlink: 'Unlink',
                addAccount: 'Add account',
                linkExisting: 'Link existing',
                chooseAccountFirst: 'Choose account first',
                linkedChangesTitle: 'Linked changes',
                convertedAmountLabel: 'Converted {currency}',
                rateInfo: 'Rate info',
                rateValue: '{from}/{to} {rate}',
                rateFromAmounts: 'From amounts',
                marketRate: 'Market',
                convertedHint: 'Market hint {currency}',
                noMarketRate: 'Enter share for {currency}',
              },
            },
          },
        },
      },
    },
  });

  const entry = ref<InstanceType<typeof PaymentLegsField> | null>(null);
  const Wrapper = defineComponent(
    () => () =>
      h(PaymentLegsField, {
        ref: entry,
        account: selected.value,
        amount: amount.value,
        legs: legs.value,
        mainAccounts: [main, secondary, spare, euro],
        legAccounts: [main, secondary, spare, euro],
        currencyCode: selected.value?.currencyCode,
        transactionType: TRANSACTION_TYPES.expense,
        time: new Date(2026, 11, 12, 12),
        mainTransactionId: mainTxId,
        showLegErrors: true,
        ...(config.isMainLocked !== undefined ? { isMainLocked: config.isMainLocked } : {}),
        ...(config.disabled !== undefined ? { disabled: config.disabled } : {}),
        'onUpdate:account': (value: AccountModel | null) => {
          selected.value = value;
          history.push({ field: 'account', value: value?.id });
        },
        'onUpdate:amount': (value: number | null) => {
          amount.value = value;
          history.push({ field: 'amount', value });
        },
        'onUpdate:legs': (value: FormPaymentLeg[]) => {
          legs.value = value;
          history.push({ field: 'legs', value });
        },
        onMainAmountBlur: () => history.push({ field: 'blur', value: null }),
      }),
  );
  const view = mount(Wrapper, {
    attachTo: document.body,
    global: {
      plugins: [createPinia(), i18n],
      stubs: {
        AccountSelectField: defineComponent({
          props: {
            modelValue: Object as PropType<AccountModel | null>,
            placeholder: String,
            disabled: Boolean,
            accounts: { type: Array as PropType<AccountModel[]>, required: true },
          },
          emits: { 'update:modelValue': (_value: AccountModel | null) => true },
          setup(props, { emit }) {
            return () =>
              h(
                'select',
                {
                  'aria-label': props.placeholder,
                  disabled: props.disabled,
                  value: props.modelValue?.id ?? '',
                  onChange: (event: Event) => {
                    const key = (event.target as HTMLSelectElement).value;
                    emit('update:modelValue', props.accounts.find(({ id }) => id === key) ?? null);
                  },
                },
                [
                  h('option', { value: '' }, props.placeholder),
                  ...props.accounts.map(({ id, name }) => h('option', { value: id }, name)),
                ],
              );
          },
        }),
        FormattedAmountField: defineComponent({
          props: { modelValue: Number, disabled: Boolean, readonly: Boolean },
          emits: { 'update:modelValue': (_value: string) => true, blur: () => true },
          setup(props, { emit, expose }) {
            const input = ref<HTMLInputElement | null>(null);
            expose({ focus: () => input.value?.focus(), select: () => input.value?.select() });
            return () =>
              h('input', {
                ref: input,
                value: props.modelValue ?? '',
                disabled: props.disabled,
                readonly: props.readonly,
                onInput: (event: Event) => emit('update:modelValue', (event.target as HTMLInputElement).value),
                onBlur: () => emit('blur'),
              });
          },
        }),
        ResponsiveTooltip: defineComponent({
          setup(_props, { slots }) {
            return () => h('div', [slots.default?.(), slots.content?.()]);
          },
        }),
        ResponsiveAlertDialog: defineComponent({
          props: { open: Boolean },
          emits: { 'update:open': (_value: boolean) => true, confirm: () => true, cancel: () => true },
          setup(props, { emit }) {
            const close = (decision: 'confirm' | 'cancel') => {
              if (decision === 'confirm') emit('confirm');
              else emit('cancel');
              emit('update:open', false);
            };
            return () =>
              props.open
                ? h('div', { role: 'alertdialog' }, [
                    h('button', { onClick: () => close('confirm') }, 'Confirm remove'),
                    h('button', { onClick: () => close('cancel') }, 'Cancel remove'),
                  ])
                : null;
          },
        }),
        LinkPaymentTransactionsDialog: defineComponent({
          props: { excludeIds: { type: Array as PropType<string[]>, required: true }, maxCount: Number },
          emits: { link: (_value: TransactionModel[]) => true },
          setup(props, { emit }) {
            return () =>
              h('div', [
                h('output', { 'data-test': 'excluded' }, props.excludeIds.join('|')),
                h('button', { onClick: () => emit('link', [linkedTx]) }, 'Select existing transaction'),
              ]);
          },
        }),
      },
    },
  });
  dispose.push(() => view.unmount());
  const rows = () => view.findAll('div.lajur-flow-row').filter((row) => row.find('select').exists());
  const action = (label: string) => view.get(`button[aria-label="${label}"]`);
  const button = (label: string) => view.findAll('button').find((item) => item.text() === label)!;
  return { view, rows, action, button, entry, selected, amount, legs, history };
}

it('preserves created row options, account-before-amount validation and exact numeric intents', async () => {
  const { view, rows, button, legs, history } = setup({
    initialLegs: [{ account: secondary, amount: 10, currencyCode: 'USD' }],
  });
  await button('Add account').trigger('click');
  expect(legs.value[1]).toEqual({ account: null, amount: null });
  expect(
    view
      .get('select')
      .findAll('option')
      .map((option) => option.text()),
  ).not.toContain(secondary.name);
  const pending = rows()[1]!;
  expect(
    pending
      .get('select')
      .findAll('option')
      .map((option) => option.text()),
  ).toEqual(['Choose an account', spare.name, euro.name]);
  expect(pending.get('input[aria-label="Leg amount"]').attributes('readonly')).toBeDefined();
  expect(pending.get('input[aria-label="Leg amount"]').attributes('tabindex')).toBe('-1');
  expect(pending.get('[role=alert]').text()).toBe('Leg incomplete');
  await pending.get('button[aria-label="Choose account first"]').trigger('click');
  expect(pending.get('[role="status"]').text()).toBe('Choose account first');
  expect(history.map(({ field }) => field)).toEqual(['legs']);

  await pending.get('select').setValue(spare.id);
  expect(pending.find('[role="status"]').exists()).toBe(false);
  expect(pending.get('input').attributes('readonly')).toBeUndefined();
  await pending.get('input').setValue('22.5');
  expect(legs.value[1]).toMatchObject({ account: spare, currencyCode: 'USD', amount: 22.5 });
  expect(pending.find('[role=alert]').exists()).toBe(false);
  expect(history.map(({ field }) => field)).toEqual(['legs', 'legs', 'legs']);
});

it('holds a removal until confirmation, promotes only the created part, and keeps the linked DOM row', async () => {
  const created: FormPaymentLeg = {
    transactionId: validId('101'),
    account: secondary,
    amount: 10,
    currencyCode: 'USD',
  };
  const { view, rows, action, button, amount, selected, legs, history } = setup({ initialLegs: [created] });
  await button('Select existing transaction').trigger('click');
  const linked = rows()[1]!;
  const linkedElement = linked.element;
  const linkedPart = {
    transactionId: linkedTx.id,
    account: null,
    accountId: hiddenAccountId,
    amount: 18,
    currencyCode: 'USD',
    isLinked: true,
  };
  expect(legs.value[1]).toEqual(linkedPart);
  expect(view.get('[data-test=excluded]').text()).toBe([mainTxId, created.transactionId, linkedTx.id].join('|'));
  expect(linked.get('select').attributes()).toMatchObject({ disabled: '', 'aria-label': 'Hidden account' });
  expect(linked.get('input').attributes('disabled')).toBeDefined();
  expect(linked.find('button[aria-label="Linked changes"]').exists()).toBe(true);
  expect(linked.find('button[aria-label="Unlink"]').exists()).toBe(true);

  await action('Remove row').trigger('click');
  expect(view.find('[role="alertdialog"]').exists()).toBe(true);
  expect(history.map(({ field }) => field)).toEqual(['legs']);
  await button('Cancel remove').trigger('click');
  expect(selected.value).toEqual(main);
  expect(amount.value).toBe(40);
  expect(rows()[1]!.element).toBe(linkedElement);

  await action('Remove row').trigger('click');
  await button('Confirm remove').trigger('click');
  expect(history.map(({ field }) => field)).toEqual(['legs', 'account', 'amount', 'legs']);
  expect(legs.value).toEqual([linkedPart]);
  expect(selected.value).toEqual(secondary);
  expect(amount.value).toBe(10);
  expect(rows()[0]!.element).toBe(linkedElement);
  expect(action('Remove row').attributes('disabled')).toBeDefined();
});

it('renders retained conversion and fallback rate states, and sends a manual share through the same update', async () => {
  convert.mockReturnValue(null);
  const { rows, legs, history } = setup({
    initialLegs: [{ account: euro, currencyCode: 'EUR', amount: 10, paymentAmount: null }],
  });
  const row = rows()[0]!;
  const share = row.get('input[aria-label="Converted USD"]');
  expect(row.text()).toContain('Enter share for EUR');
  expect(row.get('[role=alert]').text()).toBe('Leg incomplete');
  expect(row.text()).not.toContain('From amounts');

  await share.setValue('4');
  expect(legs.value[0]).toMatchObject({ amount: 10, paymentAmount: 4, isPaymentAmountEdited: true });
  expect(row.text()).toContain('From amounts');
  expect(row.text()).toContain('USD/EUR 2.5000');
  expect(row.text()).not.toContain('Enter share for EUR');
  expect(row.text()).not.toContain('Market hint USD');
  expect(row.find('[role=alert]').exists()).toBe(false);
  expect(history.map(({ field }) => field)).toEqual(['legs']);

  await row.get('input[aria-label="Leg amount"]').setValue('15');
  expect(legs.value[0]).toMatchObject({ amount: 15, paymentAmount: 6, isPaymentAmountEdited: true });
  expect(history.map(({ field }) => field)).toEqual(['legs', 'legs']);
});

it('preserves the primary input focus, select and blur with an auxiliary row present', async () => {
  const { view, entry, history } = setup({ initialLegs: [{ account: secondary, amount: 10, currencyCode: 'USD' }] });
  const primary = view.get<HTMLInputElement>('input[aria-label="Leg amount"]').element;
  entry.value!.focus();
  await nextTick();
  expect(document.activeElement).toBe(primary);
  entry.value!.select();
  expect(primary.selectionStart).toBe(0);
  expect(primary.selectionEnd).toBe(2);
  await view.get('input[aria-label="Leg amount"]').trigger('blur');
  expect(history).toEqual([{ field: 'blur', value: null }]);
});

it('dispatches unlink and remove against the selected auxiliary row without merging into a synced main', async () => {
  const created: FormPaymentLeg = { account: secondary, amount: 10, currencyCode: 'USD' };
  const { amount, legs, history, rows, view, action, button } = setup({ initialLegs: [created], isMainLocked: true });
  const createdElement = rows()[0]!.element;
  expect(action('Synced lock').attributes('aria-label')).toBe('Synced lock');
  expect(view.get('select').attributes('disabled')).toBeDefined();
  expect(view.get('input[aria-label="Leg amount"]').attributes('disabled')).toBeDefined();

  await button('Select existing transaction').trigger('click');
  await action('Unlink').trigger('click');
  expect(history.map(({ field }) => field)).toEqual(['legs']);
  await button('Confirm remove').trigger('click');
  expect(legs.value).toEqual([created]);
  expect(rows()[0]!.element).toBe(createdElement);
  expect(amount.value).toBe(40);
  await action('Remove row').trigger('click');
  await button('Confirm remove').trigger('click');
  expect(legs.value).toEqual([]);
  expect(amount.value).toBe(40);
  expect(history.map(({ field }) => field)).toEqual(['legs', 'legs', 'legs']);
});

it('shows market guidance and prefilled conversion without emitting a write when mounted', async () => {
  rates.value = { USD: { rate: 2 }, EUR: { rate: 1 } };
  convert.mockImplementation(({ amount }: { amount: number }) => amount / 2);
  const { rows, history } = setup({
    initialLegs: [{ account: euro, currencyCode: 'EUR', amount: 10, paymentAmount: 5 }],
  });
  const row = rows()[0]!;
  expect(row.get<HTMLInputElement>('input[aria-label="Converted USD"]').element.value).toBe('5');
  expect(row.text()).toContain('From amounts');
  expect(row.text()).toContain('Market');
  expect(row.text()).toContain('USD/EUR 2.0000');
  expect(row.text()).toContain('Market hint USD');
  expect(row.text()).not.toContain('Enter share for EUR');
  expect(history).toEqual([]);
});
