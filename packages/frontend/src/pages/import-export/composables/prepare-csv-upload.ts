import type { parseCsv } from '@/api/import-export';
import { layoutFingerprint } from '@/common/utils/layout-fingerprint';
import {
  type ColumnMatchResult,
  classifyTransactionTypeValues,
  matchColumns,
} from '@/pages/import-export/utils/auto-match';
import { type ColumnMapping, buildInitialColumnMapping } from '@/pages/import-export/utils/build-initial-mapping';
import type { mergeCsvFiles } from '@/pages/import-export/utils/merge-csv-files';
import { distinctColumnValues } from '@/pages/import-export/utils/transaction-type-coverage';
import { TransactionTypeOptionValue } from '@bt/shared/types';

interface PreparedCsvUpload {
  selection: File[];
  merged: Awaited<ReturnType<typeof mergeCsvFiles>>;
  response: Awaited<ReturnType<typeof parseCsv>>;
  fingerprint: string;
  headers: string[];
  match: ColumnMatchResult;
  mapping: ColumnMapping;
}

/** Stage a CSV upload without changing the wizard or its prior accepted selection. */
export async function prepareCsvUpload({
  files,
  isCurrent,
  loadParser,
  publish,
}: {
  files: File[];
  isCurrent: () => boolean;
  loadParser: () => Promise<{ parseCsv: typeof parseCsv }>;
  publish: (upload: PreparedCsvUpload) => void;
}) {
  const selection = [...files];

  try {
    // Merge errors retain their localized caller contract.
    const { mergeCsvFiles } = await import('@/pages/import-export/utils/merge-csv-files');
    if (!isCurrent()) return;
    const merged = await mergeCsvFiles({ files: selection });
    if (!isCurrent()) return;

    const { parseCsv } = await loadParser();
    if (!isCurrent()) return;
    const response = await parseCsv({ fileContent: merged.combinedContent });
    if (!isCurrent()) return;

    const fingerprint = await layoutFingerprint({ value: JSON.stringify(response.headers) });
    if (!isCurrent()) return;

    const headers = response.headers.filter((h) => h !== '');
    const match = matchColumns({ headers });
    const mapping = buildInitialColumnMapping({ matchResult: match, preview: response.preview });

    // Scan staged rows beyond the capped preview using positional headers (including empty names).
    const transactionType = mapping.transactionType;
    if (transactionType.option === TransactionTypeOptionValue.dataSourceColumn && transactionType.columnName) {
      const distinctValues = distinctColumnValues({
        headers: response.headers,
        dataRows: merged.dataRows,
        columnName: transactionType.columnName,
      });
      const { income, expense } = classifyTransactionTypeValues({ distinctValues });
      mapping.transactionType = { ...transactionType, incomeValues: income, expenseValues: expense };
    }

    // Keep publication in the same turn as the ownership check; a stale selection cannot reset the wizard.
    if (!isCurrent()) return;
    publish({ selection, merged, response, fingerprint, headers, match, mapping });
  } catch (error) {
    // A superseded or reset request cannot surface an obsolete upload error.
    if (isCurrent()) throw error;
  }
}
