import {
  ACCOUNT_TYPES,
  BANK_PROVIDER_TYPE,
  type RecordId,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type UserInfoResponse,
} from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { Money } from '@common/types/money';
import Accounts from '@models/accounts.model';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { encryptCredentials } from '@services/bank-data-providers/utils/credential-encryption';
import { createTransaction } from '@services/transactions/create-transaction';

import { buildAccountPayload, createAccount, createAccountWithNewCurrency, getAccount } from './account';
import { asUser, findAppUserByEmail, provisionSecondUserWithBaseCurrency } from './share';
import { getTransactions } from './transactions';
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

/**
 * Model only the persisted linked-account boundary, not a provider connection
 * protocol. Use the authenticated owner's existing manual account and leave
 * all ledger amounts, transaction types and balances untouched.
 */
export async function attachSyntheticBankAccount({ accountId }: { accountId: string }) {
  const owner = await getUserInfo({ raw: true });
  const account = await Accounts.findOne({ where: { id: accountId, userId: owner.id } });
  if (!account || account.type !== ACCOUNT_TYPES.system || account.bankDataProviderConnectionId) {
    throw new Error('Synthetic linked-account fixture requires an owned manual account');
  }
  const connection = await seedSyntheticBankConnection({ userId: owner.id });
  await account.update({
    type: ACCOUNT_TYPES.monobank,
    bankDataProviderConnectionId: connection.id,
    externalId: `synthetic-${account.id}`,
  });
  return { account, connection };
}

/**
 * Seed settled external ledger rows through the real normalized write service.
 * No provider registration, mocked external HTTP, queue or sleep.
 */
export async function seedSyntheticExternalLedger({
  currencyCode,
  entries = [
    { amount: '125.50', transactionType: TRANSACTION_TYPES.expense },
    { amount: '240.75', transactionType: TRANSACTION_TYPES.income },
  ],
}: {
  currencyCode?: string;
  entries?: { amount: string; transactionType: TRANSACTION_TYPES; time?: Date }[];
} = {}) {
  const owner = await getUserInfo({ raw: true });
  const manual = currencyCode
    ? (await createAccountWithNewCurrency({ currency: currencyCode })).account
    : await createAccount({ raw: true });
  const { account } = await attachSyntheticBankAccount({ accountId: manual.id });
  for (const entry of entries) {
    await createTransaction({
      userId: owner.id,
      accountId: account.id,
      accountType: ACCOUNT_TYPES.monobank,
      categoryId: owner.defaultCategoryId,
      transactionType: entry.transactionType,
      transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
      amount: Money.fromDecimal(entry.amount),
      time: entry.time ?? new Date(),
      originalId: generateRandomRecordId(),
      note: 'Synthetic external ledger row',
    });
  }
  return {
    account: await getAccount({ id: account.id, raw: true }),
    transactions: await getTransactions({ accountIds: [account.id], raw: true }),
  };
}
