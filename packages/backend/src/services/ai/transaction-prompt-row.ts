import { TRANSACTION_TYPES } from '@bt/shared/types';
import type Transactions from '@models/transactions.model';

import { cell } from './prompt-cells';

type PromptRowTransaction = Pick<Transactions, 'transactionType' | 'amount' | 'currencyCode' | 'time' | 'note'> & {
  account?: { name: string };
  payee?: { name: string } | null;
  category?: { name: string } | null;
};

export const formatTransactionPromptRow = ({ tx, alias }: { tx: PromptRowTransaction; alias?: string }) => {
  const amount = tx.transactionType === TRANSACTION_TYPES.expense ? tx.amount.negate() : tx.amount;
  return [
    ...(alias ? [alias] : []),
    amount.toNumber(),
    tx.currencyCode,
    cell({ value: tx.account?.name, max: 100 }),
    tx.time.toISOString(),
    cell({ value: tx.payee?.name, max: 100 }),
    cell({ value: tx.note, max: 200 }),
    cell({ value: tx.category?.name, max: 100 }),
  ].join('|');
};
