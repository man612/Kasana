/**
 * Reads a Microsoft Money (.mny) database into the importer's parse result.
 *
 * Money keeps its ledger in a handful of tables:
 *   ACCT       accounts
 *   TRN        every transaction row, including split lines
 *   TRN_SPLIT  links split lines to their parent row
 *   TRN_XFER   links the two legs of a transfer
 *   CAT        two-level categories under fixed INCOME/EXPENSE roots
 *   PAY        payees
 *   CRNC       currencies
 *
 * Three of those relationships decide what actually gets imported:
 *
 *  - A split is stored as a parent row holding the total plus child rows holding
 *    the per-category detail. The parent carries no category, so the children are
 *    imported as individual transactions and the parent is dropped — importing
 *    both would double the amount.
 *  - A transfer is stored as two mirrored rows, joined by TRN_XFER. Only one
 *    transfer is emitted per pair; importing each row on its own would double
 *    every transfer.
 *  - A voided row keeps its amount but sets bit 21 of `grftt`. Money shows it in
 *    the register yet never applies it to the balance, so it is emitted at
 *    amount 0 with `isVoid` set and the original kept in `voidedAmount`. Voided
 *    rows never pair into transfers — each leg stands alone.
 */
import {
  MS_MONEY_MAX_ROWS,
  MS_MONEY_SUPPORTED_ACCOUNT_TYPES,
  type MsMoneyAccountType,
  type MsMoneyParseAccount,
  type MsMoneyParseResult,
  type MsMoneyParseWarning,
} from '@bt/shared/types';
import { requestContext } from '@common/request-context';
import { t } from '@i18n/index';
import { ValidationError } from '@js/errors';
import MDBReader from 'mdb-reader';

import { decryptMsisam } from './decrypt-msisam';
import { projectMsMoneyLedger } from './project-ms-money-ledger';

export interface AcctRow {
  hacct: number;
  szFull: string | null;
  at: number | null;
  hcrnc: number | null;
}
interface CatRow {
  hcat: number;
  szFull: string | null;
  hcatParent: number | null;
  nLevel: number | null;
}

const SUPPORTED_ACCOUNT_TYPES = new Set<number>(MS_MONEY_SUPPORTED_ACCOUNT_TYPES);

/** Written as a type guard so `ACCT.at` reaches `MsMoneyParseAccount.accountType`
 *  as a checked value rather than a cast. */
function isSupportedAccountType(value: number | null | undefined): value is MsMoneyAccountType {
  return value != null && SUPPORTED_ACCOUNT_TYPES.has(value);
}

/** A table or column this parser asked for that the file does not hold. */
interface SchemaGap {
  table: string;
  /** True when the table itself is absent. */
  tableMissing: boolean;
  /** Requested columns the table does not hold. Empty when the table is absent. */
  missingColumns: string[];
}

/**
 * Reads Money's tables and records anything asked for that the file does not
 * hold. Money's schema varies across versions, and a silently absent table or
 * column empties a whole part of the import — TRN_XFER turns every transfer into
 * two loose legs, `grftt` makes voided cheques look real.
 */
function createTableReader({ reader }: { reader: MDBReader }) {
  const tableNames = new Set(reader.getTableNames());
  const gaps: SchemaGap[] = [];

  const read = <T>({ name, columns }: { name: string; columns?: string[] }): T[] => {
    if (!tableNames.has(name)) {
      gaps.push({ table: name, tableMissing: true, missingColumns: [] });
      return [];
    }

    const table = reader.getTable(name);
    const available = new Set(table.getColumnNames());
    const missingColumns = columns?.filter((column) => !available.has(column)) ?? [];
    if (missingColumns.length) gaps.push({ table: name, tableMissing: false, missingColumns });

    const wanted = columns?.filter((column) => available.has(column));
    return table.getData({ ...(wanted?.length ? { columns: wanted } : {}) }) as T[];
  };

  return { read, gaps };
}

/** Names the tables and columns the file lacks, so an operator can tell which
 *  Money variant produced an incomplete import. */
export function describeSchemaGaps({ gaps }: { gaps: SchemaGap[] }): string {
  const details = gaps
    .map((gap) =>
      gap.tableMissing
        ? t({ key: 'importExport.msMoney.schemaGapTableMissing', variables: { table: gap.table } })
        : t({
            key: 'importExport.msMoney.schemaGapColumnsMissing',
            variables: { table: gap.table, columns: gap.missingColumns.join(', ') },
          }),
    )
    .join('; ');

  return t({ key: 'importExport.msMoney.warnings.fileSchemaUnexpected', variables: { details } });
}

