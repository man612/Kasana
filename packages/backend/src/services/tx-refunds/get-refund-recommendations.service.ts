import { SORT_DIRECTIONS, type TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { getTransactionById } from '@models/transactions.model';
import { getTransactions } from '@services/transactions/get-transactions';
import {
  calculateFormRecommendationRefAmount,
  findFormRecommendationAccount,
  oppositeRecommendationType,
} from '@services/transactions/recommendation-origin';
import { addMilliseconds, addMonths, endOfDay, startOfDay, subMonths } from 'date-fns';

// ±50 in base currency for refund recommendations
const RECOMMENDATION_REF_AMOUNT_RANGE = 5000;
const RECOMMENDATION_MONTHS_RANGE = 6;
const RECOMMENDATION_LIMIT = 5;

interface GetRefundRecommendationsParams {
  userId: number;
  // Option 1: a saved transaction, from which everything is derived
  transactionId?: string;
  // Option 2: the form data of a transaction that is not saved yet
  transactionType?: string;
  originAmount?: number;
  accountId?: string;
  includeRefundedAmount?: boolean;
  // Role of the requested transaction relative to the candidates: 'refund' lists rows it could
  // refund, 'original' lists rows that could refund it. Without it the pivot bounds decide per
  // row, and without those too 'refund' is assumed.
  refundRole?: 'refund' | 'original';
  refundPivotFrom?: string;
  refundPivotTo?: string;
}

const buildLinkabilityFilters = ({
  refundRole,
  refundPivotFrom,
  refundPivotTo,
  transactionId,
}: Pick<GetRefundRecommendationsParams, 'refundRole' | 'refundPivotFrom' | 'refundPivotTo' | 'transactionId'>) => {
  // Shares are set from the refund side, so a refund already linked elsewhere can't be added here.
  if (refundRole === 'original') {
    return { excludeRefundTxs: true, excludeRefundedTxs: true, keepRefundsForTxId: transactionId };
  }
  if (refundRole === 'refund' || !refundPivotFrom) {
    return { excludeRefundTxs: true, keepRefundsForTxId: transactionId };
  }
  return { refundPivotFrom, refundPivotTo, keepRefundsForTxId: transactionId };
};

/**
 * Opposite-type transactions of the last six months within ±50 of the base-currency amount: the
 * rows a refund could be linked to. Returns nothing for an unknown transaction or account.
 */
export async function getRefundRecommendations({
  userId,
  transactionId,
  transactionType,
  originAmount,
  accountId,
  includeRefundedAmount,
  refundRole,
  refundPivotFrom,
  refundPivotTo,
}: GetRefundRecommendationsParams) {
  let searchTransactionType: TRANSACTION_TYPES;
  let refAmountCenter: Money;
  let anchor = new Date();

  if (transactionId) {
    // Fetch the transaction and derive parameters
    const transaction = await getTransactionById({
      id: transactionId,
      userId,
    });

    if (!transaction) {
      return [];
    }

    // Search for opposite transaction type
    searchTransactionType = oppositeRecommendationType(transaction.transactionType);

    anchor = transaction.time;
    refAmountCenter = transaction.refAmount;
  } else {
    // Use form data - need to calculate refAmount

    // Search for opposite transaction type
    searchTransactionType = oppositeRecommendationType(transactionType);

    // Get account to find currency
    const account = await findFormRecommendationAccount({ accountId, userId });

    if (!account) {
      return [];
    }

    // Calculate refAmount from the form amount
    refAmountCenter = await calculateFormRecommendationRefAmount({
      originAmount,
      userId,
      account,
    });
  }

  // Calculate refAmount range
  const centerCents = refAmountCenter.toCents();
  const refAmountGte = Money.fromCents(Math.max(0, centerCents - RECOMMENDATION_REF_AMOUNT_RANGE));
  const refAmountLte = Money.fromCents(centerCents + RECOMMENDATION_REF_AMOUNT_RANGE);

  // The pivot bounds carry the live form date, which may differ from the saved one.
  const dayStart = refundPivotFrom ? new Date(refundPivotFrom) : startOfDay(anchor);
  const dayEnd = refundPivotTo ? new Date(refundPivotTo) : endOfDay(anchor);
  const linkabilityFilters = buildLinkabilityFilters({ refundRole, refundPivotFrom, refundPivotTo, transactionId });

  const findCandidates = ({ from, to, order }: { from: Date; to: Date; order: SORT_DIRECTIONS }) =>
    getTransactions({
      userId,
      from: 0,
      limit: RECOMMENDATION_LIMIT,
      order,
      transactionType: searchTransactionType,
      excludeTransfer: true,
      // Planned rows can't be refund-linked, so they are not valid candidates either.
      isPlanned: false,
      includeRefundedAmount,
      startDate: from.toISOString(),
      endDate: to.toISOString(),
      refAmountGte,
      refAmountLte,
      ...linkabilityFilters,
    });

  const earliest = subMonths(dayStart, RECOMMENDATION_MONTHS_RANGE);
  const latest = addMonths(dayEnd, RECOMMENDATION_MONTHS_RANGE);

  // An explicit role keeps one side of the day: earlier rows as originals, later rows as refunds.
  if (refundRole === 'refund') return findCandidates({ from: earliest, to: dayEnd, order: SORT_DIRECTIONS.desc });
  if (refundRole === 'original') return findCandidates({ from: dayStart, to: latest, order: SORT_DIRECTIONS.asc });

  // Each side is limited on its own: one query sorted by time would fill the limit with the rows
  // furthest from the requested day.
  const [earlier, later] = await Promise.all([
    findCandidates({ from: earliest, to: dayEnd, order: SORT_DIRECTIONS.desc }),
    findCandidates({ from: addMilliseconds(dayEnd, 1), to: latest, order: SORT_DIRECTIONS.asc }),
  ]);

  const distanceFromDay = ({ time }: { time: Date }) =>
    Math.max(0, dayStart.getTime() - time.getTime(), time.getTime() - dayEnd.getTime());

  return [...earlier, ...later]
    .toSorted((a, b) => distanceFromDay(a) - distanceFromDay(b))
    .slice(0, RECOMMENDATION_LIMIT);
}
