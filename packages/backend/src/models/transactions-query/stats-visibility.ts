// Lajur. Adapted from MoneyMatter stats-transactions (7ab3a6dc53), AGPL-3.0-only.
import { literal, type WhereOptions } from 'sequelize';
// The real_transactions view predates this column. Resolve the flag using its
// primary key without redefining which rows belong in a real balance.
const visibleInView =
  'NOT EXISTS (SELECT 1 FROM "Transactions" flags WHERE flags.id = t.id AND flags."excludeFromStats")';
export const excludeFromStatsSql = ({ alias = '"Transactions"' }: { alias?: '"Transactions"' | 't' } = {}): string => `(
  ${alias === 't' ? visibleInView : '"Transactions"."excludeFromStats" = false'}
  AND NOT EXISTS (
    SELECT 1 FROM "RefundTransactions" r
    JOIN "Transactions" g ON g."id" = r."originalTxId"
    WHERE r."refundTxId" = ${alias}."id" AND g."excludeFromStats" AND g."deletedAt" IS NULL
  )
  AND NOT EXISTS (
    SELECT 1 FROM "RefundTransactions" r
    JOIN "Transactions" g ON g."id" = r."refundTxId"
    WHERE r."originalTxId" = ${alias}."id" AND g."excludeFromStats" AND g."deletedAt" IS NULL
  )
  AND NOT EXISTS (
    SELECT 1 FROM "RefundTransactions" own
    JOIN "RefundTransactions" sib ON sib."originalTxId" = own."originalTxId"
    JOIN "Transactions" g ON g."id" = sib."refundTxId"
    WHERE own."refundTxId" = ${alias}."id" AND g."excludeFromStats" AND g."deletedAt" IS NULL
  )
  AND NOT EXISTS (
    SELECT 1 FROM "RefundTransactions" own
    JOIN "RefundTransactions" sib ON sib."refundTxId" = own."refundTxId"
    JOIN "Transactions" g ON g."id" = sib."originalTxId"
    WHERE own."originalTxId" = ${alias}."id" AND g."excludeFromStats" AND g."deletedAt" IS NULL
  )
)`;

export const excludeFromStatsWhere: WhereOptions = literal(excludeFromStatsSql());
