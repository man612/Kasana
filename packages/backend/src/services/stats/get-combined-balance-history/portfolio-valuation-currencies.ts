import type { CurrentBalanceRow, SecurityRow, TransactionRow, TransferRow } from './types';

/**
 * FX coverage for already-scoped portfolio rows. Prices use security currency;
 * cash uses settlement, both transfer legs, and direct-write balance currencies.
 * Keep first-seen order and do not filter by amount or date: callers own scope,
 * fetch bounds, the base/USD pivot, and fallback policy.
 */
export const collectPortfolioValuationCurrencyCodes = ({
  securities,
  transactions,
  portfolioTransfers,
  currentBalances,
}: {
  securities: readonly Pick<SecurityRow, 'currencyCode'>[];
  transactions: readonly Pick<TransactionRow, 'settlementCurrencyCode'>[];
  portfolioTransfers: readonly Pick<TransferRow, 'currencyCode' | 'toCurrencyCode'>[];
  currentBalances: readonly Pick<CurrentBalanceRow, 'currencyCode'>[];
}): string[] => {
  const cashCurrencyCodes: string[] = [];
  for (const tx of transactions) cashCurrencyCodes.push(tx.settlementCurrencyCode);
  for (const transfer of portfolioTransfers) {
    cashCurrencyCodes.push(transfer.currencyCode);
    if (transfer.toCurrencyCode) cashCurrencyCodes.push(transfer.toCurrencyCode);
  }
  for (const balance of currentBalances) cashCurrencyCodes.push(balance.currencyCode);
  return [...new Set([...securities.map((security) => security.currencyCode), ...cashCurrencyCodes])];
};
