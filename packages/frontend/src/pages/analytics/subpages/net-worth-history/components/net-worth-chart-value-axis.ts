import type { getChartColors } from '@/composable/charts/chart-colors';
import { NET_WORTH_ASSET_KINDS } from '@bt/shared/types';
import * as d3 from 'd3';

import type { computeLiabilityScale, NetWorthDisplayPoint } from '../composables/net-worth-history-derivations';

// Asymmetric mode: positive region keeps most of the plot, the owed region gets
// the rest on its own zoomed scale.
const POSITIVE_REGION_RATIO = 0.82;
// Headroom below the deepest owed bar so it doesn't touch the plot edge.
const OWED_DOMAIN_HEADROOM = 1.1;
const OWED_REGION_TINT_OPACITY = 0.08;

// The asset stack rises to the sum of its positive kinds and hangs to the sum of
// its negative ones; the y-domain needs both extremes so a rare negative kind
// (an overdrawn cash bucket) isn't clipped.
const positiveAssetSum = (point: NetWorthDisplayPoint): number =>
  NET_WORTH_ASSET_KINDS.reduce((sum, kind) => {
    const value = point.assetsByKind[kind] ?? 0;
    return value > 0 ? sum + value : sum;
  }, 0);

const negativeAssetSum = (point: NetWorthDisplayPoint): number =>
  NET_WORTH_ASSET_KINDS.reduce((sum, kind) => {
    const value = point.assetsByKind[kind] ?? 0;
    return value < 0 ? sum + value : sum;
  }, 0);

/** Draws the original tint/grid/value axes before the plot adds marks, and returns the shared pixel mapping. */
export function drawNetWorthValueAxis({
  g,
  points,
  averageOwed,
  liabilityScale,
  innerWidth,
  innerHeight,
  isMobile,
  fontSize,
  colors,
  formatAxisValue,
}: {
  g: d3.Selection<SVGGElement, unknown, null, undefined>;
  points: NetWorthDisplayPoint[];
  averageOwed: number;
  liabilityScale: ReturnType<typeof computeLiabilityScale>;
  innerWidth: number;
  innerHeight: number;
  isMobile: boolean;
  fontSize: string;
  colors: Pick<ReturnType<typeof getChartColors>, 'grid' | 'text' | 'appExpense' | 'foreground'>;
  formatAxisValue: (amount: number) => string;
}) {
  const drawYAxisWithGrid = ({
    scale,
    tickValues,
    tickCount,
  }: {
    scale: d3.ScaleLinear<number, number>;
    tickValues?: number[];
    tickCount?: number;
  }) => {
    const gridAxis = d3
      .axisLeft(scale)
      .tickSize(-innerWidth)
      .tickFormat(() => '');
    const labelAxis = d3.axisLeft(scale).tickFormat((value) => formatAxisValue(value as number));
    if (tickValues) {
      gridAxis.tickValues(tickValues);
      labelAxis.tickValues(tickValues);
    }
    if (tickCount !== undefined) {
      gridAxis.ticks(tickCount);
      labelAxis.ticks(tickCount);
    }

    g.append('g')
      .attr('class', 'grid')
      .call(gridAxis)
      .call((grid) => {
        grid.select('.domain').remove();
        grid.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.5);
      });

    g.append('g')
      .attr('class', 'y-axis')
      .call(labelAxis)
      .call((axis) => {
        axis.select('.domain').attr('stroke', colors.grid);
        axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
        axis.selectAll('.tick line').attr('stroke', colors.grid);
        // The "$0" label anchors the whole read of the chart — assets above it,
        // liabilities below — so it gets full-contrast text while the rest stay muted.
        axis
          .selectAll('.tick')
          .filter((value) => (value as number) === 0)
          .select('text')
          .attr('fill', colors.foreground)
          .attr('font-weight', 600);
      });
  };

  // Faint wash over everything under the baseline so the owed half reads as
  // negative territory even where the red bars are short.
  const drawOwedRegionTint = ({ baselineY }: { baselineY: number }) => {
    if (innerHeight - baselineY <= 0) return;
    g.append('rect')
      .attr('class', 'owed-region-tint')
      .attr('x', 0)
      .attr('y', baselineY)
      .attr('width', innerWidth)
      .attr('height', innerHeight - baselineY)
      .attr('fill', colors.appExpense)
      .attr('fill-opacity', OWED_REGION_TINT_OPACITY)
      .style('pointer-events', 'none');
  };

  // Signed value → pixel. On the shared scale this is one linear mapping; in
  // asymmetric mode the owed region gets its own zoomed sub-scale below the
  // baseline so small debts stay visible next to large assets.
  let yFor: (value: number) => number;
  let centerY: number;

  const { asymmetric, maxPositive, maxOwed } = liabilityScale;

  if (asymmetric) {
    centerY = innerHeight * POSITIVE_REGION_RATIO;
    const yPositive = d3.scaleLinear().domain([0, maxPositive]).nice().range([centerY, 0]);
    const yOwed = d3
      .scaleLinear()
      .domain([0, -maxOwed * OWED_DOMAIN_HEADROOM])
      .range([centerY, innerHeight]);
    yFor = (value) => (value >= 0 ? yPositive(value) : yOwed(value));

    drawOwedRegionTint({ baselineY: centerY });

    drawYAxisWithGrid({ scale: yPositive, tickCount: isMobile ? 4 : 5 });

    // A couple of real-valued ticks in the zoomed region signal its own scale.
    const owedTicks = yOwed.ticks(2).filter((value) => value < 0);
    drawYAxisWithGrid({ scale: yOwed, tickValues: owedTicks.length > 0 ? owedTicks : [-maxOwed] });
  } else {
    const allValues = points.flatMap((point) => [
      positiveAssetSum(point),
      negativeAssetSum(point),
      point.liabilitiesTotal,
      point.netWorth,
    ]);
    if (averageOwed > 0) allValues.push(-averageOwed);
    const yScale = d3
      .scaleLinear()
      .domain([Math.min(0, d3.min(allValues) ?? 0), Math.max(0, d3.max(allValues) ?? 0)])
      .nice()
      .range([innerHeight, 0]);
    yFor = yScale;
    centerY = yScale(0);

    drawOwedRegionTint({ baselineY: centerY });
    drawYAxisWithGrid({ scale: yScale, tickCount: isMobile ? 5 : 6 });
  }

  return { yFor, centerY };
}
