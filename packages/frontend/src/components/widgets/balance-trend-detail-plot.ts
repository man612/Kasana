import type { SpikePoint } from '@/composable/charts/use-spike-detection';
import * as d3 from 'd3';
import { startOfDay } from 'date-fns';

import { layoutBalanceTrendAxes } from './balance-trend-axis-layout';
import type { BalanceProjection } from './balance-trend-projection';
import { type ChartPoint, nearestBalanceTrendPointIndex } from './balance-trend-series';

export type BalanceTrendPlotPointer = {
  event: PointerEvent;
  /** Null is outside the plot; undefined means there is no point at the scale position. */
  resolvePoint: () => ChartPoint | null | undefined;
};

/**
 * Draw one expanded chart frame. Everything below the supplied SVG is owned
 * by this plot; the widget supplies the current frame and retains selection,
 * pointer arbitration, tooltip state, and the lifetime of scheduled frames.
 */
export function renderBalanceTrendDetailPlot({
  host,
  width,
  height,
  series: { points, projection: visibleProjection, spikes, fromDate, toDate, usesLoanBalance },
  labels: { locale, formatAxisValue, formatSpikeLabel, formatBaseCurrency },
  colors,
  gradientId,
  interaction: { restoreDate, inspectPointer, selectedSpikeDate, openSpikePanel, rebindSpikeAnchor },
}: {
  host: SVGSVGElement;
  width: number;
  height: number;
  series: {
    points: ChartPoint[];
    projection: BalanceProjection | null;
    spikes: readonly SpikePoint[];
    fromDate: Date;
    toDate: Date;
    usesLoanBalance: boolean;
  };
  labels: {
    locale: string;
    formatAxisValue: (value: number, step?: number) => string;
    formatSpikeLabel: (spike: SpikePoint) => string;
    formatBaseCurrency: (value: number) => string;
  };
  colors: { grid: string; text: string };
  gradientId: string;
  interaction: {
    restoreDate: number | null;
    inspectPointer: (input: BalanceTrendPlotPointer) => void;
    selectedSpikeDate?: number;
    openSpikePanel: (input: { marker: SVGCircleElement; spike: SpikePoint }) => void;
    rebindSpikeAnchor: (marker?: SVGCircleElement) => void;
  };
}) {
  const svg = d3.select(host);
  svg.selectAll('*').remove();

  const { isMobile, margin, innerWidth, innerHeight, xAxisTicks, xScale, yScale, yTickStep, yTickValues } =
    layoutBalanceTrendAxes({
      width,
      height,
      points,
      projectedPoints: visibleProjection?.points ?? [],
      fromDate,
      toDate,
      formatAxisValue,
    });
  const g = svg.append('g').attr('transform', `translate(${margin.left},${margin.top})`);
  const visibleSpikes = spikes.filter((point) => point.date >= +fromDate && point.date <= +toDate);

  // Grid lines - exactly 5 ticks
  g.append('g')
    .attr('class', 'grid')
    .call(
      d3
        .axisLeft(yScale)
        .tickValues(yTickValues)
        .tickSize(-innerWidth)
        .tickFormat(() => ''),
    )
    .call((grid) => {
      grid.select('.domain').remove();
      grid.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.4);
    });

  // Create gradient for area fill
  const defs = svg.append('defs');
  const gradient = defs
    .append('linearGradient')
    .attr('id', gradientId)
    .attr('x1', '0%')
    .attr('y1', '0%')
    .attr('x2', '0%')
    .attr('y2', '100%');

  gradient.append('stop').attr('offset', '0%').attr('stop-color', 'var(--primary)').attr('stop-opacity', 0.14);

  gradient.append('stop').attr('offset', '100%').attr('stop-color', 'var(--primary)').attr('stop-opacity', 0);

  // Area generator
  const area = d3
    .area<ChartPoint>()
    .x((d) => xScale(d.date))
    .y0(innerHeight)
    .y1((d) => yScale(d.value))
    .curve(d3.curveMonotoneX);

  // Line generator
  const line = d3
    .line<ChartPoint>()
    .x((d) => xScale(d.date))
    .y((d) => yScale(d.value))
    .curve(d3.curveMonotoneX);

  // A constant balance is a line, not a large filled rectangle. Avoid
  // implying volatility when the data has not actually moved.
  const hasMovement = points.some((point) => point.value !== points[0]?.value);
  if (hasMovement) {
    g.append('path').datum(points).attr('class', 'area').attr('fill', `url(#${gradientId})`).attr('d', area);
  }

  // Draw line
  g.append('path')
    .datum(points)
    .attr('class', 'line')
    .attr('fill', 'none')
    .attr('stroke', 'var(--primary)')
    .attr('stroke-width', 2.5)
    .attr('d', line);

  const latestRealPoint = points.at(-1);
  if (latestRealPoint) {
    g.append('circle')
      .attr('cx', xScale(latestRealPoint.date))
      .attr('cy', yScale(latestRealPoint.value))
      .attr('r', isMobile ? 4 : 5)
      .attr('fill', 'var(--primary)')
      .attr('stroke', 'var(--card)')
      .attr('stroke-width', 2)
      .attr('pointer-events', 'none');
  }

  // X axis with tick indicators
  g.append('g')
    .attr('class', 'x-axis')
    .attr('transform', `translate(0,${innerHeight})`)
    .call(
      d3
        .axisBottom(xScale)
        .tickValues(xAxisTicks)
        .tickSize(6)
        .tickFormat((d) => {
          const date = new Date(d as number);
          return date.toLocaleDateString(locale, { month: 'short', day: 'numeric' });
        }),
    )
    .call((axis) => {
      axis.select('.domain').attr('stroke', colors.grid).attr('stroke-opacity', 0.4);
      axis.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.4);
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', '11px').attr('dy', '1em');
    });

  // Y axis - exactly 5 ticks using same values as grid
  g.append('g')
    .attr('class', 'y-axis')
    .call(
      d3
        .axisLeft(yScale)
        .tickValues(yTickValues)
        .tickFormat((d) => formatAxisValue(d as number, yTickStep)),
    )
    .call((axis) => {
      axis.select('.domain').remove();
      axis.selectAll('.tick line').remove();
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', '11px').attr('dx', '-0.3em');
    });

  const hoverGuide = g.append('g').attr('pointer-events', 'none').attr('visibility', 'hidden');
  const hoverLine = hoverGuide
    .append('line')
    .attr('class', 'hover-line')
    .attr('stroke', 'var(--primary)')
    .attr('stroke-width', 1)
    .attr('stroke-dasharray', '4,4')
    .attr('stroke-opacity', 0.5)
    .attr('y1', 0)
    .attr('y2', innerHeight);
  const hoverDot = hoverGuide
    .append('circle')
    .attr('class', 'hover-dot')
    .attr('r', 5)
    .attr('fill', 'var(--primary)')
    .attr('stroke', 'var(--card)')
    .attr('stroke-width', 2);

  const clearHover = () => hoverGuide.attr('visibility', 'hidden');
  const showHover = (point: ChartPoint) => {
    const x = xScale(point.date);
    const y = yScale(point.value);
    hoverDot.attr('cx', x).attr('cy', y);
    hoverLine.attr('x1', x).attr('x2', x);
    hoverGuide.attr('visibility', 'visible');
    const matrix = g.node()?.getScreenCTM();
    return matrix ? new DOMPoint(x, y).matrixTransform(matrix) : null;
  };
  if (restoreDate !== null) {
    const point = points.find(({ date }) => date === restoreDate);
    if (point) showHover(point);
  }

  const plot = g.node()!;
  g.append('rect')
    .attr('class', 'overlay')
    .attr('width', innerWidth)
    .attr('height', innerHeight)
    .attr('fill', 'transparent')
    .attr('cursor', 'crosshair');

  g.on('pointermove pointerdown', (event: PointerEvent) => {
    inspectPointer({
      event,
      resolvePoint: () => {
        const [x, y] = d3.pointer(event, plot);
        if (x < 0 || x > innerWidth || y < 0 || y > innerHeight) return null;
        return points[nearestBalanceTrendPointIndex(points, xScale.invert(x))];
      },
    });
  });

  // Spike markers — appended after overlay so they sit on top in SVG z-order
  const markerRadius = isMobile ? 5 : 6;
  const hitAreaRadius = markerRadius + 12;
  const markers = g.append('g').attr('class', 'spike-markers');

  // Invisible hit areas (larger click target)
  const hitAreas = markers
    .selectAll<SVGCircleElement, SpikePoint>('.spike-hit-area')
    .data(visibleSpikes)
    .join('circle')
    .attr('class', 'spike-hit-area')
    .attr('cx', (d) => xScale(d.date))
    .attr('cy', (d) => yScale(d.value))
    .attr('r', hitAreaRadius)
    .attr('fill', 'transparent')
    .attr('cursor', 'pointer')
    .attr('tabindex', 0)
    .attr('role', 'button')
    .attr('aria-haspopup', 'dialog')
    .attr('aria-expanded', 'false')
    .attr('aria-label', formatSpikeLabel)
    .on('click', function (event: MouseEvent, spike) {
      event.stopPropagation();
      openSpikePanel({ marker: this, spike });
    })
    .on('keydown', function (event: KeyboardEvent, spike) {
      if (event.key !== 'Enter' && event.key !== ' ') return;
      event.preventDefault();
      openSpikePanel({ marker: this, spike });
    });
  rebindSpikeAnchor(hitAreas.filter((spike) => selectedSpikeDate === spike.date).node() ?? undefined);

  // Visible markers
  markers
    .selectAll('.spike-dot')
    .data(visibleSpikes)
    .join('circle')
    .attr('class', 'spike-dot')
    .attr('cx', (d) => xScale(d.date))
    .attr('cy', (d) => yScale(d.value))
    .attr('r', markerRadius)
    .attr('fill', (d) =>
      d.isPositive !== usesLoanBalance ? 'var(--color-app-income-color)' : 'var(--color-app-expense-color)',
    )
    .attr('stroke', 'var(--card)')
    .attr('stroke-width', 2)
    .attr('cursor', 'pointer')
    .attr('pointer-events', 'none')
    .style('filter', 'drop-shadow(0 0 3px rgba(0,0,0,0.3))');

  // Projected continuation: dashed step-line from the last real point, one hollow dot
  // per plan date, holding the final level to the period end.
  if (visibleProjection) {
    const projectionGroup = g.append('g').attr('class', 'projection');

    const todayTs = startOfDay(new Date()).getTime();
    const [domainStart, domainEnd] = xScale.domain() as [number, number];
    if (todayTs >= domainStart && todayTs < domainEnd) {
      projectionGroup
        .append('line')
        .attr('x1', xScale(todayTs))
        .attr('x2', xScale(todayTs))
        .attr('y1', 0)
        .attr('y2', innerHeight)
        .attr('stroke', colors.grid)
        .attr('stroke-opacity', 0.6)
        .attr('stroke-dasharray', '2,3');
    }

    const projectionLine = d3
      .line<{ date: number; value: number }>()
      .x((d) => xScale(d.date))
      .y((d) => yScale(d.value))
      .curve(d3.curveStepAfter);

    projectionGroup
      .append('path')
      .datum(visibleProjection.points)
      .attr('fill', 'none')
      .attr('stroke', 'var(--primary)')
      .attr('stroke-width', 1.5)
      .attr('stroke-opacity', 0.85)
      .attr('stroke-dasharray', '5,4')
      .attr('d', projectionLine);

    projectionGroup
      .selectAll('.projection-dot')
      .data(visibleProjection.steps)
      .join('circle')
      .attr('class', 'projection-dot')
      .attr('cx', (d) => xScale(d.date))
      .attr('cy', (d) => yScale(d.value))
      .attr('r', 3.5)
      .attr('fill', 'var(--card)')
      .attr('stroke', 'var(--primary)')
      .attr('stroke-width', 1.5)
      .append('title')
      .text((d) =>
        d.planLabels
          .map((plan) => {
            const amount =
              plan.refDelta > 0 ? `+${formatBaseCurrency(plan.refDelta)}` : formatBaseCurrency(plan.refDelta);
            return plan.note ? `${amount} · ${plan.note}` : amount;
          })
          .join('\n'),
      );
  }
  hoverGuide.raise();
  return { clearHover, showHover };
}
