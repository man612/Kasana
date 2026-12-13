import { formatShortDate } from '@/common/utils/date';
import type { OfxParseResult, OfxParseWarning } from '@bt/shared/types';

const WARNING_KEYS: Record<OfxParseWarning['code'], string> = {
  'date-user-fallback': 'pages.importExport.ofxImport.review.warnings.dateUserFallback',
  'fitid-missing': 'pages.importExport.ofxImport.review.warnings.fitidMissing',
  'fitid-duplicate': 'pages.importExport.ofxImport.review.warnings.fitidDuplicate',
};

/** Read-only confirmation summary. The OFX store owns account selection, duplicate policy and the import payload. */
export function projectOfxReview({
  parsed,
  skippedAccountKeys,
  skipDuplicateIndices,
}: {
  parsed: Pick<OfxParseResult, 'transactions' | 'warnings' | 'dateRange'> | null;
  skippedAccountKeys: readonly string[];
  skipDuplicateIndices: readonly number[];
}) {
  const skippedAccounts = new Set(skippedAccountKeys);
  let includedCount = 0;
  for (const row of parsed?.transactions ?? []) {
    if (!skippedAccounts.has(row.sourceAccountKey)) includedCount += 1;
  }

  return {
    includedCount,
    skippedAccountCount: skippedAccountKeys.length,
    skippedDuplicateCount: skipDuplicateIndices.length,
    willImportCount: Math.max(0, includedCount - skipDuplicateIndices.length),
    dateRange: parsed?.dateRange
      ? { from: formatShortDate(parsed.dateRange.from), to: formatShortDate(parsed.dateRange.to) }
      : null,
    warnings: (parsed?.warnings ?? []).map(({ code, count }) => ({ code, count, labelKey: WARNING_KEYS[code] })),
  };
}
