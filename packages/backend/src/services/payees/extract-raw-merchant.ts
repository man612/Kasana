const MERCHANT_KEYS = ['payee', 'merchant', 'merchantName', 'counterName'] as const;
/**
 * Pulls the historical raw merchant text from a Transactions row, falling
 * through the provider-specific JSONB keys in priority order, then `note`.
 * Mirrors the `coalesce(...)` in the PRD pseudocode.
 */
export function extractRawFromTransaction({
  externalData,
  note,
}: {
  externalData: Record<string, unknown> | null | undefined;
  note: string | null | undefined;
}): string {
  if (externalData) {
    for (const key of MERCHANT_KEYS) {
      const value = externalData[key];
      if (typeof value === 'string' && value.trim().length > 0) {
        return value;
      }
    }
  }
  return note ?? '';
}
