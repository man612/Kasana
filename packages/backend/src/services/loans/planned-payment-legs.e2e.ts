import { type RecordId, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';

const TIMEOUT = 60_000;

/**
 * A planned row is money that has not moved, so it is not a loan payment: it must not
 * appear in `paymentsCount`, must not block deletion, and must not shrink the outstanding
 * balance the recompute derives from the anchor snapshot.
 *
 * Seed the inconsistent stored flag directly in the isolated test database because no
 * supported write path produces a planned transfer leg. This preserves the read-path
 * contract without requiring the retired product backup/restore transport.
 */
const seedLoanWithPlannedLeg = async ({ paymentAmount }: { paymentAmount: number }) => {
  const loan = await helpers.createLoan({
    payload: helpers.buildCreateLoanPayload({ initialBalance: 5_000, originalPrincipal: 5_000 }),
    raw: true,
  });
  const sourceAccount = await helpers.createAccount({ raw: true });

  await helpers.createTransaction({
    payload: {
      ...helpers.buildTransactionPayload({ accountId: sourceAccount.id, amount: paymentAmount }),
      transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
      destinationAmount: paymentAmount,
      destinationAccountId: loan.id as RecordId,
    },
    raw: true,
  });

  const user = (await helpers.makeRequest({ method: 'get', url: '/user', raw: true })) as { id: number };
  const loanLeg = await Transactions.findOne({ where: { accountId: loan.id, userId: user.id } });
  expect(loanLeg).not.toBeNull();

  // Deliberately bypass write-path validation only for this persisted-state fixture.
  await loanLeg!.update({ isPlanned: true }, { hooks: false });
  await loanLeg!.reload();
  expect(loanLeg!.isPlanned).toBe(true);

  return { loan, sourceAccount, plannedLegId: loanLeg!.id };
};

describe('Loans and planned payment legs', () => {
  it(
    'excludes a planned leg from paymentsCount on the detail and list responses, and lets the loan be deleted',
    async () => {
      const { loan } = await seedLoanWithPlannedLeg({ paymentAmount: 500 });

      expect((await helpers.getLoanById({ id: loan.id, raw: true })).paymentsCount).toBe(0);
      expect((await helpers.getLoans({ raw: true })).find((row) => row.id === loan.id)?.paymentsCount).toBe(0);

      const response = await helpers.deleteLoan({ id: loan.id, raw: false });

      expect(response.statusCode).toBe(204);
      expect((await helpers.getLoans({ raw: true })).find((row) => row.id === loan.id)).toBeUndefined();
    },
    TIMEOUT,
  );

  it(
    'counts a real leg alongside a planned one exactly once and keeps the planned one out of the balance',
    async () => {
      const { loan, sourceAccount } = await seedLoanWithPlannedLeg({ paymentAmount: 500 });

      // Creating a real payment re-derives the authoritative balance from the anchor
      // snapshot plus post-anchor legs, so only the 300 may reduce the 5_000 owed.
      await helpers.createTransaction({
        payload: {
          ...helpers.buildTransactionPayload({ accountId: sourceAccount.id, amount: 300 }),
          transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
          destinationAmount: 300,
          destinationAccountId: loan.id as RecordId,
        },
        raw: true,
      });

      const reloaded = await helpers.getLoanById({ id: loan.id, raw: true });
      expect(reloaded.paymentsCount).toBe(1);
      expect(reloaded.currentBalance).toBe(-4_700);
    },
    TIMEOUT,
  );
});
