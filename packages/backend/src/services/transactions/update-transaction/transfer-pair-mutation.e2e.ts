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

const createAccount = ({ initialBalance }: { initialBalance: number }) =>
  helpers.createAccount({ payload: helpers.buildAccountPayload({ initialBalance }), raw: true });

const balanceSnapshot = async ({ accountId }: { accountId: RecordId }) => {
  const account = await Accounts.findByPk(accountId);
  const history = await Balances.findAll({ where: { accountId }, order: [['date', 'ASC']] });
  return {
    current: account!.currentBalance.toCents(),
    ref: account!.refCurrentBalance.toCents(),
    history: history.map((row) => ({ id: row.id, date: row.date, cents: row.amount.toCents() })),
  };
};

const assertBalance = async ({ accountId, cents }: { accountId: RecordId; cents: number }) => {
  const balance = await balanceSnapshot({ accountId });
  expect(balance.current).toBe(cents);
  expect(balance.ref).toBe(cents);
  expect(balance.history.at(-1)!.cents).toBe(cents);
};

const pairSnapshot = async ({ ids, accountIds }: { ids: RecordId[]; accountIds: RecordId[] }) => ({
  rows: (await Transactions.findAll({ where: { id: ids }, paranoid: false, order: [['id', 'ASC']] })).map((row) =>
    row.get({ plain: true }),
  ),
  balances: await Promise.all(accountIds.map((accountId) => balanceSnapshot({ accountId }))),
});

