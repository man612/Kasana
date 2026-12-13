import type { MsMoneyParseTransaction, MsMoneyParseTransfer } from '@bt/shared/types';

/** Read-only transaction counts for the MS Money review screen, not an execution row plan. */
export function projectMsMoneyTransactionCounts({
  transactions,
  skippedAccounts,
  includeVoidedTransactions,
}: {
  transactions: readonly MsMoneyParseTransaction[];
  skippedAccounts: ReadonlySet<string>;
  includeVoidedTransactions: boolean;
}) {
  const includedTransactions = transactions.filter(
    (row) => !skippedAccounts.has(row.accountName) && (includeVoidedTransactions || !row.isVoid),
  );

  return {
    includedTransactionsCount: includedTransactions.length,
    // The opt-in shows how many voided rows could be kept, even while the checkbox is off.
    includedVoidedCount: transactions.filter((row) => row.isVoid && !skippedAccounts.has(row.accountName)).length,
    outOfWalletCount: includedTransactions.filter((row) => row.outOfWallet).length,
  };
}

/** A transfer counts once and requires both accounts to be included. */
export function countMsMoneyReviewTransfers({
  transfers,
  skippedAccounts,
}: {
  transfers: readonly MsMoneyParseTransfer[];
  skippedAccounts: ReadonlySet<string>;
}): number {
  return transfers.filter(
    (row) => !skippedAccounts.has(row.sourceAccountName) && !skippedAccounts.has(row.destinationAccountName),
  ).length;
}
