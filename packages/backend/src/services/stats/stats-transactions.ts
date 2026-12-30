import { TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { type IndonesiaZone, midnight } from '@common/utils/indonesia-zone';
import Accounts from '@models/accounts.model';
import { AccessPolicy, PlannedPolicy, findTransactions } from '@models/transactions-query';
import { excludeFromStatsWhere } from '@models/transactions-query/stats-visibility';
import Transactions from '@models/transactions.model';
import { endOfDay } from 'date-fns';
import { FindAttributeOptions, Includeable, Op, Order, WhereOptions } from 'sequelize';

import { CategoryRefundPair, resolveRefundPairs } from './category-allocation';

/**
 * What counts as money movement for reporting, for the reports that aggregate transaction rows
 * over a window (cash-flow, expenses history, cumulative, pivot, savings, tracker spend). Reports
 * that read something other than those rows — earliest date, vehicle anchors, refund pair
 * resolution — go to the boundary directly.
 *
 * Baked in, not negotiable per call site: transfer legs are out (they move money between the
 * user's own accounts), accounts flagged `excludeFromStats` are out (INNER JOIN), and
 * balance-adjustment rows are out. The one transfer that stays is the cash leg of a loan
 * payment: money leaving the user's pocket to service debt is spend to them, even though the
 * paired income leg on the loan account is only a liability reduction and never counts.
 * `transfers: 'include'` lifts the transfer exclusion for reports where the user explicitly opts in.
 */
type StatsRefundsPolicy =
  | 'net' // caller nets refunds itself: rows come back with their refund pairs resolved
  | 'exclude-refund-rows' // refund-linked rows never enter the aggregation
  | 'ignore'; // refunds are counted like any other row

interface StatsWindow {
  timezone?: IndonesiaZone;
  /** `yyyy-MM-dd` (start of that day) or an exact Date bound. Omit for an open start. */
  from?: string | Date;
  /**
   * `yyyy-MM-dd` or an exact Date bound. Omit for an open end. A day string covers the whole day
   * only when it closes a range — see `windowWhere`.
   */
  to?: string | Date;
}

interface StatsTransactionsOptions {
  access: AccessPolicy;
  planned: PlannedPolicy;
  refunds: StatsRefundsPolicy;
  transfers?: 'exclude' | 'include';
  window: StatsWindow;
  where?: WhereOptions;
  attributes?: FindAttributeOptions;
  include?: Includeable[];
  order?: Order;
}

export interface StatsTransactionsResult {
  rows: Transactions[];
  /**
   * Refund pairs touching `rows`, oriented into expense/income sides. Empty unless
   * `refunds: 'net'`. Reports keyed on payee/tag (pivot) or on original/refund orientation
   * (trackers) resolve their own pairs — those shapes carry data a category pair cannot express.
   */
  refundPairs: CategoryRefundPair[];
}

export const moneyMovementWhere: WhereOptions = {
  [Op.or]: [
    { transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer },
    { transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan, transactionType: TRANSACTION_TYPES.expense },
  ],
};

/**
 * A `to` day string is stretched to end-of-day only when `from` bounds the other side; an
 * open-start window stops at that day's midnight. Odd, but it is the boundary every stats report
 * was written and tested against, so widening it here would silently move report totals.
 */
const windowWhere = ({ window }: { window: StatsWindow }): WhereOptions | null => {
  if (!window.from && !window.to) return null;

  const bounds: { [Op.gte]?: Date; [Op.lte]?: Date } = {};

  const { from, to, timezone } = window;
  const instant = (value: string | Date) =>
    typeof value === 'string' && timezone ? midnight(timezone, value) : new Date(value);
  if (from) bounds[Op.gte] = instant(from);
  if (to) {
    const end = instant(to);
    if (typeof to === 'string' && from)
      bounds[Op.lte] = timezone ? new Date(end.getTime() + 86400000 - 1) : endOfDay(end);
    else bounds[Op.lte] = end;
  }
  return { time: bounds };
};

/**
 * `refunds: 'net'` needs the projection to carry `id`, `amount`, `refAmount`, `categoryId`,
 * `transactionType`, `time` and `refundLinked` — the pair resolver reads them off the rows.
 */
export const statsTransactions = async ({
  access,
  planned,
  refunds,
  transfers = 'exclude',
  window,
  where,
  attributes,
  include = [],
  order,
}: StatsTransactionsOptions): Promise<StatsTransactionsResult> => {
  // Op.and rather than a merged object: a caller's own `time` clause or Op.or must never
  // overwrite (or be overwritten by) the window and refund fragments.
  const timeWhere = windowWhere({ window });
  const fragments: WhereOptions[] = [
    ...(timeWhere ? [timeWhere] : []),
    ...(refunds === 'exclude-refund-rows' ? [{ refundLinked: false }] : []),
    ...(where ? [where] : []),
    ...(transfers === 'exclude' ? [moneyMovementWhere] : []),
    excludeFromStatsWhere,
  ];

  const rows = await findTransactions({
    access,
    planned,
    balanceAdjustments: 'exclude',
    completeness: 'all',
    where: { [Op.and]: fragments },
    include: [{ model: Accounts, where: { excludeFromStats: false }, attributes: [] }, ...include],
    ...(attributes ? { attributes } : {}),
    ...(order ? { order } : {}),
  });

  return {
    rows,
    refundPairs: refunds === 'net' && rows.length > 0 ? await resolveRefundPairs({ transactions: rows }) : [],
  };
};
