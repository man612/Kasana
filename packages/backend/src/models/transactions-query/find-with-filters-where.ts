import {
  ACCOUNT_TYPES,
  BLANK_FILTER_VALUE,
  CATEGORIZATION_SOURCE,
  FILTER_OPERATION,
  RecordId,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import type { Money } from '@common/types/money';
import { removeUndefinedKeys } from '@js/helpers';
import type Transactions from '@models/transactions.model';
import { type FindOptions, Op, type WhereOptions, literal, where as sequelizeWhere } from 'sequelize';

import {
  HAS_ATTACHMENTS_SQL,
  buildAccountWhere,
  buildCategoryWhere,
  buildDateRange,
  buildExcludePaymentLegsCondition,
  buildMoneyRange,
  buildNoneOrAnyJunctionCondition,
  buildNoteWhere,
  buildPayeeFilter,
  buildRefundPivotCondition,
  buildTransferRefundWhere,
  mergeTransactionIdExclusions,
  notARefundSql,
  notRefundedSql,
} from './filter-expressions';
import { BalanceAdjustmentsPolicy, PlannedPolicy, WhereAccessPolicy } from './policies';
import { balanceAdjustmentsWhere, isEmptyFragment, plannedWhere } from './where-builders';

export interface FindWithFiltersWhereOptions {
  /** How planned rows are treated. `{ visibleTo }` keeps other users' plans out while leaving the caller's own visible. */
  planned: PlannedPolicy;
  /** Row-visibility scope; `'pre-scoped'` when the caller narrowed the rows upstream. */
  access: WhereAccessPolicy;
  /** Whether balance-adjustment rows (`externalData.balanceAdjustment`) count. No default. */
  balanceAdjustments: BalanceAdjustmentsPolicy;
  accountType?: ACCOUNT_TYPES;
  transactionType?: TRANSACTION_TYPES;
  accountIds?: string[];
  /** Filter: exclude transactions from these account IDs */
  excludeAccountIds?: string[];
  trackerIds?: string[];
  excludedTrackerIds?: string[];
  tagIds?: string[];
  excludedTagIds?: string[];
  /**
   * Exact set of transfer natures to include (e.g. `not_transfer` + selected transfer
   * kinds). When present, supersedes `transferFilter`/`excludeTransfer` — the caller
   * fully describes which natures it wants.
   */
  transferNatures?: TRANSACTION_TRANSFER_NATURE[];
  excludeTransfer?: boolean;
  excludeRefunds?: boolean;
  /** Excludes the refund side of refund links — those rows can never be linked again.
   *  Originals that merely HAVE refunds stay (partial refunds are allowed). */
  excludeRefundTxs?: boolean;
  /** With `excludeRefundTxs`: keep refunds linked to this original, so an edit dialog
   *  can still list and deselect its own links. */
  keepRefundsForTxId?: string;
  /** Excludes the original side of refund links: a row picked as a refund can't also be
   *  an original (`validateRefundLinks` rejects refund-of-refund). */
  excludeRefundedTxs?: boolean;
  /** Local-day bounds of the transaction being linked (always both). Rows dated on or before
   *  that day are kept only if they can still be an original, later rows only if they can
   *  still be a refund; `keepRefundsForTxId` names the pivot tx so its own links don't count. */
  refundPivotFrom?: string;
  refundPivotTo?: string;
  /** Absent = both, `true` = only rows carrying attachments, `false` = only rows without. */
  hasAttachment?: boolean;
  /** Account ids: drops a multi-account payment's legs whose main row sits on one of
   *  them, leaving the main row to stand for the whole payment. */
  excludePaymentLegsWithMainIn?: string[];
  transferFilter?: FILTER_OPERATION;
  refundFilter?: FILTER_OPERATION;
  startDate?: string;
  endDate?: string;
  /** Filter: amount >= this value */
  amountGte?: Money;
  /** Filter: amount <= this value */
  amountLte?: Money;
  /** Filter: refAmount >= this value - for cross-currency matching */
  refAmountGte?: Money;
  /** Filter: refAmount <= this value - for cross-currency matching */
  refAmountLte?: Money;
  categoryIds?: string[];
  payeeIds?: string[];
  noteSearch?: string[]; // array of keywords
  categorizationSource?: CATEGORIZATION_SOURCE;
  /** Exact `categorizationMeta.categorizedAt` stamp, which identifies one categorization run. */
  categorizedAt?: string;
  /** Filter to only transactions from one import batch (`externalData.importDetails.batchId`). */
  batchId?: string;
}

/** Model adapters keep association imports out of this read-only query builder. */
type ReadLookup = (options: FindOptions) => Promise<{ transactionId: RecordId }[]>;

/**
 * Assemble the legacy findWithFilters predicate, including sequential junction reads.
 * Preserve the caller's visibility scope and AND/OR layout; do not execute the final query.
 */
export const buildFindWithFiltersWhere = async ({
  filters,
  lookups,
}: {
  filters: FindWithFiltersWhereOptions;
  lookups: { findSplits: ReadLookup; findTrackers: ReadLookup; findTags: ReadLookup };
}) => {
  const {
    planned,
    access,
    balanceAdjustments,
    accountType,
    accountIds,
    excludeAccountIds,
    trackerIds,
    excludedTrackerIds,
    tagIds: requestedTagIds,
    excludedTagIds,
    transferNatures,
    transactionType,
    excludeTransfer,
    excludeRefunds,
    excludeRefundTxs,
    keepRefundsForTxId,
    excludeRefundedTxs,
    refundPivotFrom,
    refundPivotTo,
    hasAttachment,
    excludePaymentLegsWithMainIn,
    transferFilter,
    refundFilter,
    startDate,
    endDate,
    amountGte,
    amountLte,
    refAmountGte,
    refAmountLte,
    categoryIds,
    payeeIds,
    noteSearch,
    categorizationSource,
    categorizedAt,
    batchId,
  } = filters;

  const transferRefundWhere = buildTransferRefundWhere({
    transferFilter,
    refundFilter,
    excludeTransfer,
    excludeRefunds,
    transferNatures,
  });

  const whereClause: WhereOptions<Transactions> = {
    ...(access === 'pre-scoped' ? {} : { userId: access.creator }),
    ...removeUndefinedKeys({
      accountType,
      transactionType,
    }),
  };

  const pushAndCondition = (condition: WhereOptions<Transactions>) => {
    const andConditions = (whereClause[Op.and as unknown as string] as unknown[] | undefined) ?? [];
    andConditions.push(condition);
    whereClause[Op.and as unknown as string] = andConditions;
  };

  Object.assign(whereClause, transferRefundWhere);

  if (excludeRefundTxs) {
    pushAndCondition(literal(notARefundSql({ keepLinksWith: keepRefundsForTxId })));
  }

  if (excludeRefundedTxs) {
    pushAndCondition(literal(notRefundedSql({})));
  }

  const refundPivotReplacements =
    refundPivotFrom && refundPivotTo
      ? { refundPivotFrom: new Date(refundPivotFrom), refundPivotTo: new Date(refundPivotTo) }
      : undefined;
  if (refundPivotReplacements) {
    pushAndCondition(buildRefundPivotCondition({ pivotTxId: keepRefundsForTxId }));
  }

  if (excludePaymentLegsWithMainIn?.length) {
    pushAndCondition(buildExcludePaymentLegsCondition({ mainAccountIds: excludePaymentLegsWithMainIn }));
  }

  if (hasAttachment !== undefined) {
    pushAndCondition(literal(`${hasAttachment ? '' : 'NOT '}${HAS_ATTACHMENTS_SQL}`));
  }

  if (categoryIds && categoryIds.length > 0) {
    // Find transactions that have splits with any of the requested category IDs.
    // Under `access: 'pre-scoped'` we widen the lookup to any user's splits — the caller's
    // upstream scoping (accessible accountIds / tracker ids) constrains the final rows, so
    // this stays safe.
    const splitsWhere: Record<string, unknown> = { categoryId: { [Op.in]: categoryIds } };
    if (access !== 'pre-scoped') splitsWhere.userId = access.creator;
    const transactionIdsWithMatchingSplits = await lookups.findSplits({
      attributes: ['transactionId'],
      where: splitsWhere,
      raw: true,
    }).then((results) => [...new Set(results.map((r) => r.transactionId))]);

    Object.assign(whereClause, buildCategoryWhere({ categoryIds, transactionIdsWithMatchingSplits }));
  }

  const payeeFilter = buildPayeeFilter({ payeeIds });
  if (payeeFilter.where) Object.assign(whereClause, payeeFilter.where);
  if (payeeFilter.andCondition) pushAndCondition(payeeFilter.andCondition);

  Object.assign(whereClause, buildAccountWhere({ accountIds, excludeAccountIds }));

  const dateRange = buildDateRange({ startDate, endDate });
  if (dateRange) whereClause.time = dateRange;

  const amountRange = buildMoneyRange({ lower: amountGte, upper: amountLte });
  if (amountRange) whereClause.amount = amountRange;

  const refAmountRange = buildMoneyRange({ lower: refAmountGte, upper: refAmountLte });
  if (refAmountRange) whereClause.refAmount = refAmountRange;

  const hasBlankTracker = !!trackerIds?.includes(BLANK_FILTER_VALUE);
  if (hasBlankTracker) {
    pushAndCondition(
      buildNoneOrAnyJunctionCondition({
        ids: trackerIds!.filter((id) => id !== BLANK_FILTER_VALUE),
        paramName: 'trackerIds',
        junctionTable: 'TrackerTransactions',
        alias: 'bt',
        column: 'trackerId',
      }),
    );
  } else if (trackerIds?.length) {
    const trackerTransactionIds = await lookups.findTrackers({
      attributes: ['transactionId'],
      where: {
        trackerId: { [Op.in]: trackerIds },
      },
      raw: true,
    }).then((results) => results.map((r) => r.transactionId));

    whereClause.id = {
      ...(whereClause.id as object),
      [Op.in]: trackerTransactionIds,
    };
  }

  if (excludedTrackerIds?.length) {
    const excludedTransactionIds = await lookups.findTrackers({
      attributes: ['transactionId'],
      where: {
        trackerId: {
          [Op.in]: excludedTrackerIds,
        },
      },
      raw: true,
    }).then((results) => results.map((r) => r.transactionId));

    if (excludedTransactionIds.length > 0) {
      whereClause.id = {
        ...(whereClause.id as object),
        [Op.notIn]: excludedTransactionIds,
      };
    }
  }

  const hasBlankTag = !!requestedTagIds?.includes(BLANK_FILTER_VALUE);
  const tagIds = hasBlankTag ? requestedTagIds!.filter((id) => id !== BLANK_FILTER_VALUE) : requestedTagIds;
  if (hasBlankTag || tagIds?.length) {
    pushAndCondition(
      buildNoneOrAnyJunctionCondition({
        ids: tagIds!,
        paramName: 'tagIds',
        junctionTable: 'TransactionTags',
        alias: 'tt',
        column: 'tagId',
        allowNone: hasBlankTag,
      }),
    );
  }

  // Exclude transactions with specific tags
  if (excludedTagIds?.length) {
    const excludedTransactionIds = await lookups.findTags({
      attributes: ['transactionId'],
      where: {
        tagId: {
          [Op.in]: excludedTagIds,
        },
      },
      raw: true,
    }).then((results) => results.map((r) => r.transactionId));

    if (excludedTransactionIds.length > 0) {
      whereClause.id = mergeTransactionIdExclusions({
        existing: whereClause.id as Record<symbol, string[]> | undefined,
        excludedTransactionIds,
      });
    }
  }

  Object.assign(whereClause, buildNoteWhere({ noteSearch }));

  // Op.and, never a bare key: the policy clauses must not collide with (or be clobbered
  // by) the caller's own keys and Op.or branches built above.
  for (const fragment of [plannedWhere({ policy: planned }), balanceAdjustmentsWhere({ policy: balanceAdjustments })]) {
    if (isEmptyFragment(fragment)) continue;

    const existingAnd = whereClause[Op.and as unknown as string] as unknown[] | undefined;
    whereClause[Op.and as unknown as string] = existingAnd ? [...existingAnd, fragment] : [fragment];
  }

  // Filter by categorization source (stored in JSONB field)
  if (categorizationSource) {
    whereClause['categorizationMeta.source'] = categorizationSource;
  }

  if (categorizedAt) {
    whereClause['categorizationMeta.categorizedAt'] = categorizedAt;
  }

  if (batchId) {
    // Must match the index expression in migration
    // 20251229000000-add-index-external-data-import-details exactly
    // (`"externalData"->'importDetails'->>'batchId'`) - Sequelize's dotted-key
    // shorthand compiles to `#>>` instead and would skip the index.
    const batchIdMatch = sequelizeWhere(literal(`"Transactions"."externalData"->'importDetails'->>'batchId'`), batchId);
    const existingAnd = whereClause[Op.and as unknown as string] as unknown[] | undefined;
    whereClause[Op.and as unknown as string] = existingAnd ? [...existingAnd, batchIdMatch] : [batchIdMatch];
  }
  return { whereClause, refundPivotReplacements };
};
