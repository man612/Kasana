import { withTransaction } from '@services/common/with-transaction';

import { findOwnedTransactionGroup } from './find-owned-transaction-group';

interface UpdateTransactionGroupPayload {
  id: string;
  userId: number;
  name?: string;
  note?: string | null;
  icon?: string | null;
  iconColor?: string | null;
}

export const updateTransactionGroup = withTransaction(async (payload: UpdateTransactionGroupPayload) => {
  const { id, userId, name, note, icon, iconColor } = payload;

  const group = await findOwnedTransactionGroup({ id, userId });

  await group.update({
    ...(name !== undefined && { name }),
    ...(note !== undefined && { note }),
    ...(icon !== undefined && { icon }),
    ...(iconColor !== undefined ? { iconColor } : icon === null && { iconColor: null }),
  });

  return group;
});
