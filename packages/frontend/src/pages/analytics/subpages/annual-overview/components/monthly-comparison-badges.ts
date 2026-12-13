import { isGoodChange, type MetricType } from '@/common/utils/analytics-metric';
import * as d3 from 'd3';

import { getMonthlyComparisonCategoryAmount, type MonthlyComparisonPoint } from './monthly-comparison-series';

/** Draws the existing relative-change annotations above the plot's bar layer. */
export function drawMonthlyComparisonBadges({
  g,
  points,
  xScale,
  yScale,
  bandwidth,
  zeroY,
  isMobile,
  isStacked,
  renderCategoryIds,
  metric,
  colors,
}: {
  g: d3.Selection<SVGGElement, unknown, null, undefined>;
  points: MonthlyComparisonPoint[];
  xScale: d3.ScaleBand<string>;
  yScale: d3.ScaleLinear<number, number>;
  bandwidth: number;
  zeroY: number;
  isMobile: boolean;
  isStacked: boolean;
  renderCategoryIds: ReadonlySet<string>;
  metric: MetricType;
  colors: { text: string; positive: string; negative: string; averageLabelBg: string };
}): void {
  // MoM change badges with background
  // Past two dozen bars the change badges overlap into noise.
  const badgeData = points.length > 24 ? [] : points.filter((d) => d.momChange !== undefined);
  const badgeFontSize = isMobile ? 9 : 11;
  const badgePadding = { x: 4, y: 2 };

  // Helper to get badge Y position
  const getBadgeY = (d: MonthlyComparisonPoint) => {
    if (isStacked && d.categories) {
      const sum = d.categories
        .filter((cat) => renderCategoryIds.has(cat.categoryId))
        .reduce((acc, cat) => acc + getMonthlyComparisonCategoryAmount({ category: cat, metric }), 0);
      return yScale(sum) - 8;
    }
    const barY = d.value >= 0 ? yScale(d.value) : zeroY;
    return barY - 8;
  };

  // Helper to get badge color
  const getBadgeColor = (d: MonthlyComparisonPoint) => {
    if (d.momChange === 0) return colors.text;
    return isGoodChange({ metric: metric, change: d.momChange! }) ? colors.positive : colors.negative;
  };

  // Create groups for each badge (background + text)
  const badgeGroups = g
    .selectAll('.mom-badge-group')
    .data(badgeData)
    .enter()
    .append('g')
    .attr('class', 'mom-badge-group');

  // Add text first to measure it
  const badgeTexts = badgeGroups
    .append('text')
    .attr('class', 'mom-badge')
    .attr('x', (d) => xScale(d.periodStart)! + bandwidth / 2)
    .attr('y', (d) => getBadgeY(d))
    .attr('text-anchor', 'middle')
    .attr('font-size', `${badgeFontSize}px`)
    .attr('font-weight', '600')
    .attr('fill', (d) => getBadgeColor(d))
    .text((d) => `${d.momChange! > 0 ? '+' : ''}${d.momChange}%`);

  // Add background rectangles behind text
  badgeTexts.each(function () {
    const textEl = this as SVGTextElement;
    const bbox = textEl.getBBox();
    const group = d3.select(textEl.parentNode as SVGGElement);

    // Insert rect before text (so it appears behind)
    group
      .insert('rect', '.mom-badge')
      .attr('class', 'mom-badge-bg')
      .attr('x', bbox.x - badgePadding.x)
      .attr('y', bbox.y - badgePadding.y)
      .attr('width', bbox.width + badgePadding.x * 2)
      .attr('height', bbox.height + badgePadding.y * 2)
      .attr('fill', colors.averageLabelBg)
      .attr('rx', 3);
  });
}
