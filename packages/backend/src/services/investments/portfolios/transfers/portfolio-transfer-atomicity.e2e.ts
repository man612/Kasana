import { API_RESPONSE_STATUS, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import Accounts from '@models/accounts.model';
import Balances from '@models/balances.model';
import { namespace } from '@models/connection';
import PortfolioBalances from '@models/investments/portfolio-balances.model';
import PortfolioTransfers from '@models/investments/portfolio-transfers.model';
import Transactions from '@models/transactions.model';
import { withTransaction } from '@services/common/with-transaction';
import * as helpers from '@tests/helpers';
import { format, startOfDay } from 'date-fns';
import type { Transaction } from 'sequelize';

import { deletePortfolioTransfer } from './delete-portfolio-transfer.service';
import { linkTransactionToPortfolio } from './link-transaction-to-portfolio.service';
import { unlinkTransactionFromPortfolio } from './unlink-transaction-from-portfolio.service';

const cases = [
  { kind: 'deposit', existing: false, expense: true },
  { kind: 'withdrawal', existing: false, expense: false },
  { kind: 'withdrawal', existing: true, expense: false },
  { kind: 'link', existing: true, expense: true },
  { kind: 'link', existing: true, expense: false },
] as const;

const signedCents = (row: Transactions) =>
  row.transactionType === TRANSACTION_TYPES.expense ? -row.amount.toCents() : row.amount.toCents();

const rowSnapshot = (row: Transactions) => ({
  id: row.id,
  userId: row.userId,
  accountId: row.accountId,
  categoryId: row.categoryId,
  amount: row.amount.toCents(),
  refAmount: row.refAmount.toCents(),
  signedAmount: signedCents(row),
  transactionType: row.transactionType,
  transferNature: row.transferNature,
  transferId: row.transferId,
  currencyCode: row.currencyCode,
  refCurrencyCode: row.refCurrencyCode,
  time: row.time,
  note: row.note,
});

const setup = async () => {
  const owner = await helpers.getUserInfo({ raw: true });
  const account = await helpers.createAccount({
    payload: helpers.buildAccountPayload({ initialBalance: 1000 }),
    raw: true,
  });
  const portfolio = await helpers.createPortfolio({ raw: true });
  const currencyCode = account.currencyCode;
  expect(account.userId).toBe(owner.id);
  expect(portfolio.userId).toBe(owner.id);
  expect(currencyCode).toBe(global.BASE_CURRENCY.code);
  await helpers.updatePortfolioBalance({
    portfolioId: portfolio.id,
    currencyCode,
    setAvailableCash: '500',
    setTotalCash: '500',
  });

  const day = startOfDay(new Date());
  const date = format(day, 'yyyy-MM-dd');
  const createManual = async (amount: number, type: TRANSACTION_TYPES) => {
    const [row] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: account.id,
        amount,
        transactionType: type,
        time: day.toISOString(),
      }),
      raw: true,
    });
    return row!;
  };
  const control = await createManual(10.11, TRANSACTION_TYPES.income);

  const readState = async (transaction: Transaction | null = null) => {
    const storedAccount = (await Accounts.findByPk(account.id, { transaction }))!;
    const cash = (await PortfolioBalances.findOne({
      where: { portfolioId: portfolio.id, currencyCode },
      transaction,
    }))!;
    const rows = await Transactions.findAll({
      where: { userId: owner.id, accountId: account.id },
      order: [['id', 'ASC']],
      paranoid: false,
      transaction,
    });
    const history = await Balances.findAll({
      where: { accountId: account.id },
      order: [
        ['date', 'ASC'],
        ['id', 'ASC'],
      ],
      transaction,
    });
    const transfers = await PortfolioTransfers.findAll({
      where: { userId: owner.id },
      order: [['id', 'ASC']],
      transaction,
    });
    return {
      balance: storedAccount.currentBalance.toCents(),
      refBalance: storedAccount.refCurrentBalance.toCents(),
      cash: [cash.availableCash, cash.totalCash, cash.refAvailableCash, cash.refTotalCash].map((value) =>
        value.toCents(),
      ),
      rows: rows.map(rowSnapshot),
      history: history.map((row) => ({ id: row.id, date: row.date, amount: row.amount.toCents() })),
      transfers: transfers.map((row) => ({
        id: row.id,
        userId: row.userId,
        transactionId: row.transactionId,
        fromAccountId: row.fromAccountId,
        toAccountId: row.toAccountId,
        fromPortfolioId: row.fromPortfolioId,
        toPortfolioId: row.toPortfolioId,
        amount: row.amount.toCents(),
        refAmount: row.refAmount.toCents(),
        currencyCode: row.currencyCode,
        affectsCash: row.affectsCash,
        metaData: row.metaData,
      })),
    };
  };

  return { owner, account, portfolio, currencyCode, date, createManual, control, readState };
};

