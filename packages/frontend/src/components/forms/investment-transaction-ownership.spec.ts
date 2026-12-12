import DateField from '@/components/fields/date-field.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { PillTabs } from '@/components/lib/ui/pill-tabs';
import { type CurrencyModel, type ExchangeRatesModel, INVESTMENT_TRANSACTION_CATEGORY } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import InvestmentTransactionForm from './investment-transaction-form.vue';

const mocks = vi.hoisted(() => ({
  rates: vi.fn<(date: string) => Promise<ExchangeRatesModel[] | null>>(),
  create: vi.fn(),
  notify: vi.fn(),
}));
const currency = (code: string): CurrencyModel => ({ currency: code, digits: 2, number: 0, code, isDisabled: false });
const usd = currency('USD');
const idr = currency('IDR');
const eur = currency('EUR');
const security = { value: 'synthetic-usd-security', label: 'Synthetic USD security', currencyCode: 'USD' };
const bei = { value: 'synthetic-bei-security', label: 'Synthetic BEI security', currencyCode: 'IDR', isBeiStock: true };
const portfolioId = 'synthetic-portfolio';
const date = new Date(2026, 0, 2, 12, 0);

vi.mock('@/api/currencies', () => ({ loadExchangeRatesForDate: mocks.rates }));
vi.mock('@/stores/currencies', () => ({ useCurrenciesStore: () => ({ systemCurrencies: [idr, usd, eur] }) }));
vi.mock('@/composable/formatters', () => ({
  useCurrencyName: () => ({ formatCurrencyLabel: ({ code }: { code: string }) => code }),
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: (value: number, code: string) => `${code}:${value}` }),
}));
vi.mock('@/composable/use-linked-currency-group', () => ({ useLinkedCurrencyGroup: () => [] }));
vi.mock('@/composable/data-queries/investment-transactions', async () => {
  const { ref } = await import('vue');
  return { useCreateInvestmentTransaction: () => ({ mutateAsync: mocks.create, isPending: ref(false) }) };
});
vi.mock('@/components/notification-center', () => ({
  NotificationType: { success: 'success', error: 'error' },
  useNotificationCenter: () => ({ addNotification: mocks.notify }),
}));

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));
beforeEach(() => {
  vi.resetAllMocks();
  mocks.rates.mockResolvedValue([]);
  mocks.create.mockResolvedValue(undefined);
});

type Security = typeof security | typeof bei;
function fixture(locked: Security | null = security, { nativeInput = false } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = mount(InvestmentTransactionForm, {
    attachTo: nativeInput ? document.body : undefined,
    props: { portfolioId, securities: [security, bei], securityId: locked?.value, formId: 'synthetic-investment' },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient }],
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              forms: {
                investmentTransaction: {
                  settlement: {
                    previewRate: 'rate:{rate}',
                    previewFee: 'fee:{fee} {currency} at {rate}',
                  },
                },
              },
            },
          },
        }),
      ],
      stubs: {
        FormattedAmountField: true,
        InputField: !nativeInput,
        SelectField: true,
        DateField: true,
        TextareaField: true,
        Checkbox: true,
        PillTabs: true,
      },
    },
  });
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  const byLabel = (suffix: string) =>
    wrapper
      .findAllComponents({ name: 'SelectField' })
      .concat(
        wrapper.findAllComponents({ name: 'InputField' }),
        wrapper.findAllComponents({ name: 'FormattedAmountField' }),
      )
      .find((field) => field.props('label')?.includes(suffix));
  const field = (name: string) => {
    const match = byLabel(name);
    if (!match) throw new Error(`No synthetic control for ${name}`);
    return match;
  };
  const set = async (name: string, value: unknown) => {
    field(name).vm.$emit('update:modelValue', value);
    await nextTick();
  };
  const type = async (value: INVESTMENT_TRANSACTION_CATEGORY) => {
    const choice = field('.typeLabel');
    choice.vm.$emit(
      'update:modelValue',
      choice.props('values').find((option: { value: string }) => option.value === value),
    );
    await nextTick();
  };
  const dates = async () => {
    wrapper.getComponent(DateField).vm.$emit('update:modelValue', date);
    await nextTick();
  };
  const activate = async () => {
    wrapper.getComponent(Checkbox).vm.$emit('update:modelValue', true);
    await nextTick();
  };
  const tab = async (value: string) => {
    const tabs = wrapper
      .findAllComponents(PillTabs)
      .find((control) => control.props('items').some((item: { value: string }) => item.value === value));
    if (!tabs) throw new Error('No synthetic tab');
    tabs.vm.$emit('update:modelValue', value);
    await nextTick();
  };
  const submit = async () => {
    await wrapper.get('form').trigger('submit');
    await flushPromises();
  };
  return { wrapper, field, byLabel, set, type, dates, activate, tab, submit };
}

