import { API_ERROR_CODES, type RecordId, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { until } from '@common/helpers';
import { createTransactionBodySchema } from '@controllers/transactions.controller/schemas';
import { describe, expect, it } from '@jest/globals';
import { connection } from '@models/connection';
import { deserializeCreateTransaction } from '@root/serializers';
import { createTransaction } from '@services/transactions/create-transaction';
import * as helpers from '@tests/helpers';
import { QueryTypes, type Sequelize } from 'sequelize';

const MONEY = { initial: 1_000, payment: 123.45, remaining: 876.55 };

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((accept) => {
    resolve = accept;
  });
  return { promise, resolve };
}

describe('loan deletion while a valid payment commits', () => {
  it('waits for the payment and preserves both ledger legs and exact balances', async () => {
    const sequelize: Sequelize = connection.sequelize;
    const { id: userId } = await helpers.getUserInfo({ raw: true });
    const loan = await helpers.createLoan({
      payload: helpers.buildCreateLoanPayload({
        currencyCode: global.BASE_CURRENCY_CODE,
        initialBalance: MONEY.initial,
        originalPrincipal: MONEY.initial,
      }),
      raw: true,
    });
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: MONEY.initial }),
      raw: true,
    });
    const paymentTime = new Date();
    const payload = createTransactionBodySchema.parse(
      helpers.buildTransactionPayload({
        accountId: account.id,
        amount: MONEY.payment,
        time: paymentTime.toISOString(),
        transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
        destinationAccountId: loan.id as RecordId,
        destinationAmount: MONEY.payment,
      }),
    );

    const staged = deferred<{ pid: number; expenseId: string; paymentId: string }>();
    const release = deferred<void>();
    // Stage a legitimate payment through the application writer, not injected transaction
    // rows: it owns the real loan account lock and has not committed either leg yet.
    const writing = sequelize.transaction(async (transaction) => {
      const [row] = await sequelize.query<{ pid: number }>('SELECT pg_backend_pid() AS pid', {
        transaction,
        type: QueryTypes.SELECT,
      });
      const [expense, payment] = await createTransaction(deserializeCreateTransaction(payload, userId));
      if (!row || !payment) throw new Error('Expected a staged payment pair');
      staged.resolve({ pid: row.pid, expenseId: expense.id, paymentId: payment.id });
      await release.promise;
    });

    let deleting: ReturnType<typeof helpers.deleteLoan<false>> | undefined;
    try {
      const { pid, expenseId, paymentId } = await Promise.race([
        staged.promise,
        writing.then(() => {
          throw new Error('Payment transaction ended before staging');
        }),
      ]);

      deleting = helpers.deleteLoan({ id: loan.id, raw: false });

      // Observe only the local fixture's blocker relationship. This makes payment-first
      // ordering deterministic without a fixed sleep or issuing any writes from the test
      // observer. Old code waited on the cascade DELETE, after both payment counts.
      await until(
        async () => {
          const [wait] = await sequelize.query<{ waiting: boolean }>(
            `SELECT EXISTS (
               SELECT 1 FROM pg_stat_activity
               WHERE datname = current_database()
                 AND :blocker = ANY(pg_blocking_pids(pid))
                 AND (query LIKE '%"Accounts"%FOR UPDATE%' OR query LIKE 'DELETE FROM "Accounts"%')
             ) AS waiting`,
            { replacements: { blocker: pid }, type: QueryTypes.SELECT },
          );
          return wait?.waiting === true;
        },
        { timeout: 10_000, interval: 25 },
      );
      release.resolve();

      await writing;
      const deleted = await deleting;
      expect(deleted.statusCode).toBe(422);
      expect(deleted.body.response).toMatchObject({
        code: API_ERROR_CODES.validationError,
        message: expect.stringMatching(/payment/i),
      });

      const [savedLoan, savedSource, expense, payment, sourceHistory, loanHistory] = await Promise.all([
        helpers.getLoanById({ id: loan.id, raw: true }),
        helpers.getAccount({ id: account.id, raw: true }),
        helpers.getTransactionById({ id: expenseId, raw: true }),
        helpers.getTransactionById({ id: paymentId, raw: true }),
        helpers.getBalanceHistory({ accountId: account.id, raw: true }),
        helpers.getBalanceHistory({ accountId: loan.id, raw: true }),
      ]);
      expect(savedLoan.currentBalance).toBe(-MONEY.remaining);
      expect(savedSource.currentBalance).toBe(MONEY.remaining);
      expect(expense).toMatchObject({ id: expenseId, accountId: account.id, amount: MONEY.payment });
      expect(payment).toMatchObject({
        id: paymentId,
        accountId: loan.id,
        amount: MONEY.payment,
        transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
      });
      expect(payment!.transferId).toBeTruthy();
      expect(expense!.transferId).toBe(payment!.transferId);
      expect(helpers.balanceCentsOn({ rows: sourceHistory, date: paymentTime })).toBe(87_655);
      expect(helpers.balanceCentsOn({ rows: loanHistory, date: paymentTime })).toBe(-87_655);
    } finally {
      release.resolve();
      await Promise.allSettled([writing, deleting]);
    }
  }, 30_000);
});
