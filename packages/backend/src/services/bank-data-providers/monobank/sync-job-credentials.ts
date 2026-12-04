import { ACCOUNT_TYPES, BANK_PROVIDER_TYPE } from '@bt/shared/types';
import type { RecordId } from '@bt/shared/types';
import Accounts from '@models/accounts.model';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { UnrecoverableError } from 'bullmq';

import { monobankTokenFingerprint } from './token-fingerprint';

interface SyncJobBinding {
  userId: number;
  accountId: RecordId;
  connectionId: string;
  externalAccountId: string;
  apiToken?: string;
  credentialFingerprint?: string;
}

/** Deploy compatible readers everywhere before enabling reference-only writes. */
export function syncJobCredentialReference(apiToken: string): {
  apiToken?: string;
  credentialFingerprint?: string;
} {
  if (process.env.MONOBANK_REFERENCE_JOBS === 'true') {
    return { credentialFingerprint: monobankTokenFingerprint(apiToken, 'sync-job') };
  }

  return { apiToken };
}

/** Convert an active legacy job in place only after every worker supports reference jobs. */
export function migrateLegacySyncJobData<T extends SyncJobBinding>(
  job: T,
): (Omit<T, 'apiToken'> & { credentialFingerprint: string }) | undefined {
  if (process.env.MONOBANK_REFERENCE_JOBS !== 'true' || job.credentialFingerprint !== undefined) return;
  if (typeof job.apiToken !== 'string' || !job.apiToken) return;

  const { apiToken, ...rest } = job;
  return { ...rest, credentialFingerprint: monobankTokenFingerprint(apiToken, 'sync-job') };
}

/** Resolve from the encrypted database row; never trust a legacy payload as a credential source. */
export async function resolveSyncJobToken(job: SyncJobBinding): Promise<string> {
  const { userId, accountId, connectionId, externalAccountId } = job;
  if (!externalAccountId) throw new UnrecoverableError('Invalid Monobank sync binding');

  const account = await Accounts.findOne({
    where: {
      id: accountId,
      userId,
      type: ACCOUNT_TYPES.monobank,
      bankDataProviderConnectionId: connectionId,
      externalId: externalAccountId,
    },
  });

  if (!account) throw new UnrecoverableError('Monobank sync account binding no longer exists');

  const connection = await BankDataProviderConnections.findOne({
    where: { id: connectionId, userId, providerType: BANK_PROVIDER_TYPE.MONOBANK, isActive: true },
  });

  if (!connection) throw new UnrecoverableError('Monobank sync connection is unavailable');

  // Decryption failures are not authorization failures; allow the normal retry policy.
  const token = connection.getDecryptedCredentials().apiToken;
  if (typeof token !== 'string' || !token) throw new UnrecoverableError('Invalid stored Monobank credential');

  // Do not use a rotated token on the old token's rate-limit lane. Reference
  // jobs also carry a full keyed identity to disambiguate truncated queue hashes.
  const matches =
    job.credentialFingerprint !== undefined
      ? job.credentialFingerprint === monobankTokenFingerprint(token, 'sync-job') && job.apiToken === undefined
      : typeof job.apiToken === 'string' && job.apiToken === token;

  if (!matches) throw new UnrecoverableError('Monobank sync credential changed; resync required');

  return token;
}
