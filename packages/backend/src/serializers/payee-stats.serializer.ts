import type { PayeeStats, RecordId } from '@bt/shared/types';
import { centsToApiDecimal } from '@common/types/money';
import type { PayeeStatsRow } from '@services/payees/payee-stats';

/** Project aggregated database cents into the public decimal stats contract. */
export function serializePayeeStats(stats: PayeeStatsRow): PayeeStats {
  return {
    payeeId: stats.payeeId as RecordId,
    transactionCount: stats.transactionCount,
    netFlowRef: centsToApiDecimal(stats.netFlowRefCents),
    firstSeenAt: stats.firstSeenAt,
    lastSeenAt: stats.lastSeenAt,
    topCategoryId: stats.topCategoryId as RecordId | null,
  };
}
