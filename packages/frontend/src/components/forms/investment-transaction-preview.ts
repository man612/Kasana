import { loadExchangeRatesForDate } from '@/api/currencies';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { type SettlementMode, calculateSettlementPreview } from '@/common/utils/settlement-preview';
import { INVESTMENT_TRANSACTION_CATEGORY, type CurrencyModel } from '@bt/shared/types';
import { useQuery } from '@tanstack/vue-query';
import { format } from 'date-fns';
import { type Ref, computed } from 'vue';

interface PricingInput {
  type: { value: INVESTMENT_TRANSACTION_CATEGORY };
  price: string;
  fees: string;
  date: Date;
  settlementCurrency: CurrencyModel | null;
  settlementAmount: string;
  settlementFees: string;
  settlementRate: string;
}

export interface InvestmentSettlementPreviewData {
  rateOnly: boolean;
  fee: number;
  feeStr: string;
  rate: string;
  currency: string;
}

/** Read-only cash/FX projection; neither its query response nor its display rounding authorizes a transaction. */
export function useInvestmentTransactionPreview({
  form,
  transactionQuantity,
  useSettlement,
  settlementMode,
  securityCurrencyCode,
}: {
  form: Readonly<PricingInput>;
  transactionQuantity: Readonly<Ref<string | null>>;
  useSettlement: Readonly<Ref<boolean>>;
  settlementMode: Readonly<Ref<SettlementMode>>;
  securityCurrencyCode: Readonly<Ref<string | null>>;
}) {
  const basicCashAmount = computed(() => {
    if (!transactionQuantity.value || form.price === '' || useSettlement.value) return null;
    const gross = Number(transactionQuantity.value) * Number(form.price);
    const fees = Number(form.fees);
    if (!Number.isFinite(gross) || !Number.isFinite(fees)) return null;
    if (form.type.value === INVESTMENT_TRANSACTION_CATEGORY.buy) return -(gross + fees);
    if (form.type.value === INVESTMENT_TRANSACTION_CATEGORY.sell) return gross - fees;
    return null;
  });

  const isCrossCurrency = computed(
    () =>
      useSettlement.value &&
      !!form.settlementCurrency &&
      !!securityCurrencyCode.value &&
      form.settlementCurrency.code !== securityCurrencyCode.value,
  );

  const isCashReceived = computed(() =>
    (
      [
        INVESTMENT_TRANSACTION_CATEGORY.sell,
        INVESTMENT_TRANSACTION_CATEGORY.dividend,
      ] as INVESTMENT_TRANSACTION_CATEGORY[]
    ).includes(form.type.value as INVESTMENT_TRANSACTION_CATEGORY),
  );

  // Drives the "Auto" mode preview only. The backend re-fetches authoritatively.
  const transactionDateStr = computed(() => format(form.date, 'yyyy-MM-dd'));
  const marketRatesEnabled = computed(() => isCrossCurrency.value && settlementMode.value === 'auto');
  const marketRatesQuery = useQuery({
    queryKey: computed(() => [...VUE_QUERY_CACHE_KEYS.exchangeRatesForDate, transactionDateStr.value]),
    queryFn: () => loadExchangeRatesForDate(transactionDateStr.value),
    enabled: marketRatesEnabled,
    // Historical market rates for a fixed date never change
    staleTime: Infinity,
  });

  // Stored rates are USD-pivoted (1 USD = N units), so the security→settlement
  // cross-rate is the ratio of the two USD legs.
  const RATES_PIVOT_CURRENCY = 'USD';
  const marketRate = computed<number | null>(() => {
    if (!isCrossCurrency.value || !securityCurrencyCode.value || !form.settlementCurrency) return null;
    const rates = marketRatesQuery.data.value;
    if (!rates) return null;

    const findUsdRate = (code: string): number | null => {
      if (code === RATES_PIVOT_CURRENCY) return 1;
      return rates.find((r) => r.baseCode === RATES_PIVOT_CURRENCY && r.quoteCode === code)?.rate ?? null;
    };

    const usdToSecurity = findUsdRate(securityCurrencyCode.value);
    const usdToSettlement = findUsdRate(form.settlementCurrency.code);
    if (!usdToSecurity || !usdToSettlement) return null;

    return usdToSettlement / usdToSecurity;
  });

  const settlementPreview = computed(() => {
    if (!isCrossCurrency.value) return null;
    return calculateSettlementPreview({
      isCashIn: isCashReceived.value,
      quantity: transactionQuantity.value ?? '',
      price: form.price,
      totalCash: form.settlementAmount,
      mode: settlementMode.value,
      fee: form.settlementFees,
      rate: settlementMode.value === 'auto' ? (marketRate.value ?? undefined) : form.settlementRate,
    });
  });

  const isPreviewLoading = computed(() => settlementMode.value === 'auto' && marketRatesQuery.isLoading.value);
  const isMarketRateErrored = computed(
    () => settlementMode.value === 'auto' && marketRatesEnabled.value && marketRatesQuery.isError.value,
  );
  const isMarketRateMissing = computed(
    () =>
      settlementMode.value === 'auto' &&
      marketRatesEnabled.value &&
      !marketRatesQuery.isLoading.value &&
      !marketRatesQuery.isError.value &&
      marketRate.value === null,
  );

  const previewData = computed<InvestmentSettlementPreviewData | null>(() => {
    const preview = settlementPreview.value;
    if (!preview || !form.settlementCurrency) return null;
    return {
      rateOnly: settlementMode.value === 'fee',
      fee: preview.fee,
      feeStr: preview.fee.toFixed(2),
      rate: preview.rate.toFixed(4),
      currency: form.settlementCurrency.code,
    };
  });
  return {
    basicCashAmount,
    isCrossCurrency,
    isCashReceived,
    isPreviewLoading,
    isMarketRateErrored,
    isMarketRateMissing,
    previewData,
  };
}
