import * as d3 from 'd3';

type ChartGroup<Datum, Parent extends d3.BaseType, ParentDatum> = d3.Selection<SVGGElement, Datum, Parent, ParentDatum>;

type AxisColors = { grid: string; text: string };

/** Paint only; the caller owns the grid's axis, ticks and placement. */
export function styleAnalyticsGrid<Datum, Parent extends d3.BaseType, ParentDatum>(
  grid: ChartGroup<Datum, Parent, ParentDatum>,
  gridColor: string,
): void {
  grid.select('.domain').remove();
  grid.selectAll('.tick line').attr('stroke', gridColor).attr('stroke-opacity', 0.5);
}

export function drawAnalyticsHorizontalGrid<Datum, Parent extends d3.BaseType, ParentDatum>({
  g,
  yScale,
  innerWidth,
  gridColor,
}: {
  g: ChartGroup<Datum, Parent, ParentDatum>;
  yScale: d3.ScaleLinear<number, number>;
  innerWidth: number;
  gridColor: string;
}): void {
  g.append('g')
    .attr('class', 'grid')
    .call(
      d3
        .axisLeft(yScale)
        .tickSize(-innerWidth)
        .tickFormat(() => ''),
    )
    .call((grid) => styleAnalyticsGrid(grid, gridColor));
}

/** Analytics retains the domain and tick marks, unlike the financial time axes. */
export function drawAnalyticsNumericYAxis<Datum, Parent extends d3.BaseType, ParentDatum>({
  g,
  yScale,
  isMobile,
  formatAxisValue,
  colors,
  fontSize,
  className,
}: {
  g: ChartGroup<Datum, Parent, ParentDatum>;
  yScale: d3.ScaleLinear<number, number>;
  isMobile: boolean;
  formatAxisValue: (value: number) => string;
  colors: AxisColors;
  fontSize: string;
  className?: 'y-axis';
}): void {
  const axisGroup = g.append('g');
  if (className) axisGroup.attr('class', className);
  axisGroup
    .call(
      d3
        .axisLeft(yScale)
        .ticks(isMobile ? 5 : 6)
        .tickFormat((d) => formatAxisValue(d as number)),
    )
    .call((axis) => {
      axis.select('.domain').attr('stroke', colors.grid);
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
      axis.selectAll('.tick line').attr('stroke', colors.grid);
    });
}

/** Do not decide when or where to draw the baseline, or change its hit testing. */
export function drawAnalyticsZeroLine<Datum, Parent extends d3.BaseType, ParentDatum>({
  g,
  innerWidth,
  zeroY,
  gridColor,
  className,
  pointerEvents,
}: {
  g: ChartGroup<Datum, Parent, ParentDatum>;
  innerWidth: number;
  zeroY: number;
  gridColor: string;
  className?: 'zero-line';
  pointerEvents?: 'none';
}): void {
  const line = g.append('line');
  if (className) line.attr('class', className);
  line
    .attr('x1', 0)
    .attr('x2', innerWidth)
    .attr('y1', zeroY)
    .attr('y2', zeroY)
    .attr('stroke', gridColor)
    .attr('stroke-width', 1);
  if (pointerEvents) line.style('pointer-events', pointerEvents);
}

/** Band-axis tick selection, format and rotation threshold remain caller-owned. */
export function styleAnalyticsBandAxis<Datum, Parent extends d3.BaseType, ParentDatum>(
  axis: ChartGroup<Datum, Parent, ParentDatum>,
  { colors, fontSize, shouldRotateLabels }: { colors: AxisColors; fontSize: string; shouldRotateLabels: boolean },
): void {
  const labelRotation = shouldRotateLabels ? -45 : 0;
  axis.select('.domain').attr('stroke', colors.grid);
  axis
    .selectAll('.tick text')
    .attr('fill', colors.text)
    .attr('font-size', fontSize)
    .attr('transform', `rotate(${labelRotation})`)
    .attr('text-anchor', shouldRotateLabels ? 'end' : 'middle')
    .attr('dx', shouldRotateLabels ? '-0.5em' : '0')
    .attr('dy', shouldRotateLabels ? '0.5em' : '0.7em');
  axis.selectAll('.tick line').attr('stroke', colors.grid);
}
