/** A warning exists only when at least one valuation input was degraded.
 * Keep absent fields omitted (not empty arrays) so both reports have the same
 * truthiness and serialized warning contract. No pricing or FX math here.
 */
export function buildValuationDegraded<T>({
  unpricedSecurities,
  fxFallbackCurrencies,
}: {
  unpricedSecurities: T[];
  fxFallbackCurrencies: string[];
}): { unpricedSecurities?: T[]; fxFallbackCurrencies?: string[] } | undefined {
  const degraded: { unpricedSecurities?: T[]; fxFallbackCurrencies?: string[] } = {};
  if (unpricedSecurities.length > 0) degraded.unpricedSecurities = unpricedSecurities;
  if (fxFallbackCurrencies.length > 0) degraded.fxFallbackCurrencies = fxFallbackCurrencies;
  return degraded.unpricedSecurities || degraded.fxFallbackCurrencies ? degraded : undefined;
}
