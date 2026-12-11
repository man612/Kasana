import { describe, expect, it } from '@jest/globals';
import * as helpers from '@tests/helpers';
import {
  seedSyntheticBankAccount,
  seedSyntheticBankConnection,
  withSyntheticBankOwner,
} from '@tests/helpers/synthetic-bank';

describe('bankLogoDomain on bank connection endpoints', () => {
  describe('GET /bank-data-providers/connections', () => {
    it('returns an empty list when the user has no connections', async () => {
      await withSyntheticBankOwner(async () => {
        const { connections } = await helpers.bankDataProviders.listUserConnections({ raw: true });
        expect(connections).toEqual([]);
      });
    });

    it('resolves matched, unmatched and missing bank names', async () => {
      await withSyntheticBankOwner(async (owner) => {
        const matched = await seedSyntheticBankConnection({ userId: owner.id, bankName: 'mBank' });
        const unmatched = await seedSyntheticBankConnection({
          userId: owner.id,
          bankName: 'Nonexistent Bank XYZ 12345',
        });
        const noBankName = await seedSyntheticBankConnection({ userId: owner.id });

        const { connections } = await helpers.bankDataProviders.listUserConnections({ raw: true });
        expect(connections).toHaveLength(3);

        expect(connections.find((c) => c.id === matched.id)).toMatchObject({
          bankName: 'mBank',
          bankLogoDomain: 'mbank.pl',
        });
        expect(connections.find((c) => c.id === unmatched.id)).toMatchObject({ bankLogoDomain: null });
        expect(connections.find((c) => c.id === noBankName.id)).toMatchObject({ bankName: null, bankLogoDomain: null });
      });
    });
  });

  describe('GET /bank-data-providers/sync/status', () => {
    it('adds connection id, account logo fields and bankLogoDomain to each account', async () => {
      await withSyntheticBankOwner(async (owner) => {
        const matched = await seedSyntheticBankConnection({ userId: owner.id, bankName: 'mBank' });
        const noBankName = await seedSyntheticBankConnection({ userId: owner.id });
        const matchedAccountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId: matched.id });
        const noBankNameAccountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId: noBankName.id });

        const { accounts } = await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true });
        expect(accounts).toHaveLength(2);

        expect(accounts.find((a) => a.accountId === matchedAccountId)).toMatchObject({
          bankDataProviderConnectionId: matched.id,
          bankLogoDomain: 'mbank.pl',
          logoDomain: null,
          logoInitials: null,
          logoColor: null,
          logoIcon: null,
          logoImageId: null,
        });
        expect(accounts.find((a) => a.accountId === noBankNameAccountId)).toMatchObject({
          bankDataProviderConnectionId: noBankName.id,
          bankLogoDomain: null,
        });

        const otherUser = await helpers.provisionSecondUserWithBaseCurrency();
        await helpers.asUser({
          cookies: otherUser.cookies,
          fn: async () => {
            const otherProfile = await helpers.getUserInfo({ raw: true });
            expect(otherProfile.id).not.toBe(owner.id);
            expect(await helpers.bankDataProviders.listUserConnections({ raw: true })).toEqual({ connections: [] });
            const foreignStatus = await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true });
            expect(foreignStatus.accounts).toEqual([]);
          },
        });

        // Verify that the foreign-session check neither leaked the cookie nor
        // removed the owner's persisted connections or linked accounts.
        expect((await helpers.getUserInfo({ raw: true })).id).toBe(owner.id);
        expect((await helpers.bankDataProviders.listUserConnections({ raw: true })).connections).toHaveLength(2);
        expect((await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true })).accounts).toHaveLength(2);
      });
    });
  });

  it('rejects anonymous access to both projections', async () => {
    await helpers.withoutSession(async () => {
      for (const url of ['/bank-data-providers/connections', '/bank-data-providers/sync/status']) {
        const response = await helpers.makeRequest({ method: 'get', url });
        expect(response.statusCode).toBe(401);
      }
    });
  });
});
