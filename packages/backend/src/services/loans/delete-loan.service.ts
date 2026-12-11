import { TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import { ValidationError } from '@js/errors';
import LoanDetails from '@models/loan-details.model';
import { countTransactions } from '@models/transactions-query';
import { deleteAccountById } from '@services/accounts.service';
import { withTransaction } from '@services/common/with-transaction';

import { lockLoanAccountRow } from './project-loan-overpay';

interface DeleteLoanParams {
  userId: number;
  accountId: string;
}

const deleteLoanImpl = async ({ userId, accountId }: DeleteLoanParams) => {
  // Existence + ownership guard; 404 if the loan isn't this user's.
  await findOrThrowNotFound({
    query: LoanDetails.findOne({ where: { accountId, userId }, attributes: ['id'] }),
    message: t({ key: 'loans.loanNotFound' }),
  });

  // Serialize the payment blocker and account deletion against writes that add or move
  // a payment leg. Waiting on DELETE alone is too late: its count may have missed a
  // payment that was still uncommitted when this request started.
  await findOrThrowNotFound({
    query: lockLoanAccountRow({ loanAccountId: accountId, userId }),
    message: t({ key: 'loans.loanNotFound' }),
  });

  // Payment legs are real ledger entries; deleting the loan would orphan them,
  // so they hard-block. Timeline events (corrections, notes) are self-contained
  // metadata that disappears with the loan and deliberately do NOT block.
  const paymentCount = await countTransactions({
    planned: 'exclude',
    access: { creator: userId },
    transfers: { natures: [TRANSACTION_TRANSFER_NATURE.transfer_to_loan] },
    balanceAdjustments: 'include',
    where: { accountId },
  });
  if (paymentCount > 0) {
    throw new ValidationError({ message: t({ key: 'loans.deleteBlockedByPayments' }) });
  }

  // deleteAccountById covers share cleanup and notification fan-out; LoanDetails
  // disappears via ON DELETE CASCADE on the accountId FK.
  await deleteAccountById({ id: accountId, userId });

  return { id: accountId };
};

export const deleteLoan = withTransaction(deleteLoanImpl);
