import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import TransactionGroups from '@models/transaction-groups.model';
import type { Includeable } from 'sequelize';

/** Owner-scoped lookup; callers retain their own transaction and hydration boundaries. */
export const findOwnedTransactionGroup = ({
  id,
  userId,
  include,
}: {
  id: string;
  userId: number;
  include?: Includeable[];
}) =>
  findOrThrowNotFound({
    query: TransactionGroups.findOne({
      where: { id, userId },
      ...(include !== undefined && { include }),
    }),
    message: t({ key: 'transactionGroups.notFound' }),
  });
