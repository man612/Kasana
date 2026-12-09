import type { Period } from '@/composable/use-period-navigation';

export function buildPortfolioReportParams<Granularity extends string>({
  period,
  granularity,
  portfolioIds,
}: {
  period: Period;
  granularity: Granularity;
  portfolioIds: string[];
}) {
  return {
    from: period.from,
    to: period.to,
    granularity,
    // Use the unfiltered request/cache-key representation when all portfolios are selected.
    portfolioIds: portfolioIds.length > 0 ? portfolioIds : undefined,
  };
}
