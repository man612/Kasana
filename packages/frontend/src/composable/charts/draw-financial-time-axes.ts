import * as d3 from 'd3';

interface FinancialTimeAxesOptions<Datum, Parent extends d3.BaseType, ParentDatum> {
  g: d3.Selection<SVGGElement, Datum, Parent, ParentDatum>;
  xScale: d3.ScaleTime<number, number>;
  yScale: d3.ScaleLinear<number, number>;
  innerWidth: number;
  innerHeight: number;
  isMobile: boolean;
  formatAxisValue: (value: number) => string;
  colors: { grid: string; text: string };
  fontSize: string;
  /** Preserve the vehicle chart's existing grid class; loan charts have no class. */
  legacyVehicleGridClass?: boolean;
}

export function drawFinancialTimeAxes<Datum, Parent extends d3.BaseType, ParentDatum>({
  g,
  xScale,
  yScale,
  innerWidth,
  innerHeight,
  isMobile,
  formatAxisValue,
  colors,
  fontSize,
  legacyVehicleGridClass = false,
}: FinancialTimeAxesOptions<Datum, Parent, ParentDatum>): void {
  // Horizontal grid
  const gridGroup = g.append('g');
  if (legacyVehicleGridClass) gridGroup.attr('class', 'grid');
  gridGroup
    .call(
      d3
        .axisLeft(yScale)
        .ticks(isMobile ? 4 : 5)
        .tickSize(-innerWidth)
        .tickFormat(() => ''),
    )
    .call((grid) => {
      grid.select('.domain').remove();
      grid.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.45);
    });

  // Y axis
  g.append('g')
    .call(
      d3
        .axisLeft(yScale)
        .ticks(isMobile ? 4 : 5)
        .tickFormat((d) => formatAxisValue(d as number)),
    )
    .call((axis) => {
      axis.select('.domain').remove();
      axis.selectAll('.tick line').remove();
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
    });

  // X axis (years)
  const yearTicks = xScale.ticks(d3.timeYear.every(isMobile ? 2 : 1) ?? d3.timeYear);
  g.append('g')
    .attr('transform', `translate(0,${innerHeight})`)
    .call(
      d3
        .axisBottom(xScale)
        .tickValues(yearTicks)
        .tickFormat((d) => d3.timeFormat('%Y')(d as Date)),
    )
    .call((axis) => {
      axis.select('.domain').attr('stroke', colors.grid).attr('stroke-opacity', 0.5);
      axis.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.5);
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
    });
}
