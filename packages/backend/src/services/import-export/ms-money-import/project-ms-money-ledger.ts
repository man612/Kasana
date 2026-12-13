import {
  MS_MONEY_MAX_ROWS,
  type MsMoneyParseAccount,
  type MsMoneyParseCategory,
  type MsMoneyParsePayee,
  type MsMoneyParseResult,
  type MsMoneyParseTransaction,
  type MsMoneyParseTransfer,
  TRANSACTION_TYPES,
} from '@bt/shared/types';

type ReadMoneyTable = <Row>({ name, columns }: { name: string; columns?: string[] }) => Row[];
type RowWarnings = {
  counterpartNotImported: number;
  droppedForRowLimit: number;
  datelessRows: number;
  unreadableAmountRows: number;
  orphanRows: number;
};

/** Bit 21 of `TRN.grftt` marks a row voided in Money. */
const VOID_FLAG = 0x200000;

/** Money writes -1 rather than null for "no payee". */
const NO_PAYEE = -1;

/** `TRN.cs` — Money's cleared state. 2 means reconciled against a statement. */
const CLEARED_STATE_RECONCILED = 2;

interface TrnRow {
  htrn: number;
  hacct: number | null;
  /** Counterpart account when the row is one leg of a transfer. */
  hacctLink: number | null;
  dt: Date | null;
  amt: string | number | null;
  hcat: number | null;
  lHpay: number | null;
  mMemo: string | null;
  szId: string | null;
  cs: number | null;
  grftt: number | null;
}
/**
 * Money stores amounts in a fixed-point currency column; the reader hands them
 * back as decimal strings to avoid float drift. Null means the column held
 * nothing readable — the row is skipped rather than imported at 0, which would
 * post a real transaction that moves none of the money the row carried.
 */
