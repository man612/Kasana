import { TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import type Transactions from '@models/transactions.model';

import type { UpdateTransactionParams } from '../types';

const METADATA_FIELDS = new Set(['id', 'userId', 'note', 'externalUrl', 'externalReference', 'location', 'tagIds']);

/**
 * Preserve both reference bases when no financial field is supplied. Tag replacement
 * is already validated and scoped by the caller in the parent transaction.
 */
export const isTransferMetadataOnlyUpdate = (
  payload: UpdateTransactionParams,
  prevData: Pick<Transactions, 'transferNature'> & { transferId: Transactions['transferId'] | null },
): boolean =>
  Boolean(prevData.transferId) &&
  prevData.transferNature === TRANSACTION_TRANSFER_NATURE.common_transfer &&
  Object.entries(payload).every(([key, value]) => value === undefined || METADATA_FIELDS.has(key));
