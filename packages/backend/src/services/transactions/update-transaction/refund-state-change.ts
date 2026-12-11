import type { RecordId, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import type { Money } from '@common/types/money';

import type { UpdateTransactionParams } from '../types';

export interface RefundStateSnapshot {
  amount: Money;
  currencyCode: string;
  transactionType: TRANSACTION_TYPES;
  transferNature: TRANSACTION_TRANSFER_NATURE;
  isPlanned: boolean;
  splits?: readonly { categoryId: RecordId; amount: Money }[] | null;
}

// Links saved under looser rules may fail `validateRefundLinks` now, so an edit that leaves
// refund-relevant state untouched must not be blocked by them.
export const touchesRefundState = ({
  payload,
  prevData,
  baseTransaction,
}: {
  payload: UpdateTransactionParams;
  prevData: RefundStateSnapshot;
  baseTransaction: Pick<RefundStateSnapshot, 'currencyCode'>;
}) => {
  const prevSplits = prevData.splits ?? [];
  const nextSplits = payload.splits ?? [];
  const splitsChanged =
    payload.splits !== undefined &&
    (nextSplits.length !== prevSplits.length ||
      nextSplits.some(
        (split) => !prevSplits.some((prev) => prev.categoryId === split.categoryId && prev.amount.equals(split.amount)),
      ));

  return (
    payload.refundedByTxIds !== undefined ||
    payload.refundsTargets !== undefined ||
    splitsChanged ||
    (payload.amount !== undefined && !payload.amount.equals(prevData.amount)) ||
    baseTransaction.currencyCode !== prevData.currencyCode ||
    (payload.transactionType !== undefined && payload.transactionType !== prevData.transactionType) ||
    (payload.transferNature !== undefined && payload.transferNature !== prevData.transferNature) ||
    (payload.isPlanned !== undefined && payload.isPlanned !== prevData.isPlanned)
  );
};
