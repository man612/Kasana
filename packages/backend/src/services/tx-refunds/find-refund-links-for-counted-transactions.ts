import RefundTransactions from '@models/refund-transactions.model';
import { Op } from 'sequelize';

/** Discover links only from previously scoped transaction rows. Each consumer still scopes and hydrates its own counterpart rows. */
export const findRefundLinksForCountedTransactions = async (
  countedTransactions: readonly { id: string; refundLinked: boolean }[],
): Promise<RefundTransactions[]> => {
  const linkedIds = countedTransactions.filter((tx) => tx.refundLinked).map((tx) => tx.id);
  if (linkedIds.length === 0) return [];

  return RefundTransactions.findAll({
    where: {
      [Op.or]: [{ refundTxId: { [Op.in]: linkedIds } }, { originalTxId: { [Op.in]: linkedIds } }],
    },
  });
};