interface AccountIndex {
  accountById: Map<number, MsMoneyParseAccount>;
  /** Every id in ACCT, so a transaction pointing at a missing account can be
   *  told apart from one on an account this importer skipped. */
  knownAcctIds: Set<number>;
  unsupportedAccounts: number;
  defaultedCurrencies: number;
  synthesizedNames: number;
  duplicateNames: number;
}

/**
 * Turns ACCT rows into the accounts the import works with. Everything after the
 * parser is keyed by `originalName`, so a nameless account gets a placeholder
 * and a repeated name gets numbered — otherwise the rows either vanish or merge
 * into one account carrying both balances.
 */
export function buildAccountIndex({
  rows,
  currencyById,
  fallbackCurrency,
}: {
  rows: AcctRow[];
  currencyById: Map<number, string>;
  fallbackCurrency: string;
}): AccountIndex {
  const accountById = new Map<number, MsMoneyParseAccount>();
  const knownAcctIds = new Set<number>();
  const usedNames = new Set<string>();
  let unsupportedAccounts = 0;
  let defaultedCurrencies = 0;
  let synthesizedNames = 0;
  let duplicateNames = 0;

  for (const row of rows) {
    knownAcctIds.add(row.hacct);

    if (!isSupportedAccountType(row.at)) {
      unsupportedAccounts += 1;
      continue;
    }

    let name = row.szFull?.trim();
    if (!name) {
      name = `Account ${row.hacct}`;
      synthesizedNames += 1;
    }

    let originalName = name;
    if (usedNames.has(originalName)) {
      duplicateNames += 1;
      let suffix = 2;
      while (usedNames.has(`${name} (${suffix})`)) suffix += 1;
      originalName = `${name} (${suffix})`;
    }
    usedNames.add(originalName);

    const currency = (row.hcrnc == null ? undefined : currencyById.get(row.hcrnc)) ?? null;
    if (!currency) defaultedCurrencies += 1;

    accountById.set(row.hacct, {
      originalName,
      currency: currency ?? fallbackCurrency,
      currencyDefaulted: !currency,
      accountType: row.at,
      transactionCount: 0,
      netImportedAmount: 0,
    });
  }

  return { accountById, knownAcctIds, unsupportedAccounts, defaultedCurrencies, synthesizedNames, duplicateNames };
}

/**
 * Builds each category's display path. Money nests categories two deep beneath
 * fixed INCOME and EXPENSE roots, so a leaf renders as `"Group:Leaf"` while a
 * group renders as its own name. The roots themselves are structural and are
 * never offered as categories.
 */
function buildCategoryIndex({ rows }: { rows: CatRow[] }) {
  const byId = new Map(rows.map((row) => [row.hcat, row]));
  const index = new Map<number, { fullName: string; name: string; groupName: string | null }>();

  for (const row of rows) {
    const name = row.szFull?.trim();
    // Level 0 holds the INCOME/EXPENSE roots — structural, never user-facing.
    if (!name || row.nLevel === 0) continue;

    const parent = row.hcatParent == null ? undefined : byId.get(row.hcatParent);
    const groupName = parent && parent.nLevel !== 0 ? (parent.szFull?.trim() ?? null) : null;

    index.set(row.hcat, {
      fullName: groupName ? `${groupName}:${name}` : name,
      name,
      groupName,
    });
  }

  return index;
}

