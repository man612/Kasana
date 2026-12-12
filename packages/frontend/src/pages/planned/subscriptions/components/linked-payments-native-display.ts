import type { LinkedPaymentsCurrencyTotal } from '../linked-payments-summary';

export type LinkedPaymentCurrencyFormatter = (value: number, currencyCode: string) => string;

/** Formatting shared by the overview totals and the ledger's per-year totals. */
export const makeLinkedPaymentsNativeDisplay = (formatAmountByCurrencyCode: LinkedPaymentCurrencyFormatter) => {
  const formatNativeLines = ({ totals }: { totals: LinkedPaymentsCurrencyTotal[] }): string[] =>
    totals.map(({ currencyCode, total }) => formatAmountByCurrencyCode(total, currencyCode));

  // Currencies are never joined with an arithmetic separator: "A + B" claims an
  // addition the app can't perform. The middle dot lists them without that claim.
  const formatNativeList = ({ totals }: { totals: LinkedPaymentsCurrencyTotal[] }): string =>
    formatNativeLines({ totals }).join(' · ');

  return { formatNativeLines, formatNativeList };
};
