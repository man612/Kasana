import { withTransaction } from '@services/common/with-transaction';

import { findOwnedTransactionGroup } from './find-owned-transaction-group';

interface DeleteTransactionGroupPayload {
  id: string;
  userId: number;
}

export const deleteTransactionGroup = withTransaction(async ({ id, userId }: DeleteTransactionGroupPayload) => {
  const group = await findOwnedTransactionGroup({ id, userId });

  // CASCADE on TransactionGroupItems will clean up join rows
  await group.destroy();

  return { success: true };
});