describe('Portfolio transfer late cash-write atomicity', () => {
  it.each(cases)(
    'rolls back $kind (existing=$existing, expense=$expense) and retries once',
    async ({ kind, existing, expense }) => {
      const { owner, account, portfolio, currencyCode, date, createManual, control, readState } = await setup();
      const transactionType = expense ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income;
      const target = existing ? await createManual(120.25, transactionType) : undefined;

      const before = await readState();
      const expectedBalance = expense ? 88986 : 113036;
      const expectedCash = expense ? 62025 : 37975;
      const originalBalance = existing ? expectedBalance : 101011;
      expect(before.balance).toBe(originalBalance);
      expect(before.refBalance).toBe(originalBalance);
      expect(before.history.at(-1)?.amount).toBe(originalBalance);
      expect(before.cash).toEqual([50000, 50000, 50000, 50000]);
      expect(before.transfers).toEqual([]);
      expect(before.rows).toHaveLength(existing ? 2 : 1);
      const originalControl = before.rows.find((row) => row.id === control.id);
      expect(originalControl).toMatchObject({
        signedAmount: 1011,
        transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
      });
      if (target) {
        expect(before.rows.find((row) => row.id === target.id)).toMatchObject({
          signedAmount: expense ? -12025 : 12025,
          transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
        });
      }

      const request = async () => {
        const payload = { accountId: account.id, amount: '120.25', date };
        if (kind === 'deposit') {
          return helpers.accountToPortfolioTransfer({ portfolioId: portfolio.id, payload });
        }
        if (kind === 'link' && target) {
          return helpers.linkTransactionToPortfolio({
            transactionId: target.id,
            payload: { portfolioId: portfolio.id },
          });
        }
        return helpers.portfolioToAccountTransfer({
          portfolioId: portfolio.id,
          payload: { ...payload, currencyCode, ...(target ? { existingTransactionId: target.id } : {}) },
        });
      };

      const expectMutation = (state: Awaited<ReturnType<typeof readState>>) => {
        expect(state.balance).toBe(expectedBalance);
        expect(state.refBalance).toBe(expectedBalance);
        expect(state.history.at(-1)?.amount).toBe(expectedBalance);
        expect(state.cash).toEqual([expectedCash, expectedCash, expectedCash, expectedCash]);
        expect(state.rows).toHaveLength(2);
        expect(state.rows.find((row) => row.id === control.id)).toEqual(originalControl);
        expect(state.transfers).toHaveLength(1);
        const transfer = state.transfers[0]!;
        expect(transfer).toMatchObject({
          userId: owner.id,
          amount: 12025,
          refAmount: 12025,
          currencyCode,
          affectsCash: true,
          fromAccountId: expense ? account.id : null,
          toPortfolioId: expense ? portfolio.id : null,
          fromPortfolioId: expense ? null : portfolio.id,
          toAccountId: expense ? null : account.id,
        });
        expect(transfer.transactionId).toBeTruthy();
        expect(transfer.transactionId).not.toBe(control.id);
        expect(state.rows.find((row) => row.id === transfer.transactionId)).toMatchObject({
          userId: owner.id,
          accountId: account.id,
          amount: 12025,
          refAmount: 12025,
          signedAmount: expense ? -12025 : 12025,
          transactionType,
          currencyCode,
          refCurrencyCode: currencyCode,
          transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio,
        });
        if (target) {
          expect(transfer.transactionId).toBe(target.id);
          expect(state.history).toEqual(before.history);
        }
        if (kind === 'link') {
          expect(transfer.metaData).toMatchObject({
            originalTransactionState: { transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer, amount: 12025 },
          });
        }
      };

      let afterWrite: Awaited<ReturnType<typeof readState>> | undefined;
      const hookName = `portfolio-atomicity-${portfolio.id}`;
      PortfolioBalances.addHook('afterUpdate', hookName, async (row, { transaction }) => {
        if (
          !(row instanceof PortfolioBalances) ||
          row.portfolioId !== portfolio.id ||
          row.currencyCode !== currencyCode ||
          !transaction ||
          afterWrite
        ) {
          return;
        }
        afterWrite = await readState(transaction);
        throw new Error('Controlled failure after portfolio transfer cash write');
      });
      try {
        const rejected = await request();
        expect(rejected.statusCode).toBe(500);
      } finally {
        PortfolioBalances.removeHook('afterUpdate', hookName);
      }

      expect(afterWrite).toBeDefined();
      expectMutation(afterWrite!);
      expect(await readState()).toEqual(before);

      const accepted = await request();
      expect(accepted.statusCode).toBeGreaterThanOrEqual(200);
      expect(accepted.statusCode).toBeLessThan(300);
      expect(accepted.body.status).toBe(API_RESPONSE_STATUS.success);
      const committed = await readState();
      expectMutation(committed);
      expect(committed.transfers[0]!.id).toBe(helpers.extractResponse(accepted).id);
      expect(committed.transfers[0]!.id).not.toBe(afterWrite!.transfers[0]!.id);
      if (!target) {
        expect(committed.transfers[0]!.transactionId).not.toBe(afterWrite!.transfers[0]!.transactionId);
      }
    },
  );
});

