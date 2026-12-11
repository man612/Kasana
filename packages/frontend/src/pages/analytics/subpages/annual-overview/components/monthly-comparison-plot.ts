import { isGoodChange, type MetricType } from '@/common/utils/analytics-metric';
import {
  drawAnalyticsHorizontalGrid,
  drawAnalyticsNumericYAxis,
  drawAnalyticsZeroLine,
  styleAnalyticsBandAxis,
} from '@/composable/charts/draw-analytics-axes';
import { renderAverageLine } from '@/composable/charts/render-average-line';
import type { CashFlowCategoryData } from '@bt/shared/types';
import * as d3 from 'd3';

import { getMonthlyComparisonCategoryAmount, type MonthlyComparisonPoint } from './monthly-comparison-series';

const getMargins = ({ width, shouldRotate }: { width: number; shouldRotate: boolean }) => {
  const isMobile = width < 400;
  return {
    top: 40, // Space for MoM badges
    right: isMobile ? 10 : 20,
    left: isMobile ? 40 : 60,
    bottom: shouldRotate ? 70 : 40,
  };
};

// The permitted signed domain covers all positive or all negative segments, regardless of draw order.
const sumBySign = ({ amounts, keepPositive }: { amounts: number[]; keepPositive: boolean }): number =>
  amounts.reduce((acc, amount) => acc + (keepPositive ? Math.max(amount, 0) : Math.min(amount, 0)), 0);

type ChartPointer = Pick<MouseEvent, 'clientX' | 'clientY'>;

