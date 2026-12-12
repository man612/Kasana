import type { BudgetBakersWalletParseResult } from '@bt/shared/types';

/** Count account-eligible Wallet rows for display only, before subtracting marked duplicates. */
export function countWalletReviewRows({
  parsedResult,
  skippedAccountNames,
}: {
  parsedResult: Pick<BudgetBakersWalletParseResult, 'transactions' | 'transfers'> | null;
  skippedAccountNames: readonly string[];
}) {
  const skipped = new Set(skippedAccountNames);
  let transactions = 0;
  let transfers = 0;
  let outOfWallet = 0;

  parsedResult?.transactions.forEach((row) => {
    if (skipped.has(row.accountName)) return;
    transactions += 1;
    // Unpaired transfer legs are a subset of transaction rows, not extra rows.
    if (row.outOfWallet) outOfWallet += 1;
  });

  parsedResult?.transfers.forEach((row) => {
    // A pair counts once and needs both endpoints.
    if (!skipped.has(row.sourceAccountName) && !skipped.has(row.destinationAccountName)) transfers += 1;
  });

  return { transactions, transfers, outOfWallet };
}
