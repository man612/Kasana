import type { MsMoneyImportSummary } from '@bt/shared/types';

/** Completed jobs can land rows, report errors, do both, or do neither. */
type MsMoneyImportOutcome = 'success' | 'partial' | 'empty' | 'failure';

type ResultStat = {
  labelKey: string;
  count: number;
  showZero?: true;
};

/** Presentation of a finished Money result, not a restatement of the job status.
 * A landed row contributes to the outcome and to the ordered result grid from
 * the same entry. Optional retained-summary fields were absent in older jobs.
 * Account changes and skipped duplicates are shown but do not count as landed rows. */
export function projectMsMoneyImportResult({ summary }: { summary: MsMoneyImportSummary }) {
  const landed: ResultStat[] = [
    {
      labelKey: 'pages.importExport.msMoneyImport.done.transactionsImported',
      count: summary.transactionsImported,
      showZero: true,
    },
    {
      labelKey: 'pages.importExport.msMoneyImport.done.transfersImported',
      count: summary.transfersImported,
      showZero: true,
    },
    { labelKey: 'pages.importExport.msMoneyImport.done.outOfWalletImported', count: summary.outOfWalletImported },
    { labelKey: 'pages.importExport.msMoneyImport.done.voidedImported', count: summary.voidedImported ?? 0 },
    { labelKey: 'pages.importExport.msMoneyImport.done.mergedIntoPlanned', count: summary.merged ?? 0 },
  ];
  const stats: ResultStat[] = [
    {
      labelKey: 'pages.importExport.msMoneyImport.done.accountsCreated',
      count: summary.accountsCreated,
      showZero: true,
    },
    { labelKey: 'pages.importExport.msMoneyImport.done.accountsLinked', count: summary.accountsLinked, showZero: true },
    { labelKey: 'pages.importExport.msMoneyImport.done.accountsSkipped', count: summary.accountsSkipped },
    {
      labelKey: 'pages.importExport.msMoneyImport.done.categoriesCreated',
      count: summary.categoriesCreated,
      showZero: true,
    },
    { labelKey: 'pages.importExport.msMoneyImport.done.payeesCreated', count: summary.payeesCreated, showZero: true },
    ...landed,
    { labelKey: 'pages.importExport.msMoneyImport.done.duplicatesSkipped', count: summary.duplicatesSkipped },
  ];

  const hasImported = landed.reduce((total, stat) => total + stat.count, 0) > 0;
  const hasErrors = summary.errors.length > 0;
  const outcome: MsMoneyImportOutcome = hasImported
    ? hasErrors
      ? 'partial'
      : 'success'
    : hasErrors
      ? 'failure'
      : 'empty';

  return {
    outcome,
    stats: stats
      .filter(({ count, showZero }) => showZero || count > 0)
      .map(({ labelKey, count }) => ({ labelKey, count })),
  };
}
