import type { BalanceTypeValue } from './balance-trend-series';
import type { NetWorthComponentBalances } from './net-worth-composition';

/** Headline uses the last raw row, not the filtered chart series. Preserve its
 * existing zero fallback and loan sign convention separately from chart geometry. */
export function buildBalanceTrendHeadline({
  history,
  previousHistory,
  balanceType,
  getEffectiveTotal,
}: {
  history: readonly NetWorthComponentBalances[] | null | undefined;
  previousHistory: readonly NetWorthComponentBalances[] | null | undefined;
  balanceType: BalanceTypeValue;
  getEffectiveTotal: (point: NetWorthComponentBalances) => number;
}) {
  if (!history || history.length === 0) return { current: 0, previous: 0 };

  // Get the latest balance entry from current period
  const latestEntry = history[history.length - 1]!;

  // Get the latest (ending) balance from previous period for comparison
  const prevPeriodLastEntry =
    previousHistory && previousHistory.length > 0 ? previousHistory[previousHistory.length - 1] : null;

  switch (balanceType) {
    case 'accounts':
      return {
        current: latestEntry.accountsBalance || 0,
        previous: prevPeriodLastEntry?.accountsBalance || 0,
      };
    case 'portfolios':
      return {
        current: latestEntry.portfoliosBalance || 0,
        previous: prevPeriodLastEntry?.portfoliosBalance || 0,
      };
    case 'ventures':
      return {
        current: latestEntry.venturesBalance || 0,
        previous: prevPeriodLastEntry?.venturesBalance || 0,
      };
    case 'vehicles':
      return {
        current: latestEntry.vehiclesBalance || 0,
        previous: prevPeriodLastEntry?.vehiclesBalance || 0,
      };
    case 'loans':
      return {
        current: -(latestEntry.loansBalance || 0),
        previous: -(prevPeriodLastEntry?.loansBalance || 0),
      };
    case 'total':
    default:
      return {
        current: getEffectiveTotal(latestEntry),
        previous: prevPeriodLastEntry ? getEffectiveTotal(prevPeriodLastEntry) : 0,
      };
  }
}
