import { INCLUDE_GROUP_TRANSACTIONS } from './constants';
import { findOwnedTransactionGroup } from './find-owned-transaction-group';

interface GetTransactionGroupByIdPayload {
  id: string;
  userId: number;
}

export const getTransactionGroupById = async ({ id, userId }: GetTransactionGroupByIdPayload) => {
  const group = await findOwnedTransactionGroup({ id, userId, include: [INCLUDE_GROUP_TRANSACTIONS] });

  // Sort transactions by time DESC in JS to avoid Sequelize ordering issues with BelongsToMany
  if (group.transactions) {
    group.transactions.sort((a, b) => new Date(b.time).getTime() - new Date(a.time).getTime());
  }

  return group;
};
