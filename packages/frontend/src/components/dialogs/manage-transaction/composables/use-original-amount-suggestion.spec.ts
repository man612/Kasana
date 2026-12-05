import { getExchangeRatePair } from '@/api/currencies';
import type { AccountModel, CurrencyModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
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
  return { form, isFormFieldsDisabled, ...result };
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