/** A complete redraw owns the SVG and its focus handoff; the component owns scheduling and tooltip state. */
export function renderMonthlyComparisonPlot({
  host,
  width,
  height,
  series: { points, categories, metric, pickOrder, averageValue },
  colors,
  format: { formatPeriodLabel, formatAxisValue, formatAverageLabel },
  interaction: {
    bindPeriodKeyboard,
    handleMouseEnter,
    handleStackedMouseEnter,
    handleStackedMouseLeave,
    handleAverageLabelMouseEnter,
    handleMouseMove,
    handleMouseLeave,
    handleBarClick,
  },
}: {
  host: SVGSVGElement;
  width: number;
  height: number;
  series: {
    points: MonthlyComparisonPoint[];
    categories: CashFlowCategoryData[];
    metric: MetricType;
    pickOrder: readonly string[] | null;
    averageValue: number | null;
  };
  colors: { grid: string; text: string; bar: string; averageLabelBg: string; positive: string; negative: string };
  format: {
    formatPeriodLabel: (periodStart: string) => string;
    formatAxisValue: (value: number) => string;
    formatAverageLabel: (value: number) => string;
  };
  interaction: {
    bindPeriodKeyboard: (input: {
      element: SVGElement;
      period: MonthlyComparisonPoint;
      category?: CashFlowCategoryData;
    }) => void;
    handleMouseEnter: (event: ChartPointer, period: MonthlyComparisonPoint) => void;
    handleStackedMouseEnter: (
      event: ChartPointer,
      period: MonthlyComparisonPoint,
      category: CashFlowCategoryData,
    ) => void;
    handleStackedMouseLeave: () => void;
    handleAverageLabelMouseEnter: (event: MouseEvent, averageValue: number) => void;
    handleMouseMove: (event: MouseEvent) => void;
    handleMouseLeave: () => void;
    handleBarClick: (event: MouseEvent, point: MonthlyComparisonPoint) => void;
  };
}) {
  const hasStackedBars = categories.length > 1;
  // D3 rebuilds the SVG on a period change or resize. Preserve the identity
  // of the focused bar, not its previous index in the rendered array.
  const active = document.activeElement;
  const focusedKey = host.contains(active) ? active?.getAttribute('data-period-action') : null;
  const focusedRange = focusedKey ? active?.getAttribute('data-period-range') : null;
  if (focusedKey) handleMouseLeave();

  const svg = d3.select(host);
  svg.selectAll('*').remove();

  // Add defs element for gradients and filters
  svg.append('defs');

  const isMobile = width < 400;

  const spacePerLabel = width / points.length;
  const shouldRotateLabels = spacePerLabel < 55 || points.length >= 12;

  const margin = getMargins({ width, shouldRotate: shouldRotateLabels });
  const innerWidth = width - margin.left - margin.right;
  const innerHeight = height - margin.top - margin.bottom;

  const g = svg.append('g').attr('transform', `translate(${margin.left},${margin.top})`);

  // X scale
  const xScale = d3
    .scaleBand()
    .domain(points.map((d) => d.periodStart))
    .range([0, innerWidth])
    .padding(0.3);

  // Determine if we're rendering stacked bars
  const isStacked = hasStackedBars && points.some((d) => d.categories && d.categories.length > 0);

  // Get list of category IDs to render (only those with data for current metric)
  const renderCategoryIds = new Set(categories.map((c) => c.categoryId));

  // Y scale — the domain has to cover negatives: a bucket whose refunds outweigh its purchases
  // reports negative expenses.
  let yMax = 0;
  let yMin = 0;
  if (isStacked) {
    // A stack's running total peaks at the sum of its positive segments and bottoms out at the sum
    // of its negative ones, whatever order they are drawn in.
    points.forEach((period) => {
      if (!period.categories) return;
      const amounts = period.categories
        .filter((cat) => renderCategoryIds.has(cat.categoryId))
        .map((cat) => getMonthlyComparisonCategoryAmount({ category: cat, metric }));
      yMax = Math.max(yMax, sumBySign({ amounts, keepPositive: true }));
      yMin = Math.min(yMin, sumBySign({ amounts, keepPositive: false }));
    });
  } else {
    yMax = d3.max(points, (d) => d.value) || 0;
    yMin = Math.min(d3.min(points, (d) => d.value) || 0, 0);
  }

  const yScale = d3
    .scaleLinear()
    .domain([yMin, Math.max(yMax, 0)])
    .nice()
    .range([innerHeight, 0]);

  // Grid lines
  drawAnalyticsHorizontalGrid({ g, yScale, innerWidth, gridColor: colors.grid });

  // Zero line, drawn whenever the domain crosses zero
  if (yMin < 0) {
    drawAnalyticsZeroLine({
      g,
      innerWidth,
      zeroY: yScale(0),
      gridColor: colors.grid,
    });
  }

  // X axis
  const fontSize = isMobile ? '10px' : '12px';
  const maxTicks = Math.max(2, Math.floor(innerWidth / 48));
  const tickStep = Math.ceil(xScale.domain().length / maxTicks);

  g.append('g')
    .attr('class', 'x-axis')
    .attr('transform', `translate(0,${innerHeight})`)
    .call(
      d3
        .axisBottom(xScale)
        .tickValues(xScale.domain().filter((_, index) => index % tickStep === 0))
        .tickFormat((d) => formatPeriodLabel(d as string)),
    )
    .call((axis) => styleAnalyticsBandAxis(axis, { colors, fontSize, shouldRotateLabels }));

  // Y axis
  drawAnalyticsNumericYAxis({
    g,
    yScale,
    isMobile,
    formatAxisValue,
    colors,
    fontSize,
    className: 'y-axis',
  });

  // Average line - rendered BEFORE bars so it appears below them.
  // This prevents interference with bar hover events.
  if (averageValue !== null) {
    const avgValue = averageValue;
    renderAverageLine({
      g,
      innerWidth,
      y: yScale(avgValue),
      label: formatAverageLabel(avgValue),
      labelBackground: colors.averageLabelBg,
      onEnter: (event: MouseEvent) => handleAverageLabelMouseEnter(event, avgValue),
      onMove: handleMouseMove,
      onLeave: handleMouseLeave,
      hitBand: true,
      raiseOnHover: true,
    });
  }

  // Bars
  const MAX_BAR_WIDTH = 60;
  const bandwidth = xScale.bandwidth();
  const barWidth = Math.min(bandwidth, MAX_BAR_WIDTH);
  const barOffset = (bandwidth - barWidth) / 2;

  const zeroY = yScale(0);

  // Helper to create a path with only top corners rounded
  const createTopRoundedRect = ({
    x,
    y,
    width: w,
    height: h,
    radius,
  }: {
    x: number;
    y: number;
    width: number;
    height: number;
    radius: number;
  }) => {
    const r = Math.min(radius, h / 2, w / 2);
    return `
      M ${x + r} ${y}
      L ${x + w - r} ${y}
      Q ${x + w} ${y} ${x + w} ${y + r}
      L ${x + w} ${y + h}
      L ${x} ${y + h}
      L ${x} ${y + r}
      Q ${x} ${y} ${x + r} ${y}
      Z
    `;
  };

  if (isStacked) {
    // Render stacked bars
    points.forEach((period) => {
      if (!period.categories) return;

      let currentY = zeroY; // Stack grows away from the zero line, in both directions

      // Filter to only categories with data for current metric, then sort
      const filteredCategories = period.categories.filter((cat) => renderCategoryIds.has(cat.categoryId));
      // Only an include list carries a meaningful order; otherwise keep what the API returned.
      const sortedCategories = pickOrder
        ? [...filteredCategories].sort((a, b) => pickOrder.indexOf(a.categoryId) - pickOrder.indexOf(b.categoryId))
        : filteredCategories;

      // Find which segments actually have height (non-zero amounts)
      const visibleSegments = sortedCategories.filter(
        (cat) => getMonthlyComparisonCategoryAmount({ category: cat, metric }) > 0,
      );
      const topSegmentId = visibleSegments.length > 0 ? visibleSegments[visibleSegments.length - 1]!.categoryId : null;

      // Inner shadow height to help distinguish segments with similar colors
      const shadowHeight = 4;
      let segmentIndex = 0;
      let previousSegmentColor: string | null = null;

      sortedCategories.forEach((cat) => {
        const catAmount = getMonthlyComparisonCategoryAmount({ category: cat, metric });
        if (catAmount === 0) return; // Skip categories with zero amount

        // Signed: a refund-dominated category has a negative amount and must pull the stack back
        // down rather than add another block on top of it.
        const signedHeight = zeroY - yScale(catAmount);
        const catHeight = Math.abs(signedHeight);
        const segmentY = signedHeight >= 0 ? currentY - signedHeight : currentY;
        currentY -= signedHeight;

        const isTopSegment = cat.categoryId === topSegmentId;
        const segmentX = xScale(period.periodStart)! + barOffset;

        if (isTopSegment) {
          // Use path for top segment with only top corners rounded
          g.append('path')
            .attr('class', 'bar-segment')
            .attr('data-category-id', cat.categoryId)
            .attr(
              'd',
              createTopRoundedRect({ x: segmentX, y: segmentY, width: barWidth, height: catHeight, radius: 4 }),
            )
            .attr('fill', cat.color)
            .style('cursor', 'pointer')
            .on('mouseenter', (event: MouseEvent) => handleStackedMouseEnter(event, period, cat))
            .on('mousemove', handleMouseMove)
            .on('mouseleave', handleStackedMouseLeave)
            .on('click', (event: MouseEvent) => handleBarClick(event, period))
            .each(function () {
              bindPeriodKeyboard({ element: this, period, category: cat });
            });
        } else {
          // Regular rect for other segments (no rounding)
          g.append('rect')
            .attr('class', 'bar-segment')
            .attr('data-category-id', cat.categoryId)
            .attr('x', segmentX)
            .attr('y', segmentY)
            .attr('width', barWidth)
            .attr('height', catHeight)
            .attr('fill', cat.color)
            .style('cursor', 'pointer')
            .on('mouseenter', (event: MouseEvent) => handleStackedMouseEnter(event, period, cat))
            .on('mousemove', handleMouseMove)
            .on('mouseleave', handleStackedMouseLeave)
            .on('click', (event: MouseEvent) => handleBarClick(event, period))
            .each(function () {
              bindPeriodKeyboard({ element: this, period, category: cat });
            });
        }

        // Add inner shadow only between segments with the same color
        // This helps distinguish same-color segments without affecting different-color boundaries
        if (segmentIndex > 0 && previousSegmentColor === cat.color) {
          // Create unique gradient ID for this segment's inner shadow
          const gradientId = `inner-shadow-${period.periodStart}-${cat.categoryId}`;

          // Define gradient for inner shadow (transparent at top, dark at bottom)
          const gradient = svg
            .select('defs')
            .append('linearGradient')
            .attr('id', gradientId)
            .attr('x1', '0%')
            .attr('y1', '0%')
            .attr('x2', '0%')
            .attr('y2', '100%');

          gradient.append('stop').attr('offset', '0%').attr('stop-color', 'rgba(0, 0, 0, 0)');
          gradient.append('stop').attr('offset', '100%').attr('stop-color', 'rgba(0, 0, 0, 0.3)');

          const actualShadowHeight = Math.min(shadowHeight, catHeight);
          g.append('rect')
            .attr('class', 'segment-shadow')
            .attr('x', segmentX)
            .attr('y', segmentY + catHeight - actualShadowHeight)
            .attr('width', barWidth)
            .attr('height', actualShadowHeight)
            .attr('fill', `url(#${gradientId})`)
            .style('pointer-events', 'none');
        }

        previousSegmentColor = cat.color;
        segmentIndex++;
      });
    });
  } else {
    // Render simple bars
    g.selectAll('.bar')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset)
      .attr('y', (d) => (d.value >= 0 ? yScale(d.value) : zeroY))
      .attr('width', barWidth)
      .attr('height', (d) => Math.abs(yScale(d.value) - zeroY))
      .attr('fill', colors.bar)
      .attr('rx', 4)
      .attr('ry', 4)
      .style('cursor', 'pointer')
      .on('mouseenter', handleMouseEnter)
      .on('mousemove', handleMouseMove)
      .on('mouseleave', handleMouseLeave)
      .on('click', (event: MouseEvent, d) => handleBarClick(event, d))
      .each(function (d) {
        // A zero-height bar has no visible pointer target or focus outline.
        if (d.value !== 0) bindPeriodKeyboard({ element: this, period: d });
      });
  }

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

  // A redraw can change a category segment into an aggregate bar (or vice
  // versa). Both select the same date range. Keep the exact segment when
  // possible, otherwise use the first visible action for that same range.
  // Never pull focus back if another control took it during the redraw.
  if (focusedKey && focusedRange && document.activeElement === document.body) {
    const periodActions = Array.from(host.querySelectorAll<SVGElement>('[data-period-action]')).filter(
      (element) => element.getAttribute('data-period-range') === focusedRange,
    );
    const replacement =
      periodActions.find((element) => element.getAttribute('data-period-action') === focusedKey) ?? periodActions[0];
    (replacement ?? host).focus({ preventScroll: true });
  }
}

export function setMonthlyComparisonSegmentHighlight({
  host,
  categoryId,
}: {
  host: SVGSVGElement;
  categoryId?: string;
}) {
  const segments = d3.select(host).selectAll('.bar-segment').transition().duration(150);
  if (categoryId === undefined) {
    segments.style('opacity', null);
    return;
  }
  segments.style('opacity', function () {
    const segmentCategoryId = d3.select(this).attr('data-category-id');
    return segmentCategoryId === categoryId ? 1 : 0.3;
  });
}
