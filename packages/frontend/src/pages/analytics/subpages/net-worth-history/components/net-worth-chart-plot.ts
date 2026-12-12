import type { getChartColors } from '@/composable/charts/chart-colors';
import { NET_WORTH_ASSET_KINDS } from '@bt/shared/types';
import * as d3 from 'd3';

import {
  type computeLiabilityScale,
  NET_WORTH_ASSET_KIND_COLORS,
  type NetWorthDisplayPoint,
} from '../composables/net-worth-history-derivations';
import { drawNetWorthValueAxis } from './net-worth-chart-value-axis';

const MAX_BAR_WIDTH = 60;
// Below this container width the chart tightens margins and shrinks tick labels.
const MOBILE_BREAKPOINT_PX = 400;
// Beyond this many buckets, per-point dots on the net-worth line become noise.
const MAX_DOTTED_POINTS = 62;
const AVERAGE_LINE_OPACITY = 0.55;
// The zero baseline runs this far past the plot's left edge so it meets the "$0"
// tick mark (d3's default tick size) instead of floating away from its label.
const ZERO_LINE_TICK_OVERHANG_PX = 6;

const getMargins = ({ width }: { width: number }) => {
  const isMobile = width < MOBILE_BREAKPOINT_PX;
  return { top: 12, right: isMobile ? 10 : 20, bottom: 28, left: isMobile ? 40 : 60 };
};

