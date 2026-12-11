/** Assign display colors in input order; callers retain selection, folding and palette policy. */
export const buildPortfolioSeriesLegend = ({
  portfolios,
  palette,
}: {
  portfolios: readonly { portfolioId: string; name: string }[];
  palette: readonly string[];
}): { portfolioId: string; name: string; color: string }[] =>
  portfolios.map((portfolio, index) => ({
    portfolioId: portfolio.portfolioId,
    name: portfolio.name,
    color: palette[index % palette.length]!,
  }));
