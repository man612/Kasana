import type { NetWorthDriversDegraded, NetWorthHistoryDegraded } from '@bt/shared/types';

export function formatNetWorthWarningLabels(degraded: NetWorthDriversDegraded | NetWorthHistoryDegraded | undefined) {
  const maxListedSecurities = 5;
  const securities = degraded?.unpricedSecurities ?? [];
  return {
    unpricedCount: securities.length,
    isUnpricedListTruncated: securities.length > maxListedSecurities,
    // A security can lack both label columns. Keep the original report order.
    unpricedSecuritiesLabel: securities
      .slice(0, maxListedSecurities)
      .map(({ symbol, name, securityId }) => symbol ?? name ?? String(securityId))
      .join(', '),
    fxFallbackCurrenciesLabel: (degraded?.fxFallbackCurrencies ?? []).join(', '),
  };
}
