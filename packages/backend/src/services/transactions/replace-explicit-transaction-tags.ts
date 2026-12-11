import { t } from '@i18n/index';
import { ValidationError } from '@js/errors';
import Tags from '@models/tags.model';
import type Transactions from '@models/transactions.model';
import { DOMAIN_EVENTS, eventBus } from '@services/common/event-bus';

/**
 * Explicit replacement for an already-authorized transaction write. Tags are
 * caller-owned, not account-owner-owned. Preserve duplicate-ID rejection and
 * event timing; the parent service owns the transaction and payment-leg sync.
 * Omitted input is handled by the caller, never interpreted as a clear here.
 */
export const replaceExplicitTransactionTags = async ({
  transaction,
  userId,
  tagIds,
}: {
  transaction: Transactions;
  userId: number;
  tagIds: string[];
}): Promise<void> => {
  if (tagIds.length === 0) {
    await transaction.$set('tags', []);
    return;
  }

  const userTags = await Tags.findAll({
    where: { userId, id: tagIds },
    attributes: ['id'],
  });
  if (userTags.length !== tagIds.length) {
    throw new ValidationError({ message: t({ key: 'transactions.invalidTagIds' }) });
  }
  await transaction.$set('tags', tagIds);
  eventBus.emit(DOMAIN_EVENTS.TRANSACTIONS_TAGGED, { tagIds, userId });
};
