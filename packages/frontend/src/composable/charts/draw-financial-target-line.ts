import type * as d3 from 'd3';

/** Paint only: callers own the target value, scale, label and layer order. */
export function drawFinancialTargetLine<Datum, Parent extends d3.BaseType, ParentDatum>({
  g,
  innerWidth,
  targetY,
  strokeColor,
}: {
  g: d3.Selection<SVGGElement, Datum, Parent, ParentDatum>;
  innerWidth: number;
  targetY: number;
  strokeColor: string;
}): void {
  g.append('line')
    .attr('x1', 0)
    .attr('x2', innerWidth)
    .attr('y1', targetY)
    .attr('y2', targetY)
    .attr('stroke', strokeColor)
    .attr('stroke-width', 1.5)
    .attr('stroke-dasharray', '5 4');
}
