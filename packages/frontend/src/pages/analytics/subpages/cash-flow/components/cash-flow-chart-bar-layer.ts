import type * as d3 from 'd3';

import type { CashFlowChartPoint } from './cash-flow-chart-series';
import type { ChartType } from './chart-type-switcher.vue';

type CashFlowBarColors = { text: string; income: string; expenses: string };

export interface CashFlowBarInteraction {
  handleMouseEnter: (event: MouseEvent, point: CashFlowChartPoint) => void;
  handleMouseMove: (event: MouseEvent) => void;
  handleMouseLeave: () => void;
  handleClick: (event: MouseEvent, point: CashFlowChartPoint) => void;
}

/** Owns the three rectangle layouts and their wiring to the plot owner's interactions. */
export function drawCashFlowBarLayer({
  g,
  points,
  type,
  highlightedKey,
  xScale,
  yScale,
  innerHeight,
  bandwidth,
  colors,
  interaction: { handleMouseEnter, handleMouseMove, handleMouseLeave, handleClick },
}: {
  g: d3.Selection<SVGGElement, unknown, null, undefined>;
  points: CashFlowChartPoint[];
  type: ChartType;
  highlightedKey: string | null;
  xScale: d3.ScaleBand<string>;
  yScale: d3.ScaleLinear<number, number>;
  innerHeight: number;
  bandwidth: number;
  colors: CashFlowBarColors;
  interaction: CashFlowBarInteraction;
}): void {
  const bindBarInteractions = <T extends d3.BaseType>(
    selection: d3.Selection<T, CashFlowChartPoint, d3.BaseType, unknown>,
  ) =>
    selection
      .on('mouseenter', handleMouseEnter)
      .on('mousemove', handleMouseMove)
      .on('mouseleave', handleMouseLeave)
      .on('click', handleClick)
      .attr('cursor', 'pointer')
      .attr('stroke', (d) => (`${d.periodStart}|${d.periodEnd}` === highlightedKey ? colors.text : 'none'))
      .attr('stroke-width', 1.5)
      .attr('stroke-dasharray', '3 2');

  const renderStackedBars = () => {
    // Expenses bars (bottom) - baseline spending
    g.selectAll('.bar-expenses')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar-expenses')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset)
      .attr('y', (d) => yScale(d.expenses))
      .attr('width', barWidth)
      .attr('height', (d) => innerHeight - yScale(d.expenses))
      .attr('fill', colors.expenses)
      .attr('rx', 4)
      .attr('ry', 4)
      .call(bindBarInteractions);

    // Income bars (on top)
    g.selectAll('.bar-income')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar-income')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset)
      .attr('y', (d) => yScale(d.expenses + d.income))
      .attr('width', barWidth)
      .attr('height', (d) => yScale(d.expenses) - yScale(d.expenses + d.income))
      .attr('fill', colors.income)
      .attr('rx', 4)
      .attr('ry', 4)
      .call(bindBarInteractions);
  };

  const renderMirroredBars = () => {
    const centerY = yScale(0);

    // Income bars (go UP from center)
    g.selectAll('.bar-income')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar-income')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset)
      .attr('y', (d) => yScale(d.income))
      .attr('width', barWidth)
      .attr('height', (d) => centerY - yScale(d.income))
      .attr('fill', colors.income)
      .attr('rx', 4)
      .attr('ry', 4)
      .call(bindBarInteractions);

    // Expenses bars (go DOWN from center)
    g.selectAll('.bar-expenses')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar-expenses')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset)
      .attr('y', centerY)
      .attr('width', barWidth)
      .attr('height', (d) => yScale(-d.expenses) - centerY)
      .attr('fill', colors.expenses)
      .attr('rx', 4)
      .attr('ry', 4)
      .call(bindBarInteractions);
  };

  const renderGroupedBars = () => {
    // Income bars (left side)
    g.selectAll('.bar-income')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar-income')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset)
      .attr('y', (d) => yScale(d.income))
      .attr('width', halfBarWidth)
      .attr('height', (d) => innerHeight - yScale(d.income))
      .attr('fill', colors.income)
      .attr('rx', 4)
      .attr('ry', 4)
      .call(bindBarInteractions);

    // Expenses bars (right side)
    g.selectAll('.bar-expenses')
      .data(points)
      .enter()
      .append('rect')
      .attr('class', 'bar-expenses')
      .attr('x', (d) => xScale(d.periodStart)! + barOffset + halfBarWidth + 4)
      .attr('y', (d) => yScale(d.expenses))
      .attr('width', halfBarWidth)
      .attr('height', (d) => innerHeight - yScale(d.expenses))
      .attr('fill', colors.expenses)
      .attr('rx', 4)
      .attr('ry', 4)
      .call(bindBarInteractions);
  };

  // Render bars based on chart type
  const MAX_BAR_WIDTH = 60;
  const barWidth = Math.min(bandwidth, MAX_BAR_WIDTH);
  const barOffset = (bandwidth - barWidth) / 2; // Center bars when narrower than bandwidth
  const halfBarWidth = barWidth / 2 - 2;

  if (type === 'stacked') {
    renderStackedBars();
  } else if (type === 'mirrored') {
    renderMirroredBars();
  } else {
    renderGroupedBars();
  }
}
