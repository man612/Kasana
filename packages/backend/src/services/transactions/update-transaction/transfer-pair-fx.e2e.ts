import {
  type RecordId,
  RESOURCE_TYPES,
  SHARE_PERMISSIONS,
  TRANSACTIONS_WRITE_SCOPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import Accounts from '@models/accounts.model';
import Balances from '@models/balances.model';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';

const financialSnapshot = async (id: string) => {
  const row = (await Transactions.findByPk(id))!;
  return {
    id: row.id,
    userId: row.userId,
    accountId: row.accountId,
    categoryId: row.categoryId,
    transferId: row.transferId,
    transferNature: row.transferNature,
    transactionType: row.transactionType,
    time: row.time,
    amount: row.amount.toCents(),
    currencyCode: row.currencyCode,
    refAmount: row.refAmount.toCents(),
    refCurrencyCode: row.refCurrencyCode,
  };
};

const balanceSnapshot = async (accountId: string) => {
  const account = (await Accounts.findByPk(accountId))!;
  const history = await Balances.findAll({ where: { accountId }, order: [['date', 'ASC']] });
  return {
    current: account.currentBalance.toCents(),
    ref: account.refCurrentBalance.toCents(),
    history: history.map((row) => ({ id: row.id, date: row.date, amount: row.amount.toCents() })),
  };
};

const createLeg = async (payload: Parameters<typeof helpers.buildTransactionPayload>[0]) => {
  const response = await helpers.makeRequest<[{ id: RecordId }]>({
    method: 'post',
    url: '/transactions',
    payload: helpers.buildTransactionPayload({ ...payload, note: 'Original note' }),
  });
  if (response.statusCode !== 200) {
    throw new Error(`Synthetic leg creation failed: HTTP ${response.statusCode} (${response.body.code})`);
  }
  expect(response.body.status).toBe('success');
  expect(response.body.response).toHaveLength(1);
  return response.body.response[0]!;
};

describe('Paired transfer reference currency on metadata edits', () => {
  it('preserves both reference currencies from either leg and rejects inaccessible opposite writes', async () => {
    const idr = await helpers.provisionSecondUserWithBaseCurrency({ currencyCode: 'IDR' });
    const usd = await helpers.provisionSecondUserWithBaseCurrency({ currencyCode: 'USD' });
    const { destination, credit } = await helpers.asUser({
      cookies: usd.cookies,
      fn: async () => {
        const account = await helpers.createAccount({
          payload: helpers.buildAccountPayload({ currencyCode: 'USD', initialBalance: 20 }),
          raw: true,
        });
        const category = await helpers.addCustomCategory({
          name: 'USD transfer category',
          color: '#00FF00',
          raw: true,
        });
        const leg = await createLeg({
          accountId: account.id,
          categoryId: category.id,
          amount: 10,
          transactionType: TRANSACTION_TYPES.income,
        });
        return { destination: account, credit: leg };
      },
    });
    const invitation = await helpers.asUser({
      cookies: usd.cookies,
      fn: () =>
        helpers.createShareInvitation({
          inviteeEmail: idr.email,
          resourceType: RESOURCE_TYPES.account,
          resourceId: destination.id,
          permission: SHARE_PERMISSIONS.write,
          policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.all },
          raw: true,
        }),
    });
    const { source, debit } = await helpers.asUser({
      cookies: idr.cookies,
      fn: async () => {
        const accepted = await helpers.acceptShareInvitation({ token: invitation.token, raw: false });
        expect(accepted.statusCode).toBe(200);
        // An authorized reverse-leg edit must not need external FX rates.
        await helpers.addUserCurrenciesWithRates({
          currencies: [{ currencyCode: 'USD', exchangeRate: 16500, liveRateUpdate: false }],
          raw: true,
        });
        const senderAccount = await helpers.createAccount({
          payload: helpers.buildAccountPayload({ currencyCode: 'IDR', initialBalance: 200000 }),
          raw: true,
        });
        const category = await helpers.addCustomCategory({
          name: 'IDR transfer category',
          color: '#00FF00',
          raw: true,
        });
        const outgoing = await createLeg({
          accountId: senderAccount.id,
          categoryId: category.id,
          amount: 165000,
          transactionType: TRANSACTION_TYPES.expense,
        });
        // Build the existing pair through the authorized public link path. Do not
        // couple this edit/rollback regression to cross-owner pair creation.
        const linked = await helpers.linkTransactions({ payload: { ids: [[outgoing.id, credit.id]] } });
        expect(linked.statusCode).toBe(200);
        return { source: senderAccount, debit: outgoing };
      },
    });
    const ids = [debit.id, credit.id];
    const snapshot = async () => ({
      rows: await Promise.all(ids.map(financialSnapshot)),
      balances: await Promise.all([source.id, destination.id].map(balanceSnapshot)),
    });
    const before = await snapshot();
    expect(before.rows[0]).toMatchObject({
      userId: source.userId,
      amount: 16500000,
      currencyCode: 'IDR',
      refAmount: 16500000,
      refCurrencyCode: 'IDR',
    });
    expect(before.rows[1]).toMatchObject({
      userId: destination.userId,
      amount: 1000,
      currencyCode: 'USD',
      refAmount: 1000,
      refCurrencyCode: 'USD',
    });
    expect(source.userId).not.toBe(destination.userId);
    expect(before.rows[0]!.transferId).toBeTruthy();
    expect(before.rows[0]!.transferId).toBe(before.rows[1]!.transferId);
    expect(before.balances[0]).toMatchObject({ current: 3500000, ref: 3500000 });
    expect(before.balances[1]).toMatchObject({ current: 3000, ref: 3000 });

    for (const id of ids) {
      const note = `Authorized edit of ${id}`;
      const updated = await helpers.asUser({
        cookies: idr.cookies,
        fn: () => helpers.updateTransaction({ id, payload: { note }, raw: true }),
      });
      expect(updated.map((row) => row!.id)).toEqual([id, ids.find((other) => other !== id)]);
      expect(await snapshot()).toEqual(before);
      for (const txId of ids) {
        expect((await Transactions.findByPk(txId))!.note).toBe(note);
      }
    }

    // USD owns its leg, but has no write share to the IDR source. A note-only
    // edit must still fail at opposite authorization and roll back the base note.
    const beforeRejected = await Promise.all(ids.map(async (id) => (await Transactions.findByPk(id))!.note));
    const rejected = await helpers.asUser({
      cookies: usd.cookies,
      fn: () => helpers.updateTransaction({ id: credit.id, payload: { note: 'Forbidden edit' } }),
    });
    expect(rejected.statusCode).toBe(ERROR_CODES.NotFoundError);
    expect(await snapshot()).toEqual(before);
    expect(await Promise.all(ids.map(async (id) => (await Transactions.findByPk(id))!.note))).toEqual(beforeRejected);
  }, 30000);

  it('preserves same-owner references on notes and retains explicit date and zero-amount edits', async () => {
    const source = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: 100 }),
      raw: true,
    });
    const destination = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: 200 }),
      raw: true,
    });
    const [debit, credit] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: source.id,
        amount: 12.25,
        destinationAmount: 12.25,
        destinationAccountId: destination.id,
        transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
      }),
      raw: true,
    });
    const ids = [debit.id, credit!.id];
    const before = await Promise.all(ids.map(financialSnapshot));
    const beforeBalances = await Promise.all([source.id, destination.id].map(balanceSnapshot));
    await helpers.updateTransaction({ id: debit.id, payload: { note: 'Same owner edit' }, raw: true });
    expect(await Promise.all(ids.map(financialSnapshot))).toEqual(before);
    expect(await Promise.all([source.id, destination.id].map(balanceSnapshot))).toEqual(beforeBalances);
    for (const id of ids) {
      const row = await financialSnapshot(id);
      expect(row.amount).toBe(1225);
      expect(row.refAmount).toBe(1225);
      expect(row.refCurrencyCode).toBe(global.BASE_CURRENCY.code);
      expect((await Transactions.findByPk(id))!.note).toBe('Same owner edit');
    }

    const date = new Date(before[0]!.time.getTime() + 1000);
    await helpers.updateTransaction({ id: debit.id, payload: { time: date.toISOString() }, raw: true });
    for (const id of ids) {
      expect((await financialSnapshot(id)).time).toEqual(date);
    }
    await helpers.updateTransaction({ id: debit.id, payload: { amount: 0 }, raw: true });
    for (const id of ids) {
      expect(await financialSnapshot(id)).toMatchObject({ amount: 0, refAmount: 0, time: date });
    }
    expect((await balanceSnapshot(source.id)).current).toBe(10000);
    expect((await balanceSnapshot(destination.id)).current).toBe(20000);
  });
});