export function parseMsMoneyFile({
  buffer,
  password = null,
  fallbackCurrency,
}: {
  buffer: Buffer;
  password?: string | null;
  /** Currency given to accounts the file carries none for. */
  fallbackCurrency: string;
}): MsMoneyParseResult {
  const { buffer: plaintext, encryption } = decryptMsisam({ buffer, password });

  let reader: MDBReader;
  try {
    reader = new MDBReader(plaintext);
  } catch {
    throw new ValidationError({ message: t({ key: 'importExport.msMoney.unreadableFile' }) });
  }

  // Without these two the parser would return an empty result and no warnings,
  // walking the user through a wizard that imports nothing.
  const tableNames = new Set(reader.getTableNames());
  if (!tableNames.has('ACCT') || !tableNames.has('TRN')) {
    throw new ValidationError({ message: t({ key: 'importExport.msMoney.missingTables' }) });
  }

  const warnings: MsMoneyParseWarning[] = [];
  const addWarning = ({ code, message, count }: MsMoneyParseWarning) => {
    if (count > 0) warnings.push({ code, message, count });
  };

  const tables = createTableReader({ reader });

  // --- currencies -----------------------------------------------------------
  const currencyById = new Map<number, string>();
  for (const row of tables.read<{ hcrnc: number; szIsoCode: string | null }>({
    name: 'CRNC',
    columns: ['hcrnc', 'szIsoCode'],
  })) {
    const code = row.szIsoCode?.trim().toUpperCase();
    if (code) currencyById.set(row.hcrnc, code);
  }

  // --- accounts -------------------------------------------------------------
  const { accountById, knownAcctIds, unsupportedAccounts, defaultedCurrencies, synthesizedNames, duplicateNames } =
    buildAccountIndex({
      rows: tables.read<AcctRow>({ name: 'ACCT', columns: ['hacct', 'szFull', 'at', 'hcrnc'] }),
      currencyById,
      fallbackCurrency,
    });

  addWarning({
    code: 'account-type-unsupported',
    message: t({ key: 'importExport.msMoney.warnings.accountTypeUnsupported' }),
    count: unsupportedAccounts,
  });
  addWarning({
    code: 'account-currency-defaulted',
    message: t({ key: 'importExport.msMoney.warnings.accountCurrencyDefaulted' }),
    count: defaultedCurrencies,
  });
  addWarning({
    code: 'account-name-missing',
    message: t({ key: 'importExport.msMoney.warnings.accountNameMissing' }),
    count: synthesizedNames,
  });
  addWarning({
    code: 'account-name-duplicated',
    message: t({ key: 'importExport.msMoney.warnings.accountNameDuplicated' }),
    count: duplicateNames,
  });

  // --- lookups --------------------------------------------------------------
  const categoryIndex = buildCategoryIndex({
    rows: tables.read<CatRow>({ name: 'CAT', columns: ['hcat', 'szFull', 'hcatParent', 'nLevel'] }),
  });

  const payeeById = new Map<number, string>();
  for (const row of tables.read<{ hpay: number; szFull: string | null }>({
    name: 'PAY',
    columns: ['hpay', 'szFull'],
  })) {
    const name = row.szFull?.trim();
    if (name) payeeById.set(row.hpay, name);
  }

  const { accounts, categories, payees, transactions, transfers, dateRange, baseCurrency, rowWarnings } =
    projectMsMoneyLedger({ readTable: tables.read, accountById, knownAcctIds, categoryIndex, payeeById });

  // Counted from the rows that were actually emitted, so the number the user
  // reads always matches the transactions in the preview.
  addWarning({
    code: 'transfer-counterpart-not-imported',
    message: t({ key: 'importExport.msMoney.warnings.transferCounterpartNotImported' }),
    count: rowWarnings.counterpartNotImported,
  });

  addWarning({
    code: 'row-limit-reached',
    message: t({
      key: 'importExport.msMoney.warnings.rowLimitReached',
      variables: { max: MS_MONEY_MAX_ROWS.toLocaleString(requestContext.getLocale()) },
    }),
    count: rowWarnings.droppedForRowLimit,
  });

  addWarning({
    code: 'row-missing-date',
    message: t({ key: 'importExport.msMoney.warnings.rowMissingDate' }),
    count: rowWarnings.datelessRows,
  });

  addWarning({
    code: 'row-amount-unreadable',
    message: t({ key: 'importExport.msMoney.warnings.rowAmountUnreadable' }),
    count: rowWarnings.unreadableAmountRows,
  });

  addWarning({
    code: 'orphan-row-skipped',
    message: t({ key: 'importExport.msMoney.warnings.orphanRowSkipped' }),
    count: rowWarnings.orphanRows,
  });

  addWarning({
    code: 'file-schema-unexpected',
    message: describeSchemaGaps({ gaps: tables.gaps }),
    count: tables.gaps.length,
  });

  return {
    accounts,
    categories,
    payees,
    transactions,
    transfers,
    warnings,
    dateRange,
    baseCurrency,
    encryption,
  };
}
