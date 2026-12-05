import {
  BLANK_FILTER_VALUE,
  type Cents,
  FILTER_OPERATION,
  SORT_DIRECTIONS,
  TRANSACTION_SORT_FIELD,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import type { Money } from '@common/types/money';
import { ValidationError } from '@js/errors';
import { Op, type Order, literal } from 'sequelize';

import { liveOrExternalTransactionSql } from './deletion-where';

/**
 * Builds the ORDER BY clause for `findWithFilters`. Name-based sorts resolve the
 * related record's name via a correlated subquery instead of a JOIN so the result
 * shape stays identical regardless of sort field. `NULLS LAST` keeps rows without
 * the related record (e.g. no payee assigned) at the bottom in both directions.
 * `time` + `id` act as stable tie-breakers so pagination never duplicates rows.
 */
export function buildOrderClause({
  sortBy,
  order,
}: {
  sortBy: TRANSACTION_SORT_FIELD | undefined;
  order: SORT_DIRECTIONS;
}): Order {
  if (!sortBy || sortBy === TRANSACTION_SORT_FIELD.time) {
    return [
      ['time', order],
      ['id', order],
    ];
  }

  const sortExpressions: Record<Exclude<TRANSACTION_SORT_FIELD, TRANSACTION_SORT_FIELD.time>, string> = {
    [TRANSACTION_SORT_FIELD.refAmount]: '"Transactions"."refAmount"',
    [TRANSACTION_SORT_FIELD.accountName]:
      '(SELECT "name" FROM "Accounts" WHERE "Accounts"."id" = "Transactions"."accountId")',
    [TRANSACTION_SORT_FIELD.categoryName]:
      '(SELECT "name" FROM "Categories" WHERE "Categories"."id" = "Transactions"."categoryId")',
    [TRANSACTION_SORT_FIELD.payeeName]: '(SELECT "name" FROM "Payees" WHERE "Payees"."id" = "Transactions"."payeeId")',
    // NULLIF: notes saved as an empty string must land with the NULL ones, not first.
    [TRANSACTION_SORT_FIELD.note]: `NULLIF("Transactions"."note", '')`,
    [TRANSACTION_SORT_FIELD.categorizationSource]: `("Transactions"."categorizationMeta"->>'source')`,
  };

  // `order` is a validated SORT_DIRECTIONS enum value ('ASC'/'DESC') — safe to interpolate.
  return [
    literal(`${sortExpressions[sortBy]} ${order} NULLS LAST`),
    ['time', SORT_DIRECTIONS.desc],
    ['id', SORT_DIRECTIONS.desc],
  ];
}

export function buildRefundCondition(filter: FILTER_OPERATION | undefined): Record<string, unknown> | null {
  if (filter === FILTER_OPERATION.exclude) return { refundLinked: false };
  if (filter === FILTER_OPERATION.only) return { refundLinked: true };
  return null;
}

function buildTransferCondition(filter: FILTER_OPERATION | undefined): Record<string, unknown> | null {
  if (filter === FILTER_OPERATION.exclude) return { transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer };
  if (filter === FILTER_OPERATION.only)
    return { transferNature: { [Op.ne]: TRANSACTION_TRANSFER_NATURE.not_transfer } };
  return null;
}

/** Resolve legacy and explicit filters without changing the caller's AND/OR composition. */
export function resolveTransferRefundFilters({
  transferFilter,
  refundFilter,
  excludeTransfer,
  excludeRefunds,
  transferNatures,
}: {
  transferFilter?: FILTER_OPERATION;
  refundFilter?: FILTER_OPERATION;
  excludeTransfer?: boolean;
  excludeRefunds?: boolean;
  transferNatures?: TRANSACTION_TRANSFER_NATURE[];
}) {
  // New enum params take priority over legacy booleans
  const resolvedTransferFilter = transferFilter ?? (excludeTransfer ? FILTER_OPERATION.exclude : undefined);
  const resolvedRefundFilter = refundFilter ?? (excludeRefunds ? FILTER_OPERATION.exclude : undefined);

  // An explicit nature list fully describes which transferNature values to include,
  // so it replaces the coarse all/exclude/only condition.
  const transferCondition = transferNatures?.length
    ? { transferNature: { [Op.in]: transferNatures } }
    : buildTransferCondition(resolvedTransferFilter);
  const refundCondition = buildRefundCondition(resolvedRefundFilter);
  return { resolvedTransferFilter, resolvedRefundFilter, transferCondition, refundCondition };
}

/** Convert each supplied Money bound to database cents, including a zero bound. */
export function buildMoneyRange({ lower, upper }: { lower?: Money; upper?: Money }) {
  if (lower && upper) return { [Op.between]: [lower.toCents(), upper.toCents()] as [Cents, Cents] };
  if (lower) return { [Op.gte]: lower.toCents() };
  if (upper) return { [Op.lte]: upper.toCents() };
  return null;
}

/** Keep the special transfer/refund OR under AND so the category OR stays independent. */
export function buildTransferRefundWhere(input: Parameters<typeof resolveTransferRefundFilters>[0]) {
  const { resolvedTransferFilter, resolvedRefundFilter, transferCondition, refundCondition } =
    resolveTransferRefundFilters(input);
  if (
    transferCondition &&
    refundCondition &&
    resolvedTransferFilter === FILTER_OPERATION.only &&
    resolvedRefundFilter === FILTER_OPERATION.only
  ) {
    return { [Op.and]: [{ [Op.or]: [transferCondition, refundCondition] }] };
  }

  return { ...transferCondition, ...refundCondition };
}

/** The caller retains responsibility for the owner-scoped split lookup. */
export function buildCategoryWhere({
  categoryIds,
  transactionIdsWithMatchingSplits,
}: {
  categoryIds: string[];
  transactionIdsWithMatchingSplits: string[];
}) {
  if (transactionIdsWithMatchingSplits.length > 0) {
    return {
      [Op.or]: [
        { categoryId: { [Op.in]: categoryIds } },
        { id: { [Op.in]: transactionIdsWithMatchingSplits } },
      ],
    };
  }
  return { categoryId: { [Op.in]: categoryIds } };
}

/** A blank payee selection must not overwrite the top-level category OR. */
export function buildPayeeFilter({ payeeIds }: { payeeIds?: string[] }) {
  if (!payeeIds?.length) return {};
  const realPayeeIds = payeeIds.filter((id) => id !== BLANK_FILTER_VALUE);
  if (realPayeeIds.length === payeeIds.length) {
    return { where: { payeeId: { [Op.in]: realPayeeIds } } };
  }
  return {
    andCondition: {
      [Op.or]: [{ payeeId: null }, ...(realPayeeIds.length ? [{ payeeId: { [Op.in]: realPayeeIds } }] : [])],
    },
  };
}

export function buildAccountWhere({
  accountIds,
  excludeAccountIds,
}: {
  accountIds?: string[];
  excludeAccountIds?: string[];
}) {
  if (!accountIds?.length && !excludeAccountIds?.length) return {};
  return {
    accountId: {
      ...(accountIds?.length ? { [Op.in]: accountIds } : {}),
      ...(excludeAccountIds?.length ? { [Op.notIn]: excludeAccountIds } : {}),
    },
  };
}

export function buildDateRange({ startDate, endDate }: { startDate?: string; endDate?: string }) {
  if (startDate && endDate) return { [Op.between]: [new Date(startDate), new Date(endDate)] as [Date, Date] };
  if (startDate) return { [Op.gte]: new Date(startDate) };
  if (endDate) return { [Op.lte]: new Date(endDate) };
  return null;
}

/** Called only for nonempty new exclusions; retain the existing inclusion and exclusion semantics. */
export function mergeTransactionIdExclusions({
  existing,
  excludedTransactionIds,
}: {
  existing?: Record<symbol, string[]>;
  excludedTransactionIds: string[];
}) {
  const existingExclusions = existing?.[Op.notIn];
  return {
    ...existing,
    [Op.notIn]: existingExclusions
      ? [...new Set([...existingExclusions, ...excludedTransactionIds])]
      : excludedTransactionIds,
  };
}

export function buildNoteWhere({ noteSearch }: { noteSearch?: string[] }) {
  if (!noteSearch?.length) return {};
  return { note: { [Op.or]: noteSearch.map((term) => ({ [Op.iLike]: `%${term}%` })) } };
}

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

// Ids are interpolated into raw SQL, so the UUID check is what keeps it injection-safe.
function toSqlIdList({ ids, paramName }: { ids: string[]; paramName: string }) {
  if (ids.some((id) => !UUID_PATTERN.test(id))) {
    throw new ValidationError({ message: `"${paramName}" must contain valid record ids` });
  }
  return ids.map((id) => `'${id}'`).join(', ');
}

// Correlated subqueries instead of a required include: an include can't express "in none",
// and joining the junction table would duplicate rows matching several ids.
export function buildNoneOrAnyJunctionCondition({
  ids,
  paramName,
  junctionTable,
  alias,
  column,
  allowNone = true,
}: {
  ids: string[];
  paramName: string;
  junctionTable: string;
  alias: string;
  column: string;
  allowNone?: boolean;
}) {
  const idList = toSqlIdList({ ids, paramName });
  const junction = `SELECT 1 FROM "${junctionTable}" ${alias} WHERE ${alias}."transactionId" = "Transactions"."id"`;
  const inNone = `NOT EXISTS (${junction})`;
  if (!ids.length) return literal(inNone);
  const inAny = `EXISTS (${junction} AND ${alias}."${column}" IN (${idList}))`;
  return literal(allowNone ? `(${inNone} OR ${inAny})` : inAny);
}

// A row linked to `keepLinksWith` stays even when it also has links to other transactions.
function noLinksOrLinkedToSql({
  column,
  otherColumn,
  keepLinksWith,
}: {
  column: 'originalTxId' | 'refundTxId';
  otherColumn: 'originalTxId' | 'refundTxId';
  keepLinksWith?: string;
}) {
  const links = `SELECT 1 FROM "RefundTransactions" rt WHERE rt."${column}" = "Transactions"."id"
    AND ${liveOrExternalTransactionSql({ idColumnSql: `rt."${otherColumn}"` })}`;
  const noLinks = `NOT EXISTS (${links})`;
  if (!keepLinksWith) return noLinks;
  if (!UUID_PATTERN.test(keepLinksWith)) {
    throw new ValidationError({ message: '"keepRefundsForTxId" must be a valid record id' });
  }
  return `(${noLinks} OR EXISTS (${links} AND rt."${otherColumn}" = '${keepLinksWith}'))`;
}

// `refundLinked` can't express this filter: it is true for BOTH sides of a link, while
// only the refund side is barred from being linked again.
export function notARefundSql({ keepLinksWith }: { keepLinksWith?: string }) {
  return noLinksOrLinkedToSql({ column: 'refundTxId', otherColumn: 'originalTxId', keepLinksWith });
}

export function notRefundedSql({ keepLinksWith }: { keepLinksWith?: string }) {
  return noLinksOrLinkedToSql({ column: 'originalTxId', otherColumn: 'refundTxId', keepLinksWith });
}

// Rows before the pivot day, and same-day expenses, are candidate originals and must not already
// be a refund; everything else is a candidate refund and must not already be refunded.
// `:refundPivotFrom` / `:refundPivotTo` are bound through the query's replacements.
export function buildRefundPivotCondition({ pivotTxId }: { pivotTxId?: string }) {
  const isOriginal = `"Transactions"."time" < :refundPivotFrom OR ("Transactions"."time" <= :refundPivotTo AND "Transactions"."transactionType" = '${TRANSACTION_TYPES.expense}')`;
  return literal(
    `CASE WHEN ${isOriginal} THEN ${notARefundSql({ keepLinksWith: pivotTxId })} ELSE ${notRefundedSql({ keepLinksWith: pivotTxId })} END`,
  );
}

export function buildExcludePaymentLegsCondition({ mainAccountIds }: { mainAccountIds: string[] }) {
  const ids = toSqlIdList({ ids: mainAccountIds, paramName: 'accountIds' });
  return literal(
    `("Transactions"."paymentParentId" IS NULL OR NOT EXISTS (SELECT 1 FROM "Transactions" pm WHERE pm."id" = "Transactions"."paymentParentId" AND pm."deletedAt" IS NULL AND pm."accountId" IN (${ids})))`,
  );
}

export const HAS_ATTACHMENTS_SQL = `EXISTS (SELECT 1 FROM "TransactionAttachments" ta WHERE ta."transactionId" = "Transactions"."id")`;
