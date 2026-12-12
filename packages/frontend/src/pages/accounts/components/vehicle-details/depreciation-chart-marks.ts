import * as d3 from 'd3';

import type { DepreciationPoint } from '../../utils/depreciation-math';

// Draw only the non-interactive marks. The chart host continues to own axes,
// interaction/reading, resize and the hover dot raised above the overlay.
export function drawDepreciationChartMarks({
  svg,
  g,
  data,
  xScale,
  yScale,
  innerWidth,
  innerHeight,
  valueMax,
  purchaseDate,
  todayDate,
  salvageFloor,
  override,
  formatSalvageLabel,
  colors,
}: {
  svg: d3.Selection<SVGSVGElement, unknown, null, undefined>;
  g: d3.Selection<SVGGElement, unknown, null, undefined>;
  data: DepreciationPoint[];
  xScale: d3.ScaleTime<number, number>;
  yScale: d3.ScaleLinear<number, number>;
  innerWidth: number;
  innerHeight: number;
  valueMax: number;
  purchaseDate: Date;
  todayDate: Date;
  salvageFloor: number;
  override?: { value: number; date: Date } | null;
  formatSalvageLabel: () => string;
  colors: { primary: string; card: string; text: string; appIncome: string };
}): void {
  // Salvage floor reference line
  if (salvageFloor > 0 && salvageFloor < valueMax) {
    g.append('line')
      .attr('x1', 0)
      .attr('x2', innerWidth)
      .attr('y1', yScale(salvageFloor))
      .attr('y2', yScale(salvageFloor))
      .attr('stroke', colors.text)
      .attr('stroke-opacity', 0.5)
      .attr('stroke-width', 1)
      .attr('stroke-dasharray', '4,4');

    g.append('text')
      .attr('x', innerWidth)
      .attr('y', yScale(salvageFloor) - 6)
      .attr('text-anchor', 'end')
      .attr('fill', colors.text)
      .attr('font-size', '10px')
      .text(formatSalvageLabel());
  }

  // Today reference line (vertical)
  if (todayDate >= xScale.domain()[0]! && todayDate <= xScale.domain()[1]!) {
    g.append('line')
      .attr('x1', xScale(todayDate))
      .attr('x2', xScale(todayDate))
      .attr('y1', 0)
      .attr('y2', innerHeight)
      .attr('stroke', colors.primary)
      .attr('stroke-opacity', 0.35)
      .attr('stroke-width', 1)
      .attr('stroke-dasharray', '3,3');
  }

  // Gradient fill defs
  const gradId = `dep-grad-${Math.floor(innerWidth)}`;
  const defs = svg.append('defs');
  const grad = defs
    .append('linearGradient')
    .attr('id', gradId)
    .attr('x1', '0')
    .attr('y1', '0')
    .attr('x2', '0')
    .attr('y2', '1');
  grad.append('stop').attr('offset', '0%').attr('stop-color', colors.primary).attr('stop-opacity', 0.32);
  grad.append('stop').attr('offset', '100%').attr('stop-color', colors.primary).attr('stop-opacity', 0);

  // Area under curve
  const areaGen = d3
    .area<DepreciationPoint>()
    .x((d) => xScale(d.date))
    .y0(yScale(0))
    .y1((d) => yScale(d.value))
    .curve(d3.curveMonotoneX);

  g.append('path').datum(data).attr('fill', `url(#${gradId})`).attr('d', areaGen);

  // Line
  const lineGen = d3
    .line<DepreciationPoint>()
    .x((d) => xScale(d.date))
    .y((d) => yScale(d.value))
    .curve(d3.curveMonotoneX);

  g.append('path')
    .datum(data)
    .attr('fill', 'none')
    .attr('stroke', colors.primary)
    .attr('stroke-width', 2.25)
    .attr('d', lineGen);

  // Purchase marker
  g.append('circle')
    .attr('cx', xScale(purchaseDate))
    .attr('cy', yScale(data[0]!.value))
    .attr('r', 4)
    .attr('fill', colors.text)
    .attr('fill-opacity', 0.55)
    .attr('stroke', colors.card)
    .attr('stroke-width', 1.5);

  // Override kink marker (rotated square) — placed at the override date/value
  // so the discontinuity in the curve is visually annotated.
  if (override) {
    const ox = xScale(override.date);
    const oy = yScale(override.value);
    g.append('rect')
      .attr('x', ox - 5)
      .attr('y', oy - 5)
      .attr('width', 10)
      .attr('height', 10)
      .attr('transform', `rotate(45, ${ox}, ${oy})`)
      .attr('fill', colors.appIncome)
      .attr('stroke', colors.card)
      .attr('stroke-width', 1.5);
  }

  // Today marker (find nearest point)
  const todayPoint = data.reduce(
    (prev, curr) =>
      Math.abs(curr.date.getTime() - todayDate.getTime()) < Math.abs(prev.date.getTime() - todayDate.getTime())
        ? curr
        : prev,
    data[0]!,
  );
  g.append('circle')
    .attr('cx', xScale(todayPoint.date))
    .attr('cy', yScale(todayPoint.value))
    .attr('r', 5)
    .attr('fill', colors.primary)
    .attr('stroke', colors.card)
    .attr('stroke-width', 2);
}
