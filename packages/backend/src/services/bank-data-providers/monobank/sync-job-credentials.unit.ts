import { ACCOUNT_TYPES, BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import Accounts from '@models/accounts.model';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { UnrecoverableError } from 'bullmq';

import { resolveSyncJobToken } from './sync-job-credentials';
import { monobankTokenFingerprint } from './token-fingerprint';

jest.mock('@models/accounts.model', () => ({
  __esModule: true,
  default: { findOne: jest.fn() },
}));
jest.mock('@models/bank-data-provider-connections.model', () => ({
  __esModule: true,
  default: { findOne: jest.fn() },
}));

const accountLookup = jest.mocked(Accounts.findOne);
const connectionLookup = jest.mocked(BankDataProviderConnections.findOne);
const token = 'synthetic-current-token';
const binding = {
  userId: 42,
  accountId: generateRandomRecordId(),
  connectionId: generateRandomRecordId(),
  externalAccountId: 'external-account',
};

beforeEach(() => {
  jest.resetAllMocks();
  accountLookup.mockResolvedValue({} as Accounts);
  connectionLookup.mockResolvedValue({
    getDecryptedCredentials: () => ({ apiToken: token }),
  } as BankDataProviderConnections);
});

describe('resolveSyncJobToken', () => {
  it('resolves both legacy and reference payloads from the current database credential', async () => {
    await expect(resolveSyncJobToken({ ...binding, apiToken: token })).resolves.toBe(token);
    await expect(
      resolveSyncJobToken({ ...binding, credentialFingerprint: monobankTokenFingerprint(token, 'sync-job') }),
    ).resolves.toBe(token);

    expect(accountLookup).toHaveBeenCalledWith({
      where: {
        id: binding.accountId,
        userId: binding.userId,
        type: ACCOUNT_TYPES.monobank,
        bankDataProviderConnectionId: binding.connectionId,
        externalId: binding.externalAccountId,
      },
    });
    expect(connectionLookup).toHaveBeenCalledWith({
      where: {
        id: binding.connectionId,
        userId: binding.userId,
        providerType: BANK_PROVIDER_TYPE.MONOBANK,
        isActive: true,
      },
    });
  });

  it('rejects an absent or mismatched account before reading any credential', async () => {
    accountLookup.mockResolvedValue(null);
    await expect(resolveSyncJobToken({ ...binding, apiToken: token })).rejects.toBeInstanceOf(UnrecoverableError);
    expect(connectionLookup).not.toHaveBeenCalled();
  });

  it('rejects a deleted, disabled or mismatched connection', async () => {
    connectionLookup.mockResolvedValue(null);
    await expect(resolveSyncJobToken({ ...binding, apiToken: token })).rejects.toBeInstanceOf(UnrecoverableError);
  });

  it('rejects a rotated token in both formats without falling back to the queued credential', async () => {
    const old = 'synthetic-old-token';
    await expect(resolveSyncJobToken({ ...binding, apiToken: old })).rejects.toBeInstanceOf(UnrecoverableError);
    await expect(
      resolveSyncJobToken({ ...binding, credentialFingerprint: monobankTokenFingerprint(old, 'sync-job') }),
    ).rejects.toBeInstanceOf(UnrecoverableError);
  });

  it('rejects missing or ambiguous credential references', async () => {
    await expect(resolveSyncJobToken(binding)).rejects.toBeInstanceOf(UnrecoverableError);
    await expect(
      resolveSyncJobToken({
        ...binding,
        apiToken: token,
        credentialFingerprint: monobankTokenFingerprint(token, 'sync-job'),
      }),
    ).rejects.toBeInstanceOf(UnrecoverableError);
  });

  it('does not turn a database failure into a terminal authorization rejection', async () => {
    accountLookup.mockRejectedValue(new Error('synthetic database outage'));
    await expect(resolveSyncJobToken({ ...binding, apiToken: token })).rejects.toThrow('synthetic database outage');
  });
});