/** Replaces one complete signed SVG frame without owning Vue state or currency/period formatting. */
export function renderNetWorthChartPlot({
  host,
  container,
  points,
  averageOwed,
  liabilityScale,
  colors,
  formatAxisLabel,
  formatAxisValue,
  showTooltip,
  hideTooltip,
}: {
  host: SVGSVGElement;
  container: HTMLDivElement;
  points: NetWorthDisplayPoint[];
  averageOwed: number;
  liabilityScale: ReturnType<typeof computeLiabilityScale>;
  colors: Pick<ReturnType<typeof getChartColors>, 'grid' | 'card' | 'text' | 'appExpense' | 'foreground'>;
  formatAxisLabel: (date: string) => string;
  formatAxisValue: (amount: number) => string;
  showTooltip: (target: { event: MouseEvent; point: NetWorthDisplayPoint }) => void;
  hideTooltip: () => void;
}) {
  const svg = d3.select(host);
  svg.selectAll('*').remove();

  if (points.length === 0) return;

  const width = container.clientWidth;
  const height = container.clientHeight;
  const isMobile = width < MOBILE_BREAKPOINT_PX;
  const fontSize = isMobile ? '10px' : '12px';
  const margin = getMargins({ width });
  const innerWidth = width - margin.left - margin.right;
  const innerHeight = height - margin.top - margin.bottom;

  const g = svg.append('g').attr('transform', `translate(${margin.left},${margin.top})`);

  const xScale = d3
    .scaleBand()
    .domain(points.map((point) => point.date))
    .range([0, innerWidth])
    .padding(0.2);

  const { yFor, centerY } = drawNetWorthValueAxis({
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
  });
  const { asymmetric } = liabilityScale;

  // X axis: thinned tick set — a weekly all-time range can hold hundreds of buckets.
  const maxTicks = isMobile ? 4 : 8;
  const tickStep = Math.max(1, Math.ceil(points.length / maxTicks));
  const tickValues = points.map((point) => point.date).filter((_, index) => index % tickStep === 0);

  g.append('g')
    .attr('class', 'x-axis')
    .attr('transform', `translate(0,${innerHeight})`)
    .call(
      d3
        .axisBottom(xScale)
        .tickValues(tickValues)
        .tickFormat((value) => formatAxisLabel(value as string)),
    )
    .call((axis) => {
      axis.select('.domain').attr('stroke', colors.grid);
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
      axis.selectAll('.tick line').attr('stroke', colors.grid);
    });

  const bandwidth = xScale.bandwidth();
  const barWidth = Math.min(bandwidth, MAX_BAR_WIDTH);
  const barOffset = (bandwidth - barWidth) / 2;
  const barX = (point: NetWorthDisplayPoint) => xScale(point.date)! + barOffset;

  // Signed bars: positive values rise from the baseline, negative hang below it.
  // Liabilities keep their sign — an overpaid card genuinely draws above zero.
  const drawSignedBars = ({
    className,
    accessor,
    fill,
  }: {
    className: string;
    accessor: (point: NetWorthDisplayPoint) => number;
    fill: string;
  }) => {
    g.selectAll(`.${className}`)
      .data(points)
      .enter()
      .append('rect')
      .attr('class', className)
      .attr('x', barX)
      .attr('y', (point) => Math.min(yFor(accessor(point)), centerY))
      .attr('width', barWidth)
      .attr('height', (point) => Math.abs(yFor(accessor(point)) - centerY))
      .attr('fill', fill)
      .attr('rx', 2)
      .attr('ry', 2)
      .style('pointer-events', 'none');
  };

  // Stacked asset bars: each present kind is its own segment. Positive kinds stack
  // upward from the baseline; a negative kind hangs below it, continuing its own
  // downward run so a positive kind never masks it.
  interface AssetSegmentRect {
    x: number;
    y: number;
    height: number;
    color: string;
  }
  const assetSegments: AssetSegmentRect[] = [];
  for (const point of points) {
    const x = barX(point);
    let posCum = 0;
    let negCum = 0;
    for (const kind of NET_WORTH_ASSET_KINDS) {
      const value = point.assetsByKind[kind] ?? 0;
      if (value === 0) continue;
      const color = NET_WORTH_ASSET_KIND_COLORS[kind];
      const [from, to] = value > 0 ? [posCum, (posCum += value)] : [negCum, (negCum += value)];
      const yStart = yFor(from);
      const yEnd = yFor(to);
      assetSegments.push({ x, y: Math.min(yStart, yEnd), height: Math.abs(yStart - yEnd), color });
    }
  }

  g.selectAll('.bar-asset-segment')
    .data(assetSegments)
    .enter()
    .append('rect')
    .attr('class', 'bar-asset-segment')
    .attr('x', (segment) => segment.x)
    .attr('y', (segment) => segment.y)
    .attr('width', barWidth)
    .attr('height', (segment) => segment.height)
    .attr('fill', (segment) => segment.color)
    .style('pointer-events', 'none');

  drawSignedBars({
    className: 'bar-liabilities',
    accessor: (point) => point.liabilitiesTotal,
    fill: colors.appExpense,
  });

  // Zero baseline, drawn over the bars so both stacks visibly hang off it, and in
  // muted-foreground rather than grid so it reads as a divider instead of one more
  // gridline. It overhangs to the left to meet its own "$0" tick.
  // Slightly heavier in asymmetric mode — it doubles as the scale break.
  g.append('line')
    .attr('class', 'zero-line')
    .attr('x1', -ZERO_LINE_TICK_OVERHANG_PX)
    .attr('x2', innerWidth)
    .attr('y1', centerY)
    .attr('y2', centerY)
    .attr('stroke', colors.text)
    .attr('stroke-width', asymmetric ? 2 : 1.5)
    .style('pointer-events', 'none');

  // Dashed average-liabilities reference in the owed (negative) region.
  if (averageOwed > 0) {
    g.append('line')
      .attr('class', 'average-liabilities-line')
      .attr('x1', 0)
      .attr('x2', innerWidth)
      .attr('y1', yFor(-averageOwed))
      .attr('y2', yFor(-averageOwed))
      .attr('stroke', colors.appExpense)
      .attr('stroke-opacity', AVERAGE_LINE_OPACITY)
      .attr('stroke-width', 1.5)
      .attr('stroke-dasharray', '6,4')
      .style('pointer-events', 'none');
  }

  // Net-worth overlay: theme foreground line so it reads over both bar colours.
  const bandCenter = (point: NetWorthDisplayPoint) => xScale(point.date)! + bandwidth / 2;

  const line = d3
    .line<NetWorthDisplayPoint>()
    .x(bandCenter)
    .y((point) => yFor(point.netWorth))
    .curve(d3.curveMonotoneX);

  g.append('path')
    .datum(points)
    .attr('class', 'net-worth-line')
    .attr('fill', 'none')
    .attr('stroke', colors.foreground)
    .attr('stroke-width', 2)
    .attr('stroke-linecap', 'round')
    .style('pointer-events', 'none')
    .attr('d', line);

  if (points.length <= MAX_DOTTED_POINTS) {
    g.selectAll('.net-worth-dot')
      .data(points)
      .enter()
      .append('circle')
      .attr('class', 'net-worth-dot')
      .attr('cx', bandCenter)
      .attr('cy', (point) => yFor(point.netWorth))
      .attr('r', 2.5)
      .attr('fill', colors.foreground)
      .style('pointer-events', 'none');
  }

  // All-time-high marker: a hollow ring on the net-worth line at its peak bucket.
  if (points.length >= 2) {
    const peak = points.reduce((best, point) => (point.netWorth > best.netWorth ? point : best), points[0]!);
    g.append('circle')
      .attr('class', 'net-worth-peak')
      .attr('cx', bandCenter(peak))
      .attr('cy', yFor(peak.netWorth))
      .attr('r', 5)
      .attr('fill', 'none')
      .attr('stroke', colors.foreground)
      .attr('stroke-width', 2)
      .style('pointer-events', 'none');
  }

  // Hover crosshair + highlight dot on the net-worth line.
  const hoverLine = g
    .append('line')
    .attr('stroke', colors.text)
    .attr('stroke-width', 1)
    .attr('stroke-dasharray', '4,4')
    .attr('y1', 0)
    .attr('y2', innerHeight)
    .style('opacity', 0);

  const hoverDot = g
    .append('circle')
    .attr('r', 4)
    .attr('fill', colors.foreground)
    .attr('stroke', colors.card)
    .attr('stroke-width', 2)
    .style('opacity', 0);

  // One overlay owns every pointer event so hovering between thin bars still
  // snaps to the nearest bucket.
  g.append('rect')
    .attr('width', innerWidth)
    .attr('height', innerHeight)
    .attr('fill', 'transparent')
    .attr('cursor', 'crosshair')
    .on('mouseenter', () => {
      hoverLine.style('opacity', 0.5);
      hoverDot.style('opacity', 1);
    })
    .on('mousemove', (event: MouseEvent) => {
      const [mouseX] = d3.pointer(event);
      const index = Math.max(0, Math.min(points.length - 1, Math.floor(mouseX / xScale.step())));
      const point = points[index];
      if (!point) return;

      const cx = bandCenter(point);
      hoverLine.attr('x1', cx).attr('x2', cx);
      hoverDot.attr('cx', cx).attr('cy', yFor(point.netWorth));

      showTooltip({ event, point });
    })
    .on('mouseleave', () => {
      hideTooltip();
      hoverLine.style('opacity', 0);
      hoverDot.style('opacity', 0);
    });
}
