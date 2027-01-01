import { ACCOUNT_CATEGORIES, ACCOUNT_TYPES, isDedicatedFlowAccountCategory } from '@bt/shared/types';
import { NotFoundError } from '@js/errors';
import Accounts from '@models/accounts.model';
import { findTransactions } from '@models/transactions-query';
import { Op } from 'sequelize';

// A consent boundary is issued by the same clock used for transaction creation.
// The UUID cursor lives for one traversal only. A later pass can see late commits.
export async function listIncoming(
  actor: number,
  { accountId, since, after }: { accountId: string; since?: string; after?: string },
) {
  const source = await Accounts.findOne({
    where: { id: accountId, userId: actor, type: ACCOUNT_TYPES.system, currencyCode: 'IDR', status: 'active' },
  });
  if (
    !source ||
    isDedicatedFlowAccountCategory(source.accountCategory) ||
    source.accountCategory === ACCOUNT_CATEGORIES.investment
  )
    throw new NotFoundError({ message: 'Account unavailable.' });
  if (!since) return { actor, accountId, since: new Date().toISOString() };
  const rows = await findTransactions({
    access: { creator: actor },
    planned: 'exclude',
    balanceAdjustments: 'exclude',
    transfers: 'exclude',
    completeness: { page: { offset: 0, limit: 51 } },
    attributes: ['id', 'reviewVersion', 'createdAt'],
    where: { accountId, createdAt: { [Op.gt]: new Date(since) }, ...(after ? { id: { [Op.gt]: after } } : {}) },
    order: [['id', 'ASC']],
  });
  return {
    actor,
    accountId,
    since,
    hasNext: rows.length > 50,
    items: rows.slice(0, 50).map(({ id, reviewVersion, createdAt }) => ({ id, reviewVersion, createdAt })),
  };
}
