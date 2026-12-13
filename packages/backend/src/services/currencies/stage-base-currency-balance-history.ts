import type { Cents } from '@bt/shared/types';
import { logger } from '@js/utils/logger';
import Accounts from '@models/accounts.model';
import Balances from '@models/balances.model';
import Transactions from '@models/transactions.model';
import { isRevaluedAccount, revalueBalanceHistory } from '@services/balances/revalue-balance-history.service';
import { calculateRefAmountFromParams } from '@services/calculate-ref-amount.service';
import { buildDailyPairRateResolver, toDayKey } from '@services/exchange-rates/build-daily-pair-rate-resolver';
import type { Transaction as SequelizeTransaction } from 'sequelize';

import { calculateBaseCurrencyChangeRefAmount } from './calculate-base-currency-change-ref-amount';

type BalanceAmountWrite = { id: string; amountCents: Cents };

const ROWS_PER_UPDATE = 500;

async function writeBalanceAmounts({
  rows,
  transaction,
}: {
  rows: BalanceAmountWrite[];
  transaction: SequelizeTransaction;
}): Promise<void> {
  for (let offset = 0; offset < rows.length; offset += ROWS_PER_UPDATE) {
    const chunk = rows.slice(offset, offset + ROWS_PER_UPDATE);
    const replacements: Record<string, unknown> = {};
    const values = chunk.map((row, index) => {
      replacements[`id${index}`] = row.id;
      replacements[`amount${index}`] = row.amountCents;
      return `(:id${index}::uuid, :amount${index}::bigint)`;
    });

    await Transactions.sequelize!.query(
      `UPDATE "Balances" AS b
          SET "amount" = v.amount, "updatedAt" = NOW()
         FROM (VALUES ${values.join(', ')}) AS v(id, amount)
        WHERE b."id" = v.id`,
      { replacements, transaction },
    );
  }
}

/**
 * Re-values every stored `Balances` row into the new base currency.
 *
 * A row is always denominated in the owner's base currency, so an account whose
 * currency will EQUAL the new base converts row by row at each row's own date.
 *
 * Other accounts may instead need their history rebuilt after the base-currency
 * commit. The returned operation is for that post-commit phase only; converting
 * those rows one by one would re-derive a blend of historical rates.
 */
export async function stageBaseCurrencyBalanceHistory(params: {
  userId: number;
  oldCurrencyCode: string;
  newCurrencyCode: string;
  transaction: SequelizeTransaction;
}): Promise<{ totalBalancesRecalculated: number; rebuildDeferredHistories: () => Promise<void> }> {
  const { userId, oldCurrencyCode, newCurrencyCode, transaction } = params;

  const accounts = await Accounts.findAll({
    where: { userId },
    transaction,
  });

  logger.info(`Recalculating balances for ${accounts.length} accounts for user ${userId}`);

  const convertedAccounts: Accounts[] = [];
  const revaluedAccountIds: string[] = [];
  const rebuildDeferredHistories = () => revalueForeignAccountHistories({ accountIds: revaluedAccountIds });
  let totalBalancesRecalculated = 0;

  for (const account of accounts) {
    if (isRevaluedAccount({ account, baseCurrencyCode: newCurrencyCode })) {
      revaluedAccountIds.push(account.id);
      continue;
    }

    convertedAccounts.push(account);
  }

  if (!convertedAccounts.length) return { totalBalancesRecalculated, rebuildDeferredHistories };

  const balances: Balances[] = [];
  for (const account of convertedAccounts) {
    balances.push(...(await Balances.findAll({ where: { accountId: account.id }, transaction })));
  }

  const times = balances.map((balance) => +new Date(balance.date));
  if (!times.length) return { totalBalancesRecalculated, rebuildDeferredHistories };

  // A user's manual rate can't apply to this pair: it only fires when the quote is the
  // user's CURRENT base, and the flip to `newCurrencyCode` happens after this sweep.
  const resolveRate = await buildDailyPairRateResolver({
    baseCode: oldCurrencyCode,
    quoteCode: newCurrencyCode,
    from: new Date(Math.min(...times)),
    to: new Date(Math.max(...times)),
    transaction,
  });

  const updates: BalanceAmountWrite[] = [];

  for (const balance of balances) {
    const rate = resolveRate?.(toDayKey(balance.date)) ?? null;
    const newAmount =
      rate === null
        ? await calculateBaseCurrencyChangeRefAmount({
            amount: balance.amount,
            userId,
            baseCode: oldCurrencyCode,
            quoteCode: newCurrencyCode,
            date: balance.date,
          })
        : calculateRefAmountFromParams({ amount: balance.amount, rate });

    updates.push({ id: balance.id, amountCents: newAmount.toCents() });
    totalBalancesRecalculated++;
  }

  await writeBalanceAmounts({ rows: updates, transaction });

  return { totalBalancesRecalculated, rebuildDeferredHistories };
}

/** One account failing must not abandon the rest: the nightly sweep rebuilds whatever
 *  is left stale. */
async function revalueForeignAccountHistories({ accountIds }: { accountIds: string[] }): Promise<void> {
  for (const accountId of accountIds) {
    try {
      await revalueBalanceHistory({ accountId });
    } catch (error) {
      logger.error(
        {
          message: `Balance history rebuild failed after base currency change for account ${accountId}`,
          error: error as Error,
        },
        { code: 'BASE_CURRENCY_CHANGE_REVALUE_FAILED', accountId },
      );
    }
  }
}
