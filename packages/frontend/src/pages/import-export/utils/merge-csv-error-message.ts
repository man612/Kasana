import type { ComposerTranslation } from 'vue-i18n';

import type { MergeCsvError } from './merge-csv-files';

/** Maps a merge failure code to a localized, file-named message for the Callout. */
export function mergeCsvErrorMessage({
  error,
  errorsPrefix,
  maxRows,
  t,
}: {
  error: MergeCsvError;
  errorsPrefix: string;
  maxRows: number;
  t: ComposerTranslation;
}): string {
  const file = error.fileName ?? '';
  const prefix = `${errorsPrefix}.merge`;
  switch (error.code) {
    case 'EMPTY_SELECTION':
      return t(`${prefix}.emptySelection`);
    case 'FILE_READ_FAILED':
      return t(`${prefix}.fileReadFailed`, { file });
    case 'FILE_EMPTY':
      return t(`${prefix}.fileEmpty`, { file });
    case 'FILE_NO_DATA_ROWS':
      return t(`${prefix}.fileNoDataRows`, { file });
    case 'HEADER_MISMATCH':
      return t(`${prefix}.headerMismatch`, { file });
    case 'FORBIDDEN_HEADER':
      return t(`${prefix}.forbiddenHeader`, { file });
    case 'TOO_MANY_ROWS':
      return t(`${prefix}.tooManyRows`, { max: error.meta?.max ?? maxRows });
    case 'PARSE_ERROR':
      return t(`${prefix}.parseError`, { file });
    default:
      // Exhaustiveness guard: a new MergeCsvErrorCode without a case above fails to
      // compile here rather than silently degrading to the generic message.
      error.code satisfies never;
      return t(`${errorsPrefix}.parseFailed`);
  }
}
