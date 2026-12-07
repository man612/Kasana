import { ACCOUNT_TYPES, BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import Accounts from '@models/accounts.model';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { encryptCredentials } from '@services/bank-data-providers/utils/credential-encryption';
import * as helpers from '@tests/helpers';

// Exercise the persisted projection, not any provider's OAuth or network
// protocol. The existing type is only a required schema discriminator.
const seedConnection = async ({ bankName, withAccount }: { bankName?: string; withAccount: boolean }) => {
  const connection = await BankDataProviderConnections.create({
    userId: global.userId,
    providerType: BANK_PROVIDER_TYPE.MONOBANK,
    providerName: 'Synthetic connection',
    isActive: true,
    credentials: encryptCredentials({}),
    metadata: bankName === undefined ? {} : { bankName },
  });

  if (!withAccount) return { connectionId: connection.id, accountId: null };

  const account = await helpers.createAccount({ raw: true });
  await Accounts.update(
    {
      type: ACCOUNT_TYPES.monobank,
      bankDataProviderConnectionId: connection.id,
      externalId: `synthetic-${account.id}`,
    },
    { where: { id: account.id, userId: global.userId } },
  );

  return { connectionId: connection.id, accountId: account.id };
};

describe('bankLogoDomain on bank connection endpoints', () => {
  describe('GET /bank-data-providers/connections', () => {
    it('returns an empty list when the user has no connections', async () => {
      const { connections } = await helpers.bankDataProviders.listUserConnections({ raw: true });
      expect(connections).toEqual([]);
    });

    it('resolves matched, unmatched and missing bank names', async () => {
      const matched = await seedConnection({ bankName: 'mBank', withAccount: false });
      const unmatched = await seedConnection({ bankName: 'Nonexistent Bank XYZ 12345', withAccount: false });
      const { connectionId: noBankNameId } = await seedConnection({ withAccount: false });

      const { connections } = await helpers.bankDataProviders.listUserConnections({ raw: true });

      expect(connections.find((c) => c.id === matched.connectionId)).toMatchObject({
        bankName: 'mBank',
        bankLogoDomain: 'mbank.pl',
      });
      expect(connections.find((c) => c.id === unmatched.connectionId)).toMatchObject({ bankLogoDomain: null });
      expect(connections.find((c) => c.id === noBankNameId)).toMatchObject({ bankName: null, bankLogoDomain: null });
    });
  });

  describe('GET /bank-data-providers/sync/status', () => {
    it('adds connection id, account logo fields and bankLogoDomain to each account', async () => {
      const matched = await seedConnection({ bankName: 'mBank', withAccount: true });
      const noBankName = await seedConnection({ withAccount: true });

      const { accounts } = await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true });

      expect(accounts.find((a) => a.accountId === matched.accountId)).toMatchObject({
        bankDataProviderConnectionId: matched.connectionId,
        bankLogoDomain: 'mbank.pl',
        logoDomain: null,
        logoInitials: null,
        logoColor: null,
        logoIcon: null,
        logoImageId: null,
      });
      expect(accounts.find((a) => a.accountId === noBankName.accountId)).toMatchObject({
        bankDataProviderConnectionId: noBankName.connectionId,
        bankLogoDomain: null,
      });

      const otherUser = await helpers.provisionSecondUserWithBaseCurrency();
      await helpers.asUser({
        cookies: otherUser.cookies,
        fn: async () => {
          expect(await helpers.bankDataProviders.listUserConnections({ raw: true })).toEqual({ connections: [] });
          const foreignStatus = await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true });
          expect(foreignStatus.accounts).toEqual([]);
        },
      });
    });
  });
});
