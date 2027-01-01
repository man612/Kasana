import {
  ACCOUNT_CATEGORIES,
  isDedicatedFlowAccountCategory,
  TRANSACTION_TRANSFER_NATURE as Nature,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { ConflictError } from '@js/errors';
import type Accounts from '@models/accounts.model';
import Categories from '@models/categories.model';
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
import { withoutPeriodSettlement } from '@services/subscriptions/period-settlement-context';

import { createTransaction } from './create-transaction';
import { checkInstallment } from './reviewed-installments';
import { updateTransaction } from './update-transaction';

export type PrincipalCommand = {
  operation: 'linkPrincipal' | 'unlinkPrincipal';
  payload: {
    principal: number;
    interest?: number;
    categoryId?: string;
    sourceName: string;
    loanName: string;
    anchor: string;
    original: string | null;
  };
};

const conflict = () => new ConflictError({ message: 'Review the principal payment again.' });

// Called under the book command's account and row locks. This reclassifies a
// prior expense. Split only explicit interest, without another cash debit.
export async function applyPrincipal(
  actor: number,
  input: PrincipalCommand & { accounts: { id: string }[] },
  accounts: Accounts[],
  rows: Transactions[],
) {
  const ids = input.accounts.map((a) => a.id);
  const source = accounts.find((a) => a.id === ids[0]);
  const loan = accounts.find((a) => a.id === ids[1]);
  const [tx, credit, fee] = rows;
  const { interest = 0, categoryId } = input.payload;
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
    tx.amount.toNumber() !== principal + (linking ? interest : 0) ||
    !Number.isSafeInteger(interest) ||
    interest < 0 ||
    principal + interest > 999_999_999_999 ||
    Boolean(categoryId) !== (linking && interest > 0) ||
    (interest > 0 && (linking ? tx.excludeFromStats : fee?.amount.toNumber() !== interest)) ||
    !Number.isSafeInteger(principal) ||
    principal <= 0 ||
    principal > 999_999_999_999 ||
    rows.length !== (linking ? 1 : interest ? 3 : 2) ||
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
  let feeId: string | undefined;
  if (linking) {
    if (
      original !== null ||
      tx.transferNature !== Nature.not_transfer ||
      tx.transferId ||
      loan.currentBalance.toNumber() + principal > 0
    )
      throw conflict();
    if (interest && categoryId) {
      const category = await Categories.findOne({ where: { id: categoryId, userId: actor }, lock: true });
      if (!category) throw conflict();
      await updateTransaction({ id: tx.id, userId: actor, amount: Money.fromDecimal(principal) });
      const [expense, twin] = await withoutPeriodSettlement({
        run: () =>
          createTransaction({
            userId: actor,
            accountId: source.id,
            transactionType: TRANSACTION_TYPES.expense,
            transferNature: Nature.not_transfer,
            time: tx.time,
            paymentType: tx.paymentType,
            note: ('Bunga · ' + loan.name).slice(0, 990),
            categoryId,
            categoryIdIsExplicit: true,
            amount: Money.fromDecimal(interest),
          }),
      });
      if (
        twin ||
        expense.transactionType !== TRANSACTION_TYPES.expense ||
        expense.accountId !== source.id ||
        expense.amount.toNumber() !== interest ||
        expense.time.getTime() !== tx.time.getTime() ||
        expense.categoryId !== categoryId ||
        expense.currencyCode !== 'IDR' ||
        expense.transferNature !== Nature.not_transfer
      )
        throw conflict();
      feeId = expense.id;
    }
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
    return fee ? [debit.id, fee.id] : [debit.id];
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
  return feeId ? [debit.id, added.id, feeId] : [debit.id, added.id];
}