export function readAmount({ value }: { value: string | number | null | undefined }): number | null {
  if (value == null) return null;
  // `Number('')` is 0, so an empty cell has to be rejected before the cast.
  if (typeof value === 'string' && value.trim() === '') return null;
  const parsed = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

/** Money dates are plain calendar days; anchor them to UTC midnight. */
function toIsoDate({ value }: { value: Date | null | undefined }): string | null {
  if (!(value instanceof Date) || Number.isNaN(value.getTime())) return null;
  return value.toISOString();
}

/**
 * Projects the related MS Money ledger rows into one preview. Transfer pairing,
 * row identity, the combined cap and display aggregates must describe the same
 * emitted rows, so transport/format diagnostics do not own any of those decisions.
 */
export function projectMsMoneyLedger({
  readTable,
  accountById,
  knownAcctIds,
  categoryIndex,
  payeeById,
}: {
  readTable: ReadMoneyTable;
  accountById: Map<number, MsMoneyParseAccount>;
  knownAcctIds: Set<number>;
  categoryIndex: Map<number, { fullName: string; name: string; groupName: string | null }>;
  payeeById: Map<number, string>;
}): Omit<MsMoneyParseResult, 'warnings' | 'encryption'> & { rowWarnings: RowWarnings } {
  // Split children are imported individually; their parents only hold the total.
  const splitParentIds = new Set<number>();
  const splitChildIds = new Set<number>();
  for (const row of readTable<{ htrn: number | null; htrnParent: number | null }>({
    name: 'TRN_SPLIT',
    columns: ['htrn', 'htrnParent'],
  })) {
    if (row.htrnParent != null) splitParentIds.add(row.htrnParent);
    if (row.htrn != null) splitChildIds.add(row.htrn);
  }

  // --- transactions ---------------------------------------------------------
  const trnRows = readTable<TrnRow>({
    name: 'TRN',
    columns: ['htrn', 'hacct', 'hacctLink', 'dt', 'amt', 'hcat', 'lHpay', 'mMemo', 'szId', 'cs', 'grftt'],
  });
  const trnById = new Map(trnRows.map((row) => [row.htrn, row]));

  let orphanRows = 0;

  /** Rows that survive filtering and are eligible to become transactions. */
  const eligible: TrnRow[] = [];
  /** Voided rows on importable accounts. Held apart from `eligible` so they are
   *  invisible to the transfer loop: a voided pair stays two standalone rows. */
  const voided: TrnRow[] = [];
  for (const row of trnRows) {
    if (splitParentIds.has(row.htrn)) continue;

    const onImportableAccount = row.hacct != null && accountById.has(row.hacct);

    if ((row.grftt ?? 0) & VOID_FLAG) {
      // A voided row on an account this importer skipped has nowhere to land;
      // the account-type warning already accounts for it.
      if (onImportableAccount) voided.push(row);
      continue;
    }
    if (!onImportableAccount) {
      // A row on an account this importer skipped is already covered by the
      // account-type warning, so only a reference ACCT cannot resolve is an orphan.
      if (row.hacct == null || !knownAcctIds.has(row.hacct)) orphanRows += 1;
      continue;
    }
    eligible.push(row);
  }

  const eligibleIds = new Set(eligible.map((row) => row.htrn));

  /** Both loops below already filtered to importable accounts, so a miss here
   *  means the file contradicts itself — the row is skipped, not crashed on. */
  const accountFor = ({ row }: { row: TrnRow }) => (row.hacct == null ? undefined : accountById.get(row.hacct));

  // --- emitted rows ---------------------------------------------------------
  // A transfer and a standalone transaction each use one slot. Transfers are
  // considered first, and the two output arrays share the same preview ceiling.
  const transactions: MsMoneyParseTransaction[] = [];
  const transfers: MsMoneyParseTransfer[] = [];
  const categoryCounts = new Map<string, number>();
  const payeeCounts = new Map<string, number>();
  let droppedForRowLimit = 0;
  let datelessRows = 0;
  let unreadableAmountRows = 0;
  const rowBudgetLeft = () => transactions.length + transfers.length < MS_MONEY_MAX_ROWS;

  // --- transfers ------------------------------------------------------------
  // Money links the two legs explicitly, so no amount/date matching is needed.
  const consumedByTransfer = new Set<number>();
  const rowIndexById = new Map<number, number>();
  let nextRowIndex = 0;
  const claimRowIndex = (htrn: number) => {
    const existing = rowIndexById.get(htrn);
    if (existing !== undefined) return existing;
    const index = nextRowIndex++;
    rowIndexById.set(htrn, index);
    return index;
  };

  for (const link of readTable<{ htrnFrom: number | null; htrnLink: number | null }>({
    name: 'TRN_XFER',
    columns: ['htrnFrom', 'htrnLink'],
  })) {
    if (link.htrnFrom == null || link.htrnLink == null) continue;

    const first = trnById.get(link.htrnFrom);
    const second = trnById.get(link.htrnLink);
    if (!first || !second) continue;

    const firstEligible = eligibleIds.has(first.htrn);
    const secondEligible = eligibleIds.has(second.htrn);

    // When only one side is being imported the pair cannot become a transfer;
    // the surviving leg falls through to the transaction loop, which imports it
    // as money leaving/entering the tracked accounts.
    if (!firstEligible || !secondEligible) continue;

    // The leg with the negative amount is the source; Money always signs the two
    // legs opposite to each other. An unreadable amount drops the pair a few
    // lines down, so which leg it picks in that case does not matter.
    const firstAmount = readAmount({ value: first.amt });
    const secondAmount = readAmount({ value: second.amt });
    const firstIsSource = (firstAmount ?? 0) <= 0;
    const source = firstIsSource ? first : second;
    const destination = firstIsSource ? second : first;
    const sourceAmount = firstIsSource ? firstAmount : secondAmount;
    const destinationAmount = firstIsSource ? secondAmount : firstAmount;

    // Claimed before the drop checks below, so a pair this loop gives up on is
    // never re-counted as two loose rows by the transaction loop.
    consumedByTransfer.add(source.htrn);
    consumedByTransfer.add(destination.htrn);

    // A dropped pair costs the user two rows, so every count below moves in twos
    // and stays comparable with the per-row counts the transaction loop keeps.
    const sourceAccount = accountFor({ row: source });
    const destinationAccount = accountFor({ row: destination });
    if (!sourceAccount || !destinationAccount) {
      orphanRows += 2;
      continue;
    }

    const date = toIsoDate({ value: source.dt }) ?? toIsoDate({ value: destination.dt });
    if (!date) {
      datelessRows += 2;
      continue;
    }
    if (sourceAmount == null || destinationAmount == null) {
      unreadableAmountRows += 2;
      continue;
    }
    if (!rowBudgetLeft()) {
      droppedForRowLimit += 2;
      continue;
    }

    const payeeId = source.lHpay ?? destination.lHpay;
    const payeeName = payeeId != null && payeeId !== NO_PAYEE ? (payeeById.get(payeeId) ?? null) : null;

    transfers.push({
      sourceAccountName: sourceAccount.originalName,
      destinationAccountName: destinationAccount.originalName,
      date,
      sourceAmount: Math.abs(sourceAmount),
      destinationAmount: Math.abs(destinationAmount),
      sourceCurrency: sourceAccount.currency,
      destinationCurrency: destinationAccount.currency,
      note: source.mMemo?.trim() || destination.mMemo?.trim() || '',
      payeeName,
      rowIndices: [claimRowIndex(source.htrn), claimRowIndex(destination.htrn)],
      sourceIds: [source.htrn, destination.htrn],
    });

    if (payeeName) payeeCounts.set(payeeName, (payeeCounts.get(payeeName) ?? 0) + 1);

    sourceAccount.transactionCount += 1;
    sourceAccount.netImportedAmount -= Math.abs(sourceAmount);
    destinationAccount.transactionCount += 1;
    destinationAccount.netImportedAmount += Math.abs(destinationAmount);
  }

  // --- remaining rows become transactions -----------------------------------
  // Voided rows come last so the row indices of ordinary rows do not shift.
  const rowsToEmit = [
    ...eligible.map((row) => ({ row, isVoid: false })),
    ...voided.map((row) => ({ row, isVoid: true })),
  ];

  for (const { row, isVoid } of rowsToEmit) {
    if (consumedByTransfer.has(row.htrn)) continue;

    // Same guard order as the transfer loop, so the counts the two produce mean
    // the same thing.
    const account = accountFor({ row });
    if (!account) {
      orphanRows += 1;
      continue;
    }

    const date = toIsoDate({ value: row.dt });
    if (!date) {
      datelessRows += 1;
      continue;
    }

    const rawAmount = readAmount({ value: row.amt });
    if (rawAmount == null) {
      unreadableAmountRows += 1;
      continue;
    }

    if (!rowBudgetLeft()) {
      droppedForRowLimit += 1;
      continue;
    }

    // Money never applies a voided row to the balance, so it is emitted at zero
    // and the amount it carried moves to `voidedAmount`.
    const amount = isVoid ? 0 : rawAmount;
    const category = row.hcat == null ? undefined : categoryIndex.get(row.hcat);
    const payeeName = row.lHpay != null && row.lHpay !== NO_PAYEE ? (payeeById.get(row.lHpay) ?? null) : null;

    // Rows paired into a transfer were skipped above, so a counterpart account
    // still set here means the other side is not part of this import. A voided
    // leg is never that case: both legs of a voided pair are emitted here, and
    // at zero neither moves money out of the tracked accounts.
    const outOfWallet = !isVoid && row.hacctLink != null;

    transactions.push({
      rowIndex: claimRowIndex(row.htrn),
      sourceId: row.htrn,
      date,
      accountName: account.originalName,
      categoryName: outOfWallet ? null : (category?.fullName ?? null),
      payeeName,
      note: row.mMemo?.trim() ?? '',
      amount,
      // Direction is read from the amount the row carried, not from `amount`:
      // a voided row is zeroed above and would otherwise all land on income.
      // A genuine zero-amount row carries no sign either, so it lands on income.
      type: rawAmount < 0 ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income,
      referenceNumber: row.szId?.trim() || null,
      reconciled: row.cs === CLEARED_STATE_RECONCILED,
      outOfWallet,
      fromSplit: splitChildIds.has(row.htrn),
      isVoid,
      voidedAmount: isVoid ? rawAmount : null,
    });

    account.transactionCount += 1;
    account.netImportedAmount += amount;

    if (!outOfWallet && category) {
      categoryCounts.set(category.fullName, (categoryCounts.get(category.fullName) ?? 0) + 1);
    }
    if (payeeName) payeeCounts.set(payeeName, (payeeCounts.get(payeeName) ?? 0) + 1);
  }

  // Count only emitted rows; the preview never reports a counterpart outside it.
  const counterpartNotImported = transactions.filter((transaction) => transaction.outOfWallet).length;

  // --- aggregates -----------------------------------------------------------
  const categories: MsMoneyParseCategory[] = [];
  for (const entry of categoryIndex.values()) {
    const transactionCount = categoryCounts.get(entry.fullName);
    if (transactionCount) categories.push({ ...entry, transactionCount });
  }
  categories.sort((a, b) => a.fullName.localeCompare(b.fullName));

  const payees: MsMoneyParsePayee[] = [...payeeCounts.entries()].map(([name, transactionCount]) => ({
    name,
    transactionCount,
  }));
  payees.sort((a, b) => a.name.localeCompare(b.name));

  const accounts = [...accountById.values()].filter((account) => account.transactionCount > 0);
  accounts.sort((a, b) => a.originalName.localeCompare(b.originalName));

  // Voided rows are excluded: the execute step converts new-account starting
  // balances at `dateRange.from`, and a decade-old voided cheque would drag that
  // FX reference date back for an import that never writes the row.
  const allDates = [
    ...transactions.filter((tx) => !tx.isVoid).map((tx) => tx.date),
    ...transfers.map((transfer) => transfer.date),
  ];
  allDates.sort();
  const dateRange = allDates.length ? { from: allDates[0]!, to: allDates[allDates.length - 1]! } : null;

  // Money has no single "base currency" field, so the most-used account
  // currency stands in for it. Never used for maths.
  const currencyUse = new Map<string, number>();
  for (const account of accounts) {
    currencyUse.set(account.currency, (currencyUse.get(account.currency) ?? 0) + account.transactionCount);
  }
  const currenciesByUse = [...currencyUse.entries()];
  currenciesByUse.sort((a, b) => b[1] - a[1]);
  const baseCurrency = currenciesByUse[0]?.[0] ?? null;

  return {
    accounts,
    categories,
    payees,
    transactions,
    transfers,
    dateRange,
    baseCurrency,
    rowWarnings: { counterpartNotImported, droppedForRowLimit, datelessRows, unreadableAmountRows, orphanRows },
  };
}
