import { getExchangeRatePair } from '@/api/currencies';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { useQuery } from '@tanstack/vue-query';
import { format } from 'date-fns';
import { computed, type Ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';
import { canSuggestOriginalAmount, resolveSuggestedOriginalAmount } from '../utils/suggest-original-amount';

const ratePairKeyPrefix = VUE_QUERY_CACHE_KEYS.exchangeRatePair;

export function useOriginalAmountSuggestion({
  form,
  isFormFieldsDisabled,
}: {
  form: Ref<UI_FORM_STRUCT>;
  isFormFieldsDisabled: Readonly<Ref<boolean>>;
}) {
  const isOriginalAmountSuggestVisible = computed(
    () =>
      !isFormFieldsDisabled.value &&
      canSuggestOriginalAmount({
        amount: form.value.amount,
        accountCurrencyCode: form.value.account?.currencyCode,
        originalCurrencyCode: form.value.originalCurrency?.code,
        originalAmount: form.value.originalAmount,
      }),
  );

  const suggestionRateDateStr = computed(() => format(form.value.time, 'yyyy-MM-dd'));

  // Background lookup for the inline hint; failures stay silent (no retry, no notification).
  // Uses the pair endpoint, not `useExchangeRates().convert`: convert only knows the
  // user's linked currencies, and the original currency can be any ISO code.
  const suggestionRateQuery = useQuery({
    queryKey: computed(
      () =>
        [
          ...ratePairKeyPrefix,
          form.value.account?.currencyCode,
          form.value.originalCurrency?.code,
          suggestionRateDateStr.value,
        ] as const,
    ),
    queryFn: ({ queryKey }) => {
      // The key identifies this request even if the form has moved on.
      const [from, to, date] = queryKey.slice(ratePairKeyPrefix.length);
      if (from == null || to == null || date == null) {
        throw new Error('Original amount suggestion requires a currency pair and date');
      }
      return getExchangeRatePair({ from, to, date, silent: true });
    },
    enabled: isOriginalAmountSuggestVisible,
    // Historical rates for a fixed date never change
    staleTime: Infinity,
    retry: false,
  });

  const suggestedOriginalAmount = computed(() => {
    if (!isOriginalAmountSuggestVisible.value) return null;
    const rate = suggestionRateQuery.data.value?.rate;
    if (rate == null) return null;
    return resolveSuggestedOriginalAmount({
      amount: Number(form.value.amount),
      rate,
      currencyDigits: form.value.originalCurrency?.digits,
    });
  });

  const applySuggestedOriginalAmount = () => {
    if (suggestedOriginalAmount.value != null) {
      form.value.originalAmount = suggestedOriginalAmount.value;
    }
  };

  return { isOriginalAmountSuggestVisible, suggestedOriginalAmount, applySuggestedOriginalAmount };
}
