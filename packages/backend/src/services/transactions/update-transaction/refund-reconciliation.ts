import * as refundsService from '@services/tx-refunds';

import type { UpdateTransactionParams } from '../types';

type RefundUpdate = Pick<UpdateTransactionParams, 'id' | 'userId' | 'refundedByTxIds' | 'refundsTargets'>;
type RefundLink = Parameters<typeof refundsService.createSingleRefund>[0];

type RefundReconciliation =
  | { kind: 'unchanged' }
  | { kind: 'clear' }
  | { kind: 'replace'; direction: 'original' | 'refund'; links: RefundLink[] };

/**
 * Prepare a refund change after the caller's existing write authorization and
 * validation, but before the base row update. Must run within that same outer
 * transaction; any later write or link failure must roll back these unlinks.
 */
export const prepareRefundReconciliation = async ({
  payload,
  previouslyLinked,
}: {
  payload: RefundUpdate;
  previouslyLinked: boolean;
}): Promise<RefundReconciliation> => {
  const { id, userId, refundedByTxIds, refundsTargets } = payload;
  const isOriginal = refundedByTxIds !== undefined;
  const entries = isOriginal ? refundedByTxIds : refundsTargets;

  // Preserve existing service semantics: omission and [] keep links; null
  // clears them only when the previous row was marked as linked.
  if (!entries?.length && !(previouslyLinked && entries === null)) {
    return { kind: 'unchanged' };
  }

  const previous = await refundsService.getRefundsForTransactionById({ userId, transactionId: id });
  const previousAsOriginal = isOriginal ? previous.filter((refund) => refund.originalTxId === id) : [];
  await Promise.all(
    previous.map((refund) =>
      refundsService.removeRefundLink({
        originalTxId: refund.originalTxId,
        refundTxId: refund.refundTxId,
        userId,
      }),
    ),
  );

  if (!entries?.length) return { kind: 'clear' };

  if (refundedByTxIds?.length) {
    return {
      kind: 'replace',
      direction: 'original',
      links: refundedByTxIds.map(({ txId, amount }) => {
        const previousLink = previousAsOriginal.find((refund) => refund.refundTxId === txId);
        return {
          originalTxId: id,
          refundTxId: txId,
          userId,
          splitId: previousLink?.splitId ?? undefined,
          amount: amount === undefined ? (previousLink?.amount ?? null) : amount,
        };
      }),
    };
  }

  return {
    kind: 'replace',
    direction: 'refund',
    links: (refundsTargets ?? []).map((target) => ({
      originalTxId: target.txId,
      refundTxId: id,
      userId,
      splitId: target.splitId ?? undefined,
      amount: target.amount,
    })),
  };
};

/** Only after the base row write. Each running-sum check must see earlier links. */
export const relinkRefunds = async (links: readonly RefundLink[]): Promise<void> => {
  for (const link of links) {
    await refundsService.createSingleRefund(link);
  }
};
