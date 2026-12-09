import { CATEGORICAL_SERIES_PALETTE, OTHERS_SERIES_COLOR } from '@/composable/charts/categorical-series-palette';
import { describe, expect, it } from 'vitest';

import { buildContributionsChartModel } from '../subpages/investment-contributions/composables/contributions-derivations';
import {
  buildBreakdownModel,
  MAX_PORTFOLIO_SERIES,
  OTHERS_SERIES_ID,
} from '../subpages/net-worth-drivers/composables/net-worth-drivers-derivations';
import { useSeriesColors } from '../subpages/net-worth-drivers/composables/use-series-colors';
import { NET_WORTH_ASSET_KIND_COLORS as historyColors } from '../subpages/net-worth-history/composables/net-worth-history-derivations';
import { NET_WORTH_ASSET_KIND_COLORS } from './net-worth-asset-colors';
import { buildPortfolioSeriesLegend } from './portfolio-series-legend';

const portfolios = Array.from({ length: 10 }, (_, index) => ({
  portfolioId: `p${index}`,
  name: `Portfolio ${index}`,
}));

describe('portfolio series presentation', () => {
  it('retains input order, names, repeated colors and empty input', () => {
    const ordered = [portfolios[2]!, portfolios[0]!, portfolios[1]!];
    const palette = ['red', 'blue'];
    const legend = buildPortfolioSeriesLegend({ portfolios: ordered, palette });
    expect(legend).toEqual([
      { portfolioId: 'p2', name: 'Portfolio 2', color: 'red' },
      { portfolioId: 'p0', name: 'Portfolio 0', color: 'blue' },
      { portfolioId: 'p1', name: 'Portfolio 1', color: 'red' },
    ]);
    expect(buildPortfolioSeriesLegend({ portfolios: [], palette })).toEqual([]);
    expect(ordered.map((portfolio) => portfolio.portfolioId)).toEqual(['p2', 'p0', 'p1']);
    expect(palette).toEqual(['red', 'blue']);
  });

  it('preserves the shared history palette and Saved/Grown roles', () => {
    expect(historyColors).toBe(NET_WORTH_ASSET_KIND_COLORS);
    expect(NET_WORTH_ASSET_KIND_COLORS).toEqual({
      cash: 'rgb(16, 185, 129)',
      investments: 'rgb(59, 130, 246)',
      vehicles: 'rgb(245, 158, 11)',
      ventures: 'rgb(168, 85, 247)',
    });
    expect(useSeriesColors().value).toEqual({
      saved: 'rgb(16, 185, 129)',
      grown: 'rgb(59, 130, 246)',
    });
  });

  it('retains the driver cap, reserved cash color, Others and signed sparse slices', () => {
    const model = buildBreakdownModel({
      portfolios,
      buckets: [
        {
          periodStart: '2026-01-01',
          periodEnd: '2026-01-31',
          savings: { income: 10, expenses: 2, net: 8 },
          investments: {
            growth: 12,
            priceEffect: 12,
            dividends: 0,
            feesAndTaxes: 0,
            byPortfolio: [
              { portfolioId: 'p0', growth: 15 },
              { portfolioId: 'p8', growth: -5 },
              { portfolioId: 'p9', growth: 2 },
            ],
          },
          composition: { holdingsValue: 100, cashValue: 20 },
        },
      ],
    });
    expect(MAX_PORTFOLIO_SERIES).toBe(8);
    expect(model.legend.map((entry) => entry.portfolioId)).toEqual([
      ...portfolios.slice(0, 8).map((portfolio) => portfolio.portfolioId),
      OTHERS_SERIES_ID,
    ]);
    expect(model.legend.slice(0, 8).map((entry) => entry.color)).toEqual(
      CATEGORICAL_SERIES_PALETTE.filter((color) => color !== 'rgb(16, 185, 129)').slice(0, 8),
    );
    expect(model.legend[8]).toEqual({ portfolioId: '__others__', name: '', color: OTHERS_SERIES_COLOR });
    expect(model.bars[0]!.segments.map((segment) => segment.growth)).toEqual([15, 0, 0, 0, 0, 0, 0, 0, -3]);
    expect(model.bars[0]!.savedNet).toBe(8);
    expect(model.bars[0]!.growthTotal).toBe(12);
    expect(buildBreakdownModel({ portfolios: portfolios.slice(0, 8), buckets: [] }).legend).toHaveLength(8);
  });

  it('keeps contributions uncapped and preserves withdrawal, sparse amounts and totals', () => {
    const model = buildContributionsChartModel({
      response: {
        portfolios,
        buckets: [
          {
            periodStart: '2026-01-01',
            periodEnd: '2026-01-31',
            total: -4,
            savingsNet: 12,
            byPortfolio: [{ portfolioId: 'p9', amount: -4 }],
          },
        ],
      },
      palette: ['red', 'blue'],
    });
    expect(model.legend.map((entry) => entry.portfolioId)).toEqual(
      portfolios.map((portfolio) => portfolio.portfolioId),
    );
    expect(model.legend.map((entry) => entry.color)).toEqual([
      'red',
      'blue',
      'red',
      'blue',
      'red',
      'blue',
      'red',
      'blue',
      'red',
      'blue',
    ]);
    expect(model.bars[0]!.segments.map((segment) => segment.amount)).toEqual([0, 0, 0, 0, 0, 0, 0, 0, 0, -4]);
    expect(model.rangeTotal).toBe(-4);
    expect(model.savingsTotal).toBe(12);
    expect(model.average).toBeNull();
    expect(model.averagePerPeriod).toBe(-4);
    expect(model.bars[0]!.showMomChangeLabel).toBe(false);
  });
});
