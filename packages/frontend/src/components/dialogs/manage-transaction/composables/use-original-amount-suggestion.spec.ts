import { getExchangeRatePair } from '@/api/currencies';
import type { AccountModel, CurrencyModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useOriginalAmountSuggestion } from './use-original-amount-suggestion';

vi.mock('@/api/currencies', () => ({ getExchangeRatePair: vi.fn() }));
const rate = vi.mocked(getExchangeRatePair);
const cleanups: (() => void)[] = [];
beforeEach(() => rate.mockReset());
afterEach(() => cleanups.splice(0).forEach((cleanup) => cleanup()));

function setup(overrides: Partial<UI_FORM_STRUCT> = {}, disabled = false) {
  const form = ref<UI_FORM_STRUCT>({
    amount: 100,
    account: { currencyCode: 'IDR' } as AccountModel,
    category: null,
    time: new Date(2026, 0, 2),
    paymentType: null,
    type: FORM_TYPES.expense,
    refundedByTxs: null,
    refundsTx: null,
    originalCurrency: { code: 'JPY', digits: 0 } as CurrencyModel,
    originalAmount: null,
    ...overrides,
  });
  const isFormFieldsDisabled = ref(disabled);
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  let result!: ReturnType<typeof useOriginalAmountSuggestion>;
  const wrapper = mount(
    defineComponent({
      setup() {
        result = useOriginalAmountSuggestion({ form, isFormFieldsDisabled });
        return () => null;
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  );
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { form, isFormFieldsDisabled, queryClient, ...result };
}

describe('historical original amount suggestion', () => {
  it('queries the selected date and currency pair and applies a rounded suggestion only on request', async () => {
    rate.mockResolvedValue({ baseCode: 'IDR', quoteCode: 'JPY', date: '2026-01-02T00:00:00Z', rate: 0.017 });
    const s = setup();
    await vi.waitFor(() => expect(s.suggestedOriginalAmount.value).toBe(2));
    expect(rate).toHaveBeenCalledExactlyOnceWith({ from: 'IDR', to: 'JPY', date: '2026-01-02', silent: true });
    expect(s.form.value.originalAmount).toBeNull();
    s.applySuggestedOriginalAmount();
    expect(s.form.value.originalAmount).toBe(2);
    expect(s.isOriginalAmountSuggestVisible.value).toBe(false);
  });
  it('does not request rates when an explicit amount is already present', () => {
    const s = setup({ originalAmount: 0 });
    expect(s.isOriginalAmountSuggestVisible.value).toBe(false);
    expect(rate).not.toHaveBeenCalled();
  });
  it('does not fetch on a disabled form', () => {
    const s = setup({}, true);
    expect(s.isOriginalAmountSuggestVisible.value).toBe(false);
    expect(rate).not.toHaveBeenCalled();
  });
  it('keeps the hint tied to the current date and pair when an older request finishes last', async () => {
    const oldRate = Promise.withResolvers<Awaited<ReturnType<typeof getExchangeRatePair>>>();
    const currentRate = Promise.withResolvers<Awaited<ReturnType<typeof getExchangeRatePair>>>();
    rate.mockReturnValueOnce(oldRate.promise).mockReturnValueOnce(currentRate.promise);
    const s = setup();
    await vi.waitFor(() =>
      expect(rate).toHaveBeenNthCalledWith(1, { from: 'IDR', to: 'JPY', date: '2026-01-02', silent: true }),
    );

    s.form.value.time = new Date(2026, 0, 3);
    s.form.value.originalCurrency = { code: 'USD', digits: 2 } as CurrencyModel;
    await vi.waitFor(() =>
      expect(rate).toHaveBeenNthCalledWith(2, { from: 'IDR', to: 'USD', date: '2026-01-03', silent: true }),
    );
    expect(s.suggestedOriginalAmount.value).toBeNull();

    currentRate.resolve({ baseCode: 'IDR', quoteCode: 'USD', date: '2026-01-03T00:00:00Z', rate: 0.0123 });
    await vi.waitFor(() => expect(s.suggestedOriginalAmount.value).toBe(1.23));
    oldRate.resolve({ baseCode: 'IDR', quoteCode: 'JPY', date: '2026-01-02T00:00:00Z', rate: 0.11 });
    await flushPromises();
    expect(s.suggestedOriginalAmount.value).toBe(1.23);
    expect(s.queryClient.getQueryData(['currencies', 'rate-pair', 'IDR', 'USD', '2026-01-03'])).toMatchObject({
      rate: 0.0123,
    });
    expect(s.form.value.originalAmount).toBeNull();
    s.applySuggestedOriginalAmount();
    expect(s.form.value.originalAmount).toBe(1.23);
    expect(rate).toHaveBeenCalledTimes(2);
  });
  it('does not overwrite manual edits when a pending lookup resolves', async () => {
    const pending = Promise.withResolvers<Awaited<ReturnType<typeof getExchangeRatePair>>>();
    rate.mockReturnValueOnce(pending.promise);
    const s = setup();
    await vi.waitFor(() => expect(rate).toHaveBeenCalledTimes(1));
    s.form.value.originalAmount = 99;
    pending.resolve({ baseCode: 'IDR', quoteCode: 'JPY', date: '2026-01-02T00:00:00Z', rate: 0.017 });
    await pending.promise;
    s.applySuggestedOriginalAmount();
    expect(s.form.value.originalAmount).toBe(99);
    expect(s.suggestedOriginalAmount.value).toBeNull();
  });
});
