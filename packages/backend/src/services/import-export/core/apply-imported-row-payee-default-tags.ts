import type { ImportError } from '@bt/shared/types';
import { logger } from '@js/utils/logger';
import { applyPayeeDefaultTags } from '@services/payees/apply-default-tags';

/**
 * Restore the add-only union for a new, committed import row that supplied its
 * own tags. Never describe a failure here as a failed transaction import: the
 * caller has already counted the row and recorded its balance contribution.
 */
export async function applyImportedRowPayeeDefaultTags({
  userId,
  transactionId,
  payeeId,
  rowIndex,
  failureLogMessage,
}: {
  userId: number;
  transactionId: string;
  payeeId: string;
  rowIndex: number;
  failureLogMessage: string;
}): Promise<ImportError | undefined> {
  try {
    await applyPayeeDefaultTags({ accountOwnerUserId: userId, transactionId, payeeId });
  } catch (err) {
    logger.error({ message: failureLogMessage, error: err as Error });
    return {
      rowIndex,
      code: 'payee-default-tags-failed',
      error: 'Transaction was imported, but the payee default tags could not be applied',
    };
  }
}