describe('Paired transfer mutation boundary', () => {
  it('moves the opposite leg, mirrors zero, reapplies and unlinks without replacing either row', async () => {
    const source = await createAccount({ initialBalance: 1000 });
    const previousDestination = await createAccount({ initialBalance: 2000 });
    const nextDestination = await createAccount({ initialBalance: 3000 });
    const [base, opposite] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: source.id,
        amount: 125.25,
        transactionType: TRANSACTION_TYPES.expense,
        transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
        destinationAccountId: previousDestination.id,
        destinationAmount: 125.25,
      }),
      raw: true,
    });
    const pairId = base.transferId;
    expect(pairId).toBeTruthy();
    const assertPair = async ({ accountId, cents }: { accountId: RecordId; cents: number }) => {
      const rows = await Transactions.findAll({ where: { transferId: pairId } });
      expect(rows).toHaveLength(2);
      const debit = rows.find((row) => row.id === base.id)!;
      const credit = rows.find((row) => row.id === opposite!.id)!;
      expect(debit).toMatchObject({
        accountId: source.id,
        userId: source.userId,
        transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
        transactionType: TRANSACTION_TYPES.expense,
      });
      expect(credit).toMatchObject({
        accountId,
        userId: source.userId,
        transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
        transactionType: TRANSACTION_TYPES.income,
      });
      for (const row of [debit, credit]) {
        expect(row.amount.toCents()).toBe(cents);
        expect(row.refAmount.toCents()).toBe(cents);
      }
    };
    await assertPair({ accountId: previousDestination.id, cents: 12525 });
    await assertBalance({ accountId: source.id, cents: 87475 });
    await assertBalance({ accountId: previousDestination.id, cents: 212525 });

    const moved = await helpers.updateTransaction({
      id: base.id,
      payload: { amount: 250.75, destinationAccountId: nextDestination.id },
      raw: true,
    });
    expect(moved.map((row) => row!.id)).toEqual([base.id, opposite!.id]);
    await assertPair({ accountId: nextDestination.id, cents: 25075 });
    await assertBalance({ accountId: source.id, cents: 74925 });
    await assertBalance({ accountId: previousDestination.id, cents: 200000 });
    await assertBalance({ accountId: nextDestination.id, cents: 325075 });

    const zero = await helpers.updateTransaction({ id: base.id, payload: { amount: 0 }, raw: true });
    expect(zero.map((row) => row!.id)).toEqual([base.id, opposite!.id]);
    await assertPair({ accountId: nextDestination.id, cents: 0 });
    await assertBalance({ accountId: source.id, cents: 100000 });
    await assertBalance({ accountId: nextDestination.id, cents: 300000 });

    await helpers.updateTransaction({ id: base.id, payload: { amount: 50.25 }, raw: true });
    await assertPair({ accountId: nextDestination.id, cents: 5025 });
    const ids = [base.id, opposite!.id];
    const accountIds = [source.id, previousDestination.id, nextDestination.id];
    const beforeUnlink = await pairSnapshot({ ids, accountIds });
    const unlinked = await helpers.updateTransaction({
      id: base.id,
      payload: { transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer },
      raw: true,
    });
    expect(unlinked.map((row) => row!.id)).toEqual([base.id]);
    expect(unlinked[0]).toMatchObject({ transferId: null, transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer });
    expect(await Transactions.count({ where: { transferId: pairId } })).toBe(0);
    const standalone = await Transactions.findAll({ where: { id: ids }, order: [['id', 'ASC']] });
    expect(standalone.map((row) => row.id)).toEqual([...ids].sort());
    for (const row of standalone) {
      expect(row.transferId).toBeNull();
      expect(row.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
      expect(row.amount.toCents()).toBe(5025);
      expect(row.refAmount.toCents()).toBe(5025);
    }
    expect((await pairSnapshot({ ids, accountIds })).balances).toEqual(beforeUnlink.balances);
    await assertBalance({ accountId: source.id, cents: 94975 });
    await assertBalance({ accountId: previousDestination.id, cents: 200000 });
    await assertBalance({ accountId: nextDestination.id, cents: 305025 });
  });

  it('rolls back a base write when the opposite account is inaccessible, while an authorized caller can edit the pair', async () => {
    const source = await createAccount({ initialBalance: 1000 });
    const [debit] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: source.id, amount: 125.25, note: 'Original debit' }),
      raw: true,
    });
    const recipient = await helpers.provisionSecondUserWithBaseCurrency();
    const invitation = await helpers.createShareInvitation({
      inviteeEmail: recipient.email,
      resourceType: RESOURCE_TYPES.account,
      resourceId: source.id,
      permission: SHARE_PERMISSIONS.write,
      policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.all },
      raw: true,
    });
    const { destination, credit } = await helpers.asUser({
      cookies: recipient.cookies,
      fn: async () => {
        await helpers.acceptShareInvitation({ token: invitation.token, raw: true });
        const recipientAccount = await createAccount({ initialBalance: 2000 });
        const category = await helpers.addCustomCategory({ name: 'Recipient category', color: '#00FF00', raw: true });
        const [recipientCredit] = await helpers.createTransaction({
          payload: helpers.buildTransactionPayload({
            accountId: recipientAccount.id,
            amount: 125.25,
            transactionType: TRANSACTION_TYPES.income,
            categoryId: category.id,
          }),
          raw: true,
        });
        await helpers.linkTransactions({ payload: { ids: [[debit.id, recipientCredit.id]] }, raw: true });
        return { destination: recipientAccount, credit: recipientCredit };
      },
    });
    const ids = [debit.id, credit.id];
    const accountIds = [source.id, destination.id];
    const before = await pairSnapshot({ ids, accountIds });
    const linkedDebit = await Transactions.findByPk(debit.id);
    const linkedCredit = await Transactions.findByPk(credit.id);
    expect(linkedDebit!.transferId).toBeTruthy();
    expect(linkedDebit!.transferId).toBe(linkedCredit!.transferId);
    await assertBalance({ accountId: source.id, cents: 87475 });
    await assertBalance({ accountId: destination.id, cents: 212525 });

    // The source owner never received a share of the recipient's account.
    const rejected = await helpers.updateTransaction({
      id: debit.id,
      payload: { amount: 99.75, note: 'Must roll back' },
    });
    expect(rejected.statusCode).toBe(ERROR_CODES.NotFoundError);
    expect(await pairSnapshot({ ids, accountIds })).toEqual(before);

    const rejectedUnlink = await helpers.updateTransaction({
      id: debit.id,
      payload: { transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer },
    });
    expect(rejectedUnlink.statusCode).toBe(ERROR_CODES.NotFoundError);
    expect(await pairSnapshot({ ids, accountIds })).toEqual(before);

    const accepted = await helpers.asUser({
      cookies: recipient.cookies,
      fn: () => helpers.updateTransaction({ id: debit.id, payload: { note: 'Authorized edit' }, raw: true }),
    });
    expect(accepted.map((row) => row!.id)).toEqual([debit.id, credit.id]);
    const afterDebit = await Transactions.findByPk(debit.id);
    const afterCredit = await Transactions.findByPk(credit.id);
    expect(afterDebit).toMatchObject({
      userId: source.userId,
      note: 'Authorized edit',
      transferId: linkedDebit!.transferId,
    });
    expect(afterCredit).toMatchObject({
      userId: destination.userId,
      note: 'Authorized edit',
      transferId: linkedDebit!.transferId,
      categoryId: linkedCredit!.categoryId,
    });
    for (const row of [afterDebit!, afterCredit!]) {
      expect(row.amount.toCents()).toBe(12525);
      expect(row.refAmount.toCents()).toBe(12525);
    }
    expect((await pairSnapshot({ ids, accountIds })).balances).toEqual(before.balances);
  }, 30000);
});
