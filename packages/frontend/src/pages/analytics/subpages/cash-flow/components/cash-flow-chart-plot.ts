import {
  drawAnalyticsHorizontalGrid,
  drawAnalyticsNumericYAxis,
  drawAnalyticsZeroLine,
  styleAnalyticsBandAxis,
} from '@/composable/charts/draw-analytics-axes';
import * as d3 from 'd3';

import { type CashFlowBarInteraction, drawCashFlowBarLayer } from './cash-flow-chart-bar-layer';
import { calculateCashFlowMovingAverage, type CashFlowChartPoint } from './cash-flow-chart-series';
import type { ChartType } from './chart-type-switcher.vue';

type CashFlowPlotColors = { grid: string; text: string; income: string; expenses: string; movingAverage: string };

// Responsive margins based on container width
const getMargins = ({ width, shouldRotate }: { width: number; shouldRotate: boolean }) => {
  const isMobile = width < 400;
  return {
    top: 20,
    right: isMobile ? 10 : 20,
    left: isMobile ? 40 : 60,
    bottom: shouldRotate ? 70 : 40,
  };
};

/**
 * Owns SVG descendants, signed scales, three bar layouts and the moving-average line.
 * The widget retains ref/watch/resize ownership, tooltip state and date selection.
 */
export function renderCashFlowPlot({
  host,
  width,
  height,
  series: { points, type, showMovingAverage, highlightedKey },
  colors: palette,
  format: { formatPeriodLabel, formatAxisValue },
  interaction,
}: {
  host: SVGSVGElement;
  width: number;
  height: number;
  series: {
    points: CashFlowChartPoint[];
    type: ChartType;
    showMovingAverage?: boolean;
    highlightedKey: string | null;
  };
  colors: CashFlowPlotColors;
  format: { formatPeriodLabel: (periodStart: string) => string; formatAxisValue: (value: number) => string };
  interaction: CashFlowBarInteraction;
}) {
  const svg = d3.select(host);
  svg.selectAll('*').remove();

  const isMobile = width < 400;

  // Determine if labels should rotate based on available space per label
  // Each label needs ~50px when horizontal, less when rotated
  const spacePerLabel = width / points.length;
  const shouldRotateLabels = spacePerLabel < 55 || points.length >= 12;

  const margin = getMargins({ width, shouldRotate: shouldRotateLabels });
  const innerWidth = width - margin.left - margin.right;
  const innerHeight = height - margin.top - margin.bottom;

  const g = svg.append('g').attr('transform', `translate(${margin.left},${margin.top})`);

  // X scale (bands for each period)
  const xScale = d3
    .scaleBand()
    .domain(points.map((d) => d.periodStart))
    .range([0, innerWidth])
    .padding(0.2);

  // Calculate moving average if enabled
  const movingAverageData = showMovingAverage ? calculateCashFlowMovingAverage({ data: points }) : [];
  const validMAValues = movingAverageData.filter((v): v is number => v !== null);

  // Y scale depends on chart type
  let yScale: d3.ScaleLinear<number, number>;
  const maxIncome = d3.max(points, (d) => d.income) || 0;
  const maxExpenses = d3.max(points, (d) => d.expenses) || 0;

  if (type === 'stacked') {
    const maxStacked = d3.max(points, (d) => d.income + d.expenses) || 0;
    const maxMA = validMAValues.length > 0 ? Math.max(...validMAValues) : 0;
    const minMA = validMAValues.length > 0 ? Math.min(...validMAValues) : 0;
    const domainMax = Math.max(maxStacked, maxMA);
    const domainMin = Math.min(0, minMA);
    yScale = d3.scaleLinear().domain([domainMin, domainMax]).nice().range([innerHeight, 0]);
  } else if (type === 'mirrored') {
    // Include moving average in the domain for mirrored chart
    const maxMA = validMAValues.length > 0 ? Math.max(...validMAValues) : 0;
    const minMA = validMAValues.length > 0 ? Math.min(...validMAValues) : 0;
    const domainMax = Math.max(maxIncome, maxMA);
    const domainMin = Math.min(-maxExpenses, minMA);
    yScale = d3.scaleLinear().domain([domainMin, domainMax]).nice().range([innerHeight, 0]);
  } else {
    // grouped - include moving average (which can be negative when expenses > income)
    const maxMA = validMAValues.length > 0 ? Math.max(...validMAValues) : 0;
    const minMA = validMAValues.length > 0 ? Math.min(...validMAValues) : 0;
    const maxValue = Math.max(maxIncome, maxExpenses, maxMA);
    const minValue = Math.min(0, minMA);
    yScale = d3.scaleLinear().domain([minValue, maxValue]).nice().range([innerHeight, 0]);
  }

  // Grid lines
  drawAnalyticsHorizontalGrid({ g, yScale, innerWidth, gridColor: palette.grid });

  // X axis - always at the bottom for readability
  // Rotate labels based on available space (calculated above)
  const fontSize = isMobile ? '10px' : '12px';

  g.append('g')
    .attr('class', 'x-axis')
    .attr('transform', `translate(0,${innerHeight})`)
    .call(d3.axisBottom(xScale).tickFormat((d) => formatPeriodLabel(d as string)))
    .call((axis) => styleAnalyticsBandAxis(axis, { colors: palette, fontSize, shouldRotateLabels }));

  // Center line for mirrored chart (the zero axis)
  if (type === 'mirrored') {
    drawAnalyticsZeroLine({
      g,
      innerWidth,
      zeroY: yScale(0),
      gridColor: palette.grid,
      className: 'zero-line',
    });
  }

  // Y axis
  drawAnalyticsNumericYAxis({
    g,
    yScale,
    isMobile,
    formatAxisValue,
    colors: palette,
    fontSize,
    className: 'y-axis',
  });

  const bandwidth = xScale.bandwidth();
  drawCashFlowBarLayer({
    g,
    points,
    type,
    highlightedKey,
    xScale,
    yScale,
    innerHeight,
    bandwidth,
    colors: palette,
    interaction,
  });

  // Render moving average line
  if (showMovingAverage && movingAverageData.length > 0) {
    const lineData = points
      .map((d, i) => ({
        periodStart: d.periodStart,
        value: movingAverageData[i],
      }))
      .filter((d): d is { periodStart: string; value: number } => d.value !== null);

    const line = d3
      .line<{ periodStart: string; value: number }>()
      .x((d) => xScale(d.periodStart)! + bandwidth / 2)
      .y((d) => yScale(d.value))
      .curve(d3.curveMonotoneX);

    g.append('path')
      .datum(lineData)
      .attr('class', 'moving-average-line')
      .attr('fill', 'none')
      .attr('stroke', palette.movingAverage)
      .attr('stroke-width', 2.5)
      .attr('stroke-linecap', 'round')
      .attr('d', line);

    // Add dots at each data point
    g.selectAll('.ma-dot')
      .data(lineData)
      .enter()
      .append('circle')
      .attr('class', 'ma-dot')
      .attr('cx', (d) => xScale(d.periodStart)! + bandwidth / 2)
      .attr('cy', (d) => yScale(d.value))
      .attr('r', 4)
      .attr('fill', palette.movingAverage);
  }
}