describe('investment form preview is distinct from the accepted transaction', () => {
  it('preserves BEI lot conversion and rejects fractional lots before submitting IDR per-share price, fee and full date', async () => {
    const { wrapper, field, set, dates, tab, submit } = fixture(bei);
    expect(wrapper.get('form').attributes('id')).toBe('synthetic-investment');
    expect(wrapper.findAllComponents({ name: 'SelectField' })).toHaveLength(1);
    await tab('lots');
    await set('.quantityLots', '1.25');
    expect(field('.quantityLots').props('errorMessage')).toContain('.invalidLots');
    await set('.pricePerShare', 10.25);
    await set('.feesLabel', 1.5);
    await dates();
    await submit();
    expect(mocks.create).not.toHaveBeenCalled();

    await set('.quantityLots', '2');
    expect(wrapper.text()).toContain('IDR:-2051.5');
    expect(mocks.rates).not.toHaveBeenCalled();
    expect(mocks.create).not.toHaveBeenCalled();
    await submit();
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith({
      portfolioId,
      category: INVESTMENT_TRANSACTION_CATEGORY.buy,
      securityId: bei.value,
      quantity: '200',
      price: '10.25',
      date: date.toISOString(),
      fees: '1.5',
    });
    expect(wrapper.emitted('success')).toHaveLength(1);
  });

  it('does not write a negative basic cash sale, and keeps price/fee/note distinct on accepted sale', async () => {
    const { wrapper, set, type, dates, submit } = fixture();
    await type(INVESTMENT_TRANSACTION_CATEGORY.sell);
    await set('.quantityLabel', '2');
    await set('.priceLabel', '100');
    await set('.feesLabel', '201');
    expect(wrapper.text()).toContain('USD:-1');
    await submit();
    expect(mocks.create).not.toHaveBeenCalled();

    await set('.feesLabel', '4');
    await dates();
    wrapper.findComponent({ name: 'TextareaField' }).vm.$emit('update:modelValue', '  synthetic note  ');
    await nextTick();
    expect(wrapper.text()).toContain('USD:196');
    expect(mocks.create).not.toHaveBeenCalled();
    await submit();
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith({
      portfolioId,
      category: INVESTMENT_TRANSACTION_CATEGORY.sell,
      securityId: security.value,
      quantity: '2',
      price: '100',
      date: date.toISOString(),
      fees: '4',
      name: 'synthetic note',
    });
    expect(mocks.rates).not.toHaveBeenCalled();
  });

  it.each([
    { mode: 'fee', direction: INVESTMENT_TRANSACTION_CATEGORY.buy, total: '187', preview: 'rate:0.9200' },
    { mode: 'rate', direction: INVESTMENT_TRANSACTION_CATEGORY.sell, total: '183', preview: 'fee:5.00 EUR at 0.9400' },
    { mode: 'auto', direction: INVESTMENT_TRANSACTION_CATEGORY.buy, total: '186', preview: 'fee:2.00 EUR at 0.9200' },
  ] as const)('$mode FX preview uses the retained cash sign; only mode-specific input is transmitted', async (row) => {
    const { wrapper, field, set, type, dates, activate, tab, submit, byLabel } = fixture();
    const rateFetch = Promise.withResolvers<ExchangeRatesModel[]>();
    mocks.rates.mockReturnValue(rateFetch.promise);
    await type(row.direction);
    await dates();
    await set('.quantityLabel', '2');
    await set('.priceLabel', '100');
    await set('.feesLabel', '77'); // This non-settlement fee must not leak into a settlement request.
    await activate();
    expect(field('.settlement.currencyLabel').props('modelValue')).toEqual(usd);
    expect(wrapper.find('[data-test="settlement-preview-box"]').exists()).toBe(false);
    expect(byLabel('.feesLabel')).toBeUndefined();
    await set('.settlement.currencyLabel', eur);
    await set(
      row.direction === INVESTMENT_TRANSACTION_CATEGORY.sell
        ? '.settlement.totalReceivedLabel'
        : '.settlement.totalPaidLabel',
      row.total,
    );
    await tab(row.mode);
    if (row.mode === 'fee') await set('.settlement.feeLabel', '3');
    if (row.mode === 'rate') {
      await submit();
      expect(mocks.create).not.toHaveBeenCalled();
      await set('.settlement.rateLabel', '0.94');
    }
    if (row.mode === 'auto') {
      await vi.waitFor(() => expect(wrapper.find('[data-test="preview-skeleton"]').exists()).toBe(true));
      expect(mocks.rates).toHaveBeenCalledExactlyOnceWith('2026-01-02');
      rateFetch.resolve([{ baseCode: 'USD', quoteCode: 'EUR', rate: 0.92 }]);
    }
    await vi.waitFor(() => expect(wrapper.get('[data-test="settlement-preview"]').text()).toContain(row.preview));
    expect(mocks.create).not.toHaveBeenCalled();
    if (row.mode !== 'auto') expect(mocks.rates).not.toHaveBeenCalled();
    await submit();
    const modeFields =
      row.mode === 'fee' ? { settlementFees: '3' } : row.mode === 'rate' ? { settlementRate: '0.94' } : {};
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith({
      portfolioId,
      category: row.direction,
      securityId: security.value,
      quantity: '2',
      price: '100',
      date: date.toISOString(),
      fees: '0',
      settlementCurrencyCode: 'EUR',
      settlementAmount: row.total,
      ...modeFields,
    });
    expect(wrapper.emitted('success')).toHaveLength(1);
  });

  it.each([
    { state: 'error', label: '.previewFetchFailed' },
    { state: 'missing', label: '.previewUnavailable' },
  ] as const)('shows the historical market $state without producing an implied write', async ({ state, label }) => {
    const { wrapper, set, dates, activate, tab } = fixture();
    if (state === 'error') mocks.rates.mockRejectedValueOnce(new Error('Synthetic history unavailable'));
    else mocks.rates.mockResolvedValueOnce([]);
    await dates();
    await set('.quantityLabel', '2');
    await set('.priceLabel', '100');
    await activate();
    await set('.settlement.currencyLabel', eur);
    await set('.settlement.totalPaidLabel', '186');
    await tab('auto');
    await vi.waitFor(() => expect(wrapper.get('[data-test="settlement-preview-box"]').text()).toContain(label));
    expect(wrapper.find('[data-test="settlement-preview"]').exists()).toBe(false);
    expect(mocks.rates).toHaveBeenCalledExactlyOnceWith('2026-01-02');
    expect(mocks.create).not.toHaveBeenCalled();
    expect(wrapper.emitted('success')).toBeUndefined();
  });

  it('retains manual mode inputs across switches and a same-currency detour; only the final mode sends fields', async () => {
    const { wrapper, field, set, byLabel, tab, dates, activate, submit } = fixture();
    await dates();
    await set('.quantityLabel', '2');
    await set('.priceLabel', '100');
    await activate();
    await set('.settlement.currencyLabel', eur);
    await set('.settlement.totalPaidLabel', '191');
    await set('.settlement.feeLabel', '3');
    await tab('rate');
    expect(byLabel('.settlement.feeLabel')).toBeUndefined();
    field('.settlement.rateLabel').vm.$emit('blur');
    await nextTick();
    expect(field('.settlement.rateLabel').props('errorMessage')).toBeTruthy();
    await set('.settlement.rateLabel', '0.94');

    await tab('fee');
    expect(field('.settlement.feeLabel').props('modelValue')).toBe('3');
    expect(byLabel('.settlement.rateLabel')).toBeUndefined();
    await set('.settlement.currencyLabel', usd);
    expect(wrapper.find('[data-test="settlement-preview-box"]').exists()).toBe(false);
    expect(byLabel('.settlement.feeLabel')).toBeUndefined();
    await set('.settlement.currencyLabel', eur);
    expect(field('.settlement.feeLabel').props('modelValue')).toBe('3');
    await tab('rate');
    expect(field('.settlement.rateLabel').props('modelValue')).toBe('0.94');
    expect(mocks.rates).not.toHaveBeenCalled();
    expect(mocks.create).not.toHaveBeenCalled();

    await submit();
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith({
      portfolioId,
      category: INVESTMENT_TRANSACTION_CATEGORY.buy,
      securityId: security.value,
      quantity: '2',
      price: '100',
      date: date.toISOString(),
      fees: '0',
      settlementCurrencyCode: 'EUR',
      settlementAmount: '191',
      settlementRate: '0.94',
    });
    expect(wrapper.find('[data-test="settlement-preview-box"]').exists()).toBe(false);
    expect(wrapper.emitted('success')).toHaveLength(1);
  });

  it('keeps same-currency settlement on the no-market path with no FX payload fields', async () => {
    const { wrapper, set, dates, activate, submit } = fixture();
    await dates();
    await set('.quantityLabel', '1');
    await set('.priceLabel', '30');
    await activate();
    await set('.settlement.totalPaidLabel', '31');
    expect(wrapper.find('[data-test="settlement-preview-box"]').exists()).toBe(false);
    expect(wrapper.text()).toContain('.sameCurrencyFeeHint');
    expect(mocks.rates).not.toHaveBeenCalled();
    expect(mocks.create).not.toHaveBeenCalled();
    await submit();
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith({
      portfolioId,
      category: INVESTMENT_TRANSACTION_CATEGORY.buy,
      securityId: security.value,
      quantity: '1',
      price: '30',
      date: date.toISOString(),
      fees: '0',
      settlementCurrencyCode: 'USD',
      settlementAmount: '31',
    });
  });
});

