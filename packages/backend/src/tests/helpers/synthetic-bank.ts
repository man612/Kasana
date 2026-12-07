import { ACCOUNT_TYPES, BANK_PROVIDER_TYPE, type RecordId, type UserInfoResponse } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import Accounts from '@models/accounts.model';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { encryptCredentials } from '@services/bank-data-providers/utils/credential-encryption';

import { buildAccountPayload, createAccount } from './account';
import { asUser, findAppUserByEmail, provisionSecondUserWithBaseCurrency } from './share';
import { getUserInfo } from './user';

/** A fresh, authenticated synthetic owner; never assume a numeric user id or leak cookies. */
export async function withSyntheticBankOwner<T>(fn: (owner: UserInfoResponse) => Promise<T>): Promise<T> {
  const handle = await provisionSecondUserWithBaseCurrency();
  const appUser = await findAppUserByEmail({ email: handle.email });

  return asUser({
    cookies: handle.cookies,
    fn: async () => {
      const owner = await getUserInfo({ raw: true });
      if (owner.id !== appUser.id || owner.email !== handle.email) {
        throw new Error('Synthetic owner session does not match its persisted user');
      }
      return fn(owner);
    },
  });
}

/** Seed a projection fixture, without invoking any registered provider or making network requests. */
export async function seedSyntheticBankConnection({ userId, bankName }: { userId: number; bankName?: string }) {
  const now = new Date();
  return BankDataProviderConnections.create({
    id: generateRandomRecordId(),
    userId,
    providerType: BANK_PROVIDER_TYPE.MONOBANK,
    providerName: 'Synthetic connection',
    isActive: true,
    credentials: encryptCredentials({}),
    metadata: bankName === undefined ? {} : { bankName },
    lastSyncAt: null,
    createdAt: now,
    updatedAt: now,
  });
}

/** Use the normal account API, then attach synthetic provider metadata in the test database. */
export async function seedSyntheticBankAccount({
  userId,
  connectionId,
  iban,
  currencyCode,
}: {
  userId: number;
  connectionId: RecordId;
  iban?: string;
  currencyCode?: string;
}): Promise<RecordId> {
  const owner = await getUserInfo({ raw: true });
  if (owner.id !== userId) throw new Error('Synthetic bank account must be created in the owner session');

  const account = await createAccount({
    payload: buildAccountPayload(currencyCode === undefined ? {} : { currencyCode }),
    raw: true,
  });
  const [updated] = await Accounts.update(
    {
      type: ACCOUNT_TYPES.monobank,
      bankDataProviderConnectionId: connectionId,
      externalId: `synthetic-${account.id}`,
      externalData: iban === undefined ? {} : { iban },
    },
    { where: { id: account.id, userId } },
  );
  if (updated !== 1) throw new Error('Synthetic bank account was not attached to its owner connection');

  return account.id;
}
