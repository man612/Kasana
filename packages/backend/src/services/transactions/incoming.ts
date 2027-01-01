import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  isDedicatedFlowAccountCategory,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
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

export type IncomingComparison = {
  since: string;
  zone: 'WIB' | 'WITA' | 'WIT';
  linked: { id: string; version: string }[];
};

// Call only after locking the owned source account, in the posting transaction.
// Compare the complete set, not just its size. A late commit can have an older
// createdAt or a smaller UUID than the last page cursor seen by the phone.
export async function sameIncomingEntries(
  actor: number,
  accountId: string,
  entry: { time: string; amount: number; transactionType: TRANSACTION_TYPES },
  comparison: IncomingComparison,
) {
  const { since, zone, linked } = comparison;
  const expected = new Map(linked.map((item) => [item.id, item.version]));
  const offset = { WIB: 7, WITA: 8, WIT: 9 }[zone] * 3_600_000;
  const day = 86_400_000;
  const start = Math.floor((Date.parse(entry.time) + offset) / day) * day - offset;
  const boundary = new Date(since);
  if (
    expected.size !== linked.length ||
    expected.size > 256 ||
    !Number.isFinite(start) ||
    !Number.isFinite(boundary.getTime()) ||
    boundary.getTime() > Date.now()
  )
    return false;
  // Consent bounds the feed, not the duplicate check. A matching entry
  // from before consent cannot have been acknowledged by this feed.
  // Check only the approved day/direction/amount. Never send its ID back.
  // The owned account is locked above. Count all booked movements on it,
  // even a transfer leg, a balance adjustment or a collaborator's posting.
  // Only rows eligible for the personal feed may satisfy an acknowledgement.
  const rows = await findTransactions({
    access: { accountOwner: actor },
    planned: 'exclude',
    balanceAdjustments: 'include',
    transfers: 'include',
    completeness: { page: { offset: 0, limit: expected.size + 1 } },
    attributes: ['id', 'reviewVersion', 'createdAt', 'userId', 'transferNature', 'externalData'],
    where: {
      accountId,
      transactionType: entry.transactionType,
      amount: Money.fromDecimal(entry.amount).toCents(),
      time: { [Op.gte]: new Date(start), [Op.lt]: new Date(start + day) },
    },
    order: [['id', 'ASC']],
    lock: true,
  });
  return (
    rows.length === expected.size &&
    rows.every(
      (row) =>
        row.userId === actor &&
        row.transferNature === TRANSACTION_TRANSFER_NATURE.not_transfer &&
        !row.externalData?.balanceAdjustment &&
        row.createdAt.getTime() > boundary.getTime() &&
        expected.get(row.id) === row.reviewVersion,
    )
  );
}