it('keeps the native quantity field and focus while lot modes or security context reset the draft', async () => {
  const { wrapper, field, tab, type } = fixture(bei, { nativeInput: true });
  const quantity = wrapper.get<HTMLInputElement>(
    'input[placeholder="forms.investmentTransaction.quantityPlaceholder"]',
  );
  quantity.element.focus();
  expect(document.activeElement).toBe(quantity.element);

  await quantity.setValue('3.25');
  await tab('lots');
  expect(quantity.element.value).toBe('');
  expect(field('.quantityLots').props('modelValue')).toBe('');
  expect(document.activeElement).toBe(quantity.element);
  await quantity.setValue('2');
  await type(INVESTMENT_TRANSACTION_CATEGORY.sell);
  expect(field('.quantityLots').props('modelValue')).toBe(2);
  expect(quantity.element.value).toBe('2');
  await type(INVESTMENT_TRANSACTION_CATEGORY.dividend);
  expect(wrapper.findAllComponents(PillTabs)).toHaveLength(0);
  expect(field('.quantityLabel').props('modelValue')).toBe('');
  expect(document.activeElement).toBe(quantity.element);

  await type(INVESTMENT_TRANSACTION_CATEGORY.buy);
  await tab('lots');
  await quantity.setValue('5');
  await wrapper.setProps({ securityId: security.value });
  expect(wrapper.findAllComponents(PillTabs)).toHaveLength(0);
  expect(field('.quantityLabel').props('modelValue')).toBe('');
  expect(wrapper.get('input[placeholder="forms.investmentTransaction.quantityPlaceholder"]').element).toBe(
    quantity.element,
  );
  expect(document.activeElement).toBe(quantity.element);
  expect(mocks.rates).not.toHaveBeenCalled();
  expect(mocks.create).not.toHaveBeenCalled();
});
