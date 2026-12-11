import type { BANK_PROVIDER_TYPE, RecordId } from '@bt/shared/types';
import { t } from '@i18n/index';
import { NotAllowedError } from '@js/errors';

// No active bank integration may enqueue work. The import workers have their
// own queues and are deliberately unaffected by this retirement boundary.
export async function enqueueAccountSync(_params: {
  userId: number;
  connectionId: RecordId;
  providerType: BANK_PROVIDER_TYPE;
  accountIds: RecordId[];
}): Promise<void> {
  throw new NotAllowedError({ message: t({ key: 'bankDataProviders.providerNotAvailable' }) });
}
