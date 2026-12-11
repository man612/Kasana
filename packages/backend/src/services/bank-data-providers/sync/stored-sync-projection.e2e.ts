import { ACCOUNT_STATUSES, BANK_PROVIDER_TYPE, DEACTIVATION_REASON, TRANSACTION_TYPES } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import Accounts from '@models/accounts.model';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';
import { useSelfHost } from '@tests/helpers/self-host';
import { seedSyntheticBankAccount, seedSyntheticBankConnection, persistSyntheticExternalRows, withSyntheticBankOwner } from '@tests/helpers/synthetic-bank';
import { HttpResponse, http } from 'msw';

useSelfHost();

describe('Retained connection status and retired sync boundaries', () => {
  it('returns an empty projection and does not trigger auto-sync for a fresh owner', async () => {
    await withSyntheticBankOwner(async () => {
      const status = await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true });
      expect(status.connectionsNeedingReauth).toEqual([]);
      expect(status.accounts).toEqual([]);
      const check = await helpers.makeRequest({ method: 'get', url: '/bank-data-providers/sync/check' });
      expect(check.statusCode).toBe(200);
      expect(check.body.response.syncTriggered).toBe(false);
    });
  });

  it('lists stored auth failures with only active accounts and excludes manual disconnects and foreign users', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const connection = await seedSyntheticBankConnection({ userId: owner.id });
      await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id });
      const archived = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id });
      await Accounts.update({ status: ACCOUNT_STATUSES.archived }, { where: { id: archived, userId: owner.id } });
      await connection.update({ isActive: false, metadata: { deactivationReason: DEACTIVATION_REASON.AUTH_FAILURE } });
      const manual = await seedSyntheticBankConnection({ userId: owner.id });
      await manual.update({ isActive: false });
      const status = await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true });
      expect(status.connectionsNeedingReauth).toHaveLength(1);
      expect(status.connectionsNeedingReauth[0]).toMatchObject({ connectionId: connection.id, accountsCount: 1 });
      expect(typeof status.connectionsNeedingReauth[0]!.deactivatedAt).toBe('string');
      await withSyntheticBankOwner(async () => {
        expect((await helpers.bankDataProviders.getAccountsSyncStatus({ raw: true })).connectionsNeedingReauth).toEqual([]);
      });
    });
  });

  it.each(Object.values(BANK_PROVIDER_TYPE))('rejects account and connection sync for %s with no outbound or ledger mutation', async (providerType) => {
    await withSyntheticBankOwner(async (owner) => {
      let outbound = 0;
      global.mswMockServer.use(
        http.all(/https?:\/\/(?:[^/]+\.)?(?:akahu\.io|enablebanking\.com|monobank\.ua|simplefin\.org|walutomat\.pl|lunchflow\.app)(?:[/:]|$)/, () => {
          outbound++;
          return new HttpResponse(null, { status: 500 });
        }),
      );
      const connection = await seedSyntheticBankConnection({ userId: owner.id, providerType });
      const accountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id });
      const [id] = await persistSyntheticExternalRows({
        accountId,
        entries: [{ amount: '12.35', transactionType: TRANSACTION_TYPES.expense }],
      });
      const account = (await Accounts.findByPk(accountId))!;
      const row = (await Transactions.findByPk(id))!;
      const accountBefore = account.toJSON();
      const rowBefore = row.toJSON();
      const connectionBefore = connection.toJSON();
      const sync = () => helpers.bankDataProviders.syncConnection({ connectionId: connection.id });
      const single = () => helpers.bankDataProviders.syncTransactionsForAccount({ connectionId: connection.id, accountId });
      expect((await sync()).statusCode).toBe(ERROR_CODES.NotAllowed);
      expect((await single()).statusCode).toBe(ERROR_CODES.NotAllowed);
      const check = await helpers.makeRequest({ method: 'get', url: '/bank-data-providers/sync/check' });
      expect(check.statusCode).toBe(200);
      expect(check.body.response.syncTriggered).toBe(false);
      const load = await helpers.bankDataProviders.loadTransactionsForPeriod({
        connectionId: connection.id,
        accountId,
        from: '2026-01-01T00:00:00.000Z',
        to: '2026-02-01T00:00:00.000Z',
      });
      expect(load.statusCode).toBe(ERROR_CODES.NotAllowed);
      await withSyntheticBankOwner(async () => {
        expect((await sync()).statusCode).toBe(404);
        expect((await single()).statusCode).toBe(404);
      });
      expect((await helpers.bankDataProviders.syncConnection({ connectionId: generateRandomRecordId() })).statusCode).toBe(404);
      await Promise.all([account.reload(), row.reload(), connection.reload()]);
      expect(account.toJSON()).toEqual(accountBefore);
      expect(row.toJSON()).toEqual(rowBefore);
      expect(connection.toJSON()).toEqual(connectionBefore);
      expect(await Transactions.count({ where: { accountId, userId: owner.id } })).toBe(1);
      expect(outbound).toBe(0);
    });
  });
});
