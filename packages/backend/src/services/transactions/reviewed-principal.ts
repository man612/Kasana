import {
  ACCOUNT_CATEGORIES,
  isDedicatedFlowAccountCategory,
  TRANSACTION_TRANSFER_NATURE as Nature,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import { ConflictError } from '@js/errors';
import type Accounts from '@models/accounts.model';
import LoanDetails from '@models/loan-details.model';
import SubscriptionPeriods from '@models/subscription-periods.model';
import SubscriptionTransactions from '@models/subscription-transactions.model';
import TransactionSplits from '@models/transaction-splits.model';
import { findTransactions } from '@models/transactions-query';
import type Transactions from '@models/transactions.model';
import { isPreBookingRow } from '@services/bank-data-providers/utils/stored-transaction-metadata';
import { isOnOrAfterAnchorDay } from '@services/loans/anchor-day';
import { linkLoanPayments } from '@services/loans/link-loan-payments.service';
import { unlinkLoanPayment } from '@services/loans/unlink-loan-payment.service';

import { checkInstallment } from './reviewed-installments';

export type PrincipalCommand = {
  operation: 'linkPrincipal' | 'unlinkPrincipal';
  payload: { principal: number; sourceName: string; loanName: string; anchor: string; original: string | null };
};

const conflict = () => new ConflictError({ message: 'Review the principal payment again.' });

// Called under the book command's account and row locks. This reclassifies a
// principal-only expense. It must never charge the source or guess interest.
export async function applyPrincipal(
  actor: number,
  input: PrincipalCommand & { accounts: { id: string }[] },
  accounts: Accounts[],
  rows: Transactions[],
) {
  const ids = input.accounts.map((a) => a.id);
  const source = accounts.find((a) => a.id === ids[0]);
  const loan = accounts.find((a) => a.id === ids[1]);
  const [tx, credit] = rows;
  const { principal, original, anchor, sourceName, loanName } = input.payload;
  const linking = input.operation === 'linkPrincipal';
  if (
    ids.length !== 2 ||
    !source ||
    !loan ||
    source.name !== sourceName ||
    loan.name !== loanName ||
    isDedicatedFlowAccountCategory(source.accountCategory) ||
    source.accountCategory === ACCOUNT_CATEGORIES.investment ||
    loan.accountCategory !== ACCOUNT_CATEGORIES.loan ||
    !tx ||
    tx.accountId !== source.id ||
    tx.transactionType !== TRANSACTION_TYPES.expense ||
    tx.amount.toNumber() !== principal ||
    !Number.isSafeInteger(principal) ||
    principal <= 0 ||
    principal > 999_999_999_999 ||
    rows.length !== (linking ? 1 : 2) ||
    tx.time.getTime() > Date.now() ||
    !isOnOrAfterAnchorDay({ time: tx.time, anchorDate: anchor }) ||
    rows.some(
      (r) =>
        isPreBookingRow({ tx: r }) ||
        r.paymentLinkSnapshot ||
        r.refundLinked ||
        (r.paymentAmount && !r.paymentAmount.equals(r.amount)),
    )
  )
    throw conflict();
  const details = await LoanDetails.findOne({ where: { accountId: loan.id, userId: actor }, lock: true });
  if (!details || details.balanceAnchorDate !== anchor) throw conflict();
  const where = { transactionId: rows.map((r) => r.id) };
  if (
    (await SubscriptionPeriods.findOne({ where })) ||
    (await SubscriptionTransactions.findOne({ where })) ||
    (await TransactionSplits.findOne({ where }))
  )
    throw conflict();
  const params = { userId: actor, accountId: loan.id };
  if (linking) {
    if (
      original !== null ||
      tx.transferNature !== Nature.not_transfer ||
      tx.transferId ||
      loan.currentBalance.toNumber() + principal > 0
    )
      throw conflict();
    await linkLoanPayments({ ...params, transactionIds: [tx.id] });
  } else {
    if (!original || !credit) throw conflict();
    await checkInstallment(actor, original, ids, accounts, rows, true);
    const restored = await unlinkLoanPayment({ ...params, transactionId: tx.id });
    if (restored.restoredTransactionId !== tx.id) throw conflict();
  }
  const policy = {
    access: { creator: actor },
    planned: 'exclude' as const,
    balanceAdjustments: 'exclude' as const,
    completeness: 'all' as const,
    lock: true,
  };
  const [debit] = await findTransactions({ ...policy, where: { id: tx.id } });
  if (
    !debit ||
    debit.accountId !== source.id ||
    debit.time.getTime() !== tx.time.getTime() ||
    debit.amount.toNumber() !== principal ||
    debit.note !== tx.note ||
    debit.categoryId !== tx.categoryId ||
    debit.transactionType !== TRANSACTION_TYPES.expense ||
    debit.excludeFromStats !== tx.excludeFromStats
  )
    throw conflict();
  if (!linking) {
    if (
      debit.transferNature !== Nature.not_transfer ||
      debit.transferId ||
      !credit ||
      (await findTransactions({ ...policy, where: { id: credit.id } })).length
    )
      throw conflict();
    return [debit.id];
  }
  if (debit.transferNature !== Nature.transfer_to_loan || !debit.transferId) throw conflict();
  const pair = await findTransactions({ ...policy, where: { transferId: debit.transferId } });
  const added = pair.find((r) => r.accountId === loan.id);
  if (
    pair.length !== 2 ||
    !added ||
    added.transactionType !== TRANSACTION_TYPES.income ||
    added.transferNature !== debit.transferNature ||
    added.currencyCode !== 'IDR' ||
    !added.amount.equals(debit.amount) ||
    added.time.getTime() !== debit.time.getTime()
  )
    throw conflict();
  return [debit.id, added.id];
}