describe('Portfolio association composed rollback', () => {
  it('rolls back a backfilled link without moving cash, then admits the same link', async () => {
    const { owner, portfolio, createManual, readState } = await setup();
    const target = await createManual(120.25, TRANSACTION_TYPES.expense);
    const before = await readState();
    expect(before.balance).toBe(88986);
    expect(before.refBalance).toBe(88986);
    expect(before.cash).toEqual([50000, 50000, 50000, 50000]);
    expect(before.transfers).toEqual([]);
    const expectLinked = (state: Awaited<ReturnType<typeof readState>>) => {
      expect(state.balance).toBe(88986);
      expect(state.refBalance).toBe(88986);
      expect(state.cash).toEqual(before.cash);
      expect(state.history).toEqual(before.history);
      expect(state.transfers).toHaveLength(1);
      expect(state.transfers[0]).toMatchObject({
        transactionId: target.id,
        userId: owner.id,
        toPortfolioId: portfolio.id,
        amount: 12025,
        refAmount: 12025,
        affectsCash: false,
      });
      expect(state.rows).toEqual(
        before.rows.map((row) =>
          row.id === target.id ? { ...row, transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio } : row,
        ),
      );
    };
    const failure = new Error('Controlled failure after backfilled portfolio link');
    await expect(
      withTransaction(async () => {
        const transaction: Transaction | undefined = namespace.get('transaction');
        if (!transaction) throw new Error('Expected active test transaction');
        const linked = await linkTransactionToPortfolio({
          userId: owner.id,
          transactionId: target.id,
          portfolioId: portfolio.id,
          affectsCash: false,
        });
        const afterWrite = await readState(transaction);
        expectLinked(afterWrite);
        expect(afterWrite.transfers[0]!.id).toBe(linked.id);
        throw failure;
      })(),
    ).rejects.toBe(failure);
    expect(await readState()).toEqual(before);
    const accepted = await helpers.linkTransactionToPortfolio({
      transactionId: target.id,
      payload: { portfolioId: portfolio.id, affectsCash: false },
      raw: true,
    });
    const committed = await readState();
    expectLinked(committed);
    expect(committed.transfers[0]!.id).toBe(accepted.id);
  });

  it.each(['unlink', 'delete-keep', 'delete-hard'] as const)(
    'rolls back completed %s and admits a subsequent retry',
    async (kind) => {
      const { owner, portfolio, createManual, readState, control } = await setup();
      const target = await createManual(120.25, TRANSACTION_TYPES.expense);
      const unlinked = await readState();
      expect(unlinked.balance).toBe(88986);
      expect(unlinked.refBalance).toBe(88986);
      expect(unlinked.cash).toEqual([50000, 50000, 50000, 50000]);
      expect(unlinked.history.at(-1)?.amount).toBe(88986);
      expect(unlinked.transfers).toEqual([]);
      const link = await helpers.linkTransactionToPortfolio({
        transactionId: target.id,
        payload: { portfolioId: portfolio.id },
        raw: true,
      });
      const before = await readState();
      expect(before.transfers).toHaveLength(1);
      expect(before.transfers[0]).toMatchObject({
        id: link.id,
        userId: owner.id,
        transactionId: target.id,
        amount: 12025,
        refAmount: 12025,
        affectsCash: true,
      });
      expect(before.balance).toBe(88986);
      expect(before.refBalance).toBe(88986);
      expect(before.cash).toEqual([62025, 62025, 62025, 62025]);
      expect(before.history).toEqual(unlinked.history);
      expect(before.rows.find((row) => row.id === target.id)).toMatchObject({
        signedAmount: -12025,
        transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio,
      });

      const hard = kind === 'delete-hard';
      const expectReversed = (state: Awaited<ReturnType<typeof readState>>) => {
        expect(state.transfers).toEqual([]);
        expect(state.cash).toEqual([50000, 50000, 50000, 50000]);
        if (hard) {
          expect(state.balance).toBe(101011);
          expect(state.refBalance).toBe(101011);
          expect(state.history.at(-1)?.amount).toBe(101011);
          expect(state.rows).toEqual(unlinked.rows.filter((row) => row.id === control.id));
        } else {
          expect(state).toEqual(unlinked);
        }
      };
      const failure = new Error(`Controlled failure after portfolio ${kind}`);
      await expect(
        withTransaction(async () => {
          const transaction: Transaction | undefined = namespace.get('transaction');
          if (!transaction) throw new Error('Expected active test transaction');
          if (kind === 'unlink') {
            await unlinkTransactionFromPortfolio({ userId: owner.id, transactionId: target.id });
          } else {
            await deletePortfolioTransfer({ userId: owner.id, transferId: link.id, deleteLinkedTransaction: hard });
          }
          expectReversed(await readState(transaction));
          throw failure;
        })(),
      ).rejects.toBe(failure);
      expect(await readState()).toEqual(before);

      const accepted =
        kind === 'unlink'
          ? await helpers.unlinkTransactionFromPortfolio({ transactionId: target.id })
          : await helpers.deletePortfolioTransfer({
              portfolioId: portfolio.id,
              transferId: link.id,
              deleteLinkedTransaction: hard,
            });
      expect(accepted.statusCode).toBe(204);
      expectReversed(await readState());
    },
  );
});
