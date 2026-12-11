import { extent, scaleLinear } from 'd3';

import { generateDateSteps } from './balance-trend-chart-range';

type ValuePoint = { value: number };

export function layoutBalanceTrendAxes({
  width,
  height,
  points,
  projectedPoints,
  fromDate,
  toDate,
  formatAxisValue,
}: {
  width: number;
  height: number;
  points: readonly ValuePoint[];
  projectedPoints: readonly ValuePoint[];
  fromDate: Date;
  toDate: Date;
  formatAxisValue: (value: number, step?: number) => string;
}) {
  const isMobile = width < 500;

  // Projected values must count for both the left label margin and the scale domain.
  const values = [...points.map(({ value }) => value), ...projectedPoints.map(({ value }) => value)];
  const [min = 0, max = 0] = extent(values);
  const approxTickStep = Math.max(1, (max - min) / 4 || 500);
  const longestLabel = Math.max(
    6,
    ...[min, min + approxTickStep, max].map((value) => formatAxisValue(value, approxTickStep).length),
  );
  const margin = {
    top: 10,
    right: isMobile ? 46 : 40,
    bottom: 35,
    left: Math.min(Math.max(isMobile ? 56 : 64, Math.ceil(longestLabel * 6.5 + 16)), width * 0.4),
  };
  const innerWidth = width - margin.left - margin.right;
  const innerHeight = height - margin.top - margin.bottom;

  const pixelsPerTick = isMobile ? 80 : 120;
  const ticksAmount = Math.min(7, Math.max(2, Math.round(innerWidth / pixelsPerTick)));
  const xAxisTicks = generateDateSteps({ datesToShow: ticksAmount, fromDate, toDate });
  const xScale = scaleLinear()
    .domain([xAxisTicks[0]!, xAxisTicks[xAxisTicks.length - 1]!])
    .range([0, innerWidth]);

  const yPadding = (max - min) * 0.1 || 1000;
  const yScale = scaleLinear()
    .domain([min - yPadding, max + yPadding])
    .nice(5)
    .range([innerHeight, 0]);
  const yDomain = yScale.domain();
  const yTickCount = 5;
  const yTickStep = (yDomain[1]! - yDomain[0]!) / (yTickCount - 1);
  const yTickValues = Array.from({ length: yTickCount }, (_, i) => yDomain[0]! + i * yTickStep);

  return { isMobile, margin, innerWidth, innerHeight, xAxisTicks, xScale, yScale, yTickStep, yTickValues };
}
