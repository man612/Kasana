import { TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import Accounts from '@models/accounts.model';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';

export const oppositeRecommendationType = (transactionType: string | undefined): TRANSACTION_TYPES =>
  transactionType === TRANSACTION_TYPES.income ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income;

/** Only the caller's own account, not the broader candidate visibility set. */
export const findFormRecommendationAccount = ({ accountId, userId }: { accountId?: string; userId: number }) =>
  Accounts.findOne({
    where: { id: accountId, userId },
    attributes: ['currencyCode'],
    raw: true,
  }) as Promise<Pick<Accounts, 'currencyCode'> | null>;

/** Convert at invocation time, after the caller has resolved the account. */
export const calculateFormRecommendationRefAmount = ({
  originAmount,
  userId,
  account,
}: {
  originAmount?: number;
  userId: number;
  account: Pick<Accounts, 'currencyCode'>;
}) =>
  calculateRefAmount({
    amount: Money.fromDecimal(originAmount!),
    userId,
    baseCode: account.currencyCode,
    date: new Date(),
  });
