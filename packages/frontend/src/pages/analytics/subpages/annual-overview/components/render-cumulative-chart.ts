import {
  drawAnalyticsHorizontalGrid,
  drawAnalyticsNumericYAxis,
  drawAnalyticsZeroLine,
} from '@/composable/charts/draw-analytics-axes';
import type { CumulativeMonthData } from '@bt/shared/types';
import * as d3 from 'd3';

export interface CumulativeReadout {
  monthLabel: string;
  currentValue: number;
  previousValue: number;
}

interface CumulativeChartColors {
  grid: string;
  text: string;
  currentYear: string;
  previousYear: string;
  areaFill: string;
}

type ScreenPosition = { clientX: number; clientY: number };

const getMargins = ({ width }: { width: number }) => {
  const isMobile = width < 400;
  return {
    top: 20,
    right: isMobile ? 10 : 20,
    left: isMobile ? 50 : 70,
    bottom: 40,
  };
};

export function renderCumulativeChart({
  element,
  container,
  getColors,
  currentPeriodData,
  previousPeriodData,
  formatAxisValue,
  describeReadout,
  isTooltipVisible,
  showTooltip,
  moveTooltip,
  hideTooltip,
}: {
  element: SVGSVGElement;
  container: HTMLDivElement;
  getColors: () => CumulativeChartColors;
  currentPeriodData: CumulativeMonthData[];
  previousPeriodData: CumulativeMonthData[];
  formatAxisValue: (value: number) => string;
  describeReadout: (readout: CumulativeReadout) => string;
  isTooltipVisible: () => boolean;
  showTooltip: (position: ScreenPosition, readout: CumulativeReadout) => void;
  moveTooltip: (position: MouseEvent) => void;
  hideTooltip: () => void;
}) {
  const active = document.activeElement;
  const focusedMonth = element.contains(active) ? active?.getAttribute('data-cumulative-month') : null;
  const wasVisible = isTooltipVisible();
  hideTooltip();

  const colors = getColors();
  const svg = d3.select(element);
  svg.selectAll('*').remove();

  const { clientWidth: width, clientHeight: height } = container;
  const isMobile = width < 400;
  const margin = getMargins({ width });
  const innerWidth = width - margin.left - margin.right;
  const innerHeight = height - margin.top - margin.bottom;

  const g = svg.append('g').attr('transform', `translate(${margin.left},${margin.top})`);

  // Get unique months from data and their labels
  const monthsInPeriod = new Map<number, string>();
  for (const d of currentPeriodData) {
    monthsInPeriod.set(d.month, d.monthLabel);
  }
  for (const d of previousPeriodData) {
    if (!monthsInPeriod.has(d.month)) {
      monthsInPeriod.set(d.month, d.monthLabel);
    }
  }

  // Sort months and get the range
  const sortedMonths = Array.from(monthsInPeriod.keys()).sort((a, b) => a - b);
  const minMonth = sortedMonths[0] || 1;
  const maxMonth = sortedMonths[sortedMonths.length - 1] || 1;
  const monthCount = maxMonth - minMonth + 1;

  // X scale - dynamic based on data
  const xScale = d3.scaleLinear().domain([minMonth, maxMonth]).range([0, innerWidth]);

  // Y scale - find max across both years
  const allValues = [...currentPeriodData.map((d) => d.value), ...previousPeriodData.map((d) => d.value)];
  const maxValue = d3.max(allValues) || 0;
  const minValue = d3.min(allValues) || 0;
  const yScale = d3
    .scaleLinear()
    .domain([Math.min(0, minValue), maxValue])
    .nice()
    .range([innerHeight, 0]);

  // Grid lines
  drawAnalyticsHorizontalGrid({ g, yScale, innerWidth, gridColor: colors.grid });

  const maxTicks = Math.max(2, Math.floor(innerWidth / 48));

  // X axis
  const fontSize = isMobile ? '10px' : '12px';
  g.append('g')
    .attr('class', 'x-axis')
    .attr('transform', `translate(0,${innerHeight})`)
    .call(
      d3
        .axisBottom(xScale)
        .tickValues(sortedMonths.filter((_, index) => index % Math.ceil(sortedMonths.length / maxTicks) === 0))
        .tickFormat((d) => monthsInPeriod.get(d as number) || ''),
    )
    .call((axis) => {
      axis.select('.domain').attr('stroke', colors.grid);
      axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
      axis.selectAll('.tick line').attr('stroke', colors.grid);
    });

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

  // Zero line if we have negative values
  if (minValue < 0) {
    drawAnalyticsZeroLine({
      g,
      innerWidth,
      zeroY: yScale(0),
      gridColor: colors.grid,
      className: 'zero-line',
    });
  }

  // Area fill for current year
  if (currentPeriodData.length > 0) {
    const area = d3
      .area<CumulativeMonthData>()
      .x((d) => xScale(d.month))
      .y0(yScale(0))
      .y1((d) => yScale(d.value))
      .curve(d3.curveMonotoneX);

    g.append('path')
      .datum(currentPeriodData)
      .attr('class', 'area-current')
      .attr('fill', colors.areaFill)
      .attr('d', area);
  }

  // Create line generator once for both lines
  const lineGenerator = d3
    .line<CumulativeMonthData>()
    .x((d) => xScale(d.month))
    .y((d) => yScale(d.value))
    .curve(d3.curveMonotoneX);

  // Previous year line (dashed)
  if (previousPeriodData.length > 0) {
    g.append('path')
      .datum(previousPeriodData)
      .attr('class', 'line-previous')
      .attr('fill', 'none')
      .attr('stroke', colors.previousYear)
      .attr('stroke-width', 2)
      .attr('stroke-dasharray', '6,4')
      .attr('d', lineGenerator);
  }

  // Current year line (solid)
  if (currentPeriodData.length > 0) {
    g.append('path')
      .datum(currentPeriodData)
      .attr('class', 'line-current')
      .attr('fill', 'none')
      .attr('stroke', colors.currentYear)
      .attr('stroke-width', 2.5)
      .attr('d', lineGenerator);

    // Dots for current year
    g.selectAll('.dot-current')
      .data(currentPeriodData)
      .enter()
      .append('circle')
      .attr('class', 'dot-current')
      .attr('cx', (d) => xScale(d.month))
      .attr('cy', (d) => yScale(d.value))
      .attr('r', 4)
      .attr('fill', colors.currentYear)
      .style('pointer-events', 'none'); // Let hover areas handle mouse events
  }

  // Hover overlay dots for previous year (hollow circles)
  if (previousPeriodData.length > 0) {
    g.selectAll('.dot-previous')
      .data(previousPeriodData)
      .enter()
      .append('circle')
      .attr('class', 'dot-previous')
      .attr('cx', (d) => xScale(d.month))
      .attr('cy', (d) => yScale(d.value))
      .attr('r', 4)
      .attr('fill', 'var(--card)')
      .attr('stroke', colors.previousYear)
      .attr('stroke-width', 2)
      .style('pointer-events', 'none'); // Let hover areas handle mouse events
  }

  // Create invisible hover areas for each month - spanning full height
  // Combine data from both years to get all unique months
  const allMonthsData = new Map<number, { current?: CumulativeMonthData; previous?: CumulativeMonthData }>();

  for (const d of currentPeriodData) {
    allMonthsData.set(d.month, { current: d });
  }
  for (const d of previousPeriodData) {
    const existing = allMonthsData.get(d.month) || {};
    allMonthsData.set(d.month, { ...existing, previous: d });
  }

  // Calculate width for each month bar (spanning from month - 0.5 to month + 0.5)
  // Use dynamic month count for proper spacing
  const monthWidth = monthCount > 1 ? innerWidth / (monthCount - 1) : innerWidth;

  // Both pointer and keyboard read the same paired values. These are read-only
  // data points, not period-selection buttons.
  const getReadout = ([month, data]: [number, { current?: CumulativeMonthData; previous?: CumulativeMonthData }]) => ({
    monthLabel: data.current?.monthLabel || data.previous?.monthLabel || monthsInPeriod.get(month) || '',
    currentValue: data.current?.value || 0,
    previousValue: data.previous?.value || 0,
  });
  const showReadout = (
    position: { clientX: number; clientY: number },
    entry: [number, { current?: CumulativeMonthData; previous?: CumulativeMonthData }],
  ) => {
    showTooltip(position, getReadout(entry));
  };

  g.selectAll('.hover-area')
    .data(Array.from(allMonthsData.entries()).sort(([a], [b]) => a - b))
    .enter()
    .append('rect')
    .attr('class', 'hover-area')
    .attr('x', ([month]) => xScale(month) - monthWidth / 2)
    .attr('y', 0)
    .attr('width', monthWidth)
    .attr('height', innerHeight)
    .attr('fill', 'transparent')
    .attr('cursor', 'crosshair')
    .attr('tabindex', 0)
    .attr('role', 'img')
    .attr('data-cumulative-month', (entry) => JSON.stringify([entry[0], getReadout(entry).monthLabel]))
    .attr('aria-label', (entry) => describeReadout(getReadout(entry)))
    .on('mouseenter', (event: MouseEvent, entry) => showReadout(event, entry))
    .on('mousemove', moveTooltip)
    .on('mouseleave', hideTooltip)
    .on('focus', function (_event: FocusEvent, entry) {
      const rect = this.getBoundingClientRect();
      showReadout({ clientX: rect.left + rect.width / 2, clientY: rect.top + rect.height / 2 }, entry);
    })
    .on('blur', hideTooltip)
    .on('keydown', (event: KeyboardEvent) => {
      if (event.key === 'Escape' && isTooltipVisible()) {
        event.preventDefault();
        event.stopPropagation();
        hideTooltip();
      }
    });

  if (focusedMonth && document.activeElement === document.body) {
    const replacement = Array.from(element.querySelectorAll<SVGElement>('[data-cumulative-month]')).find(
      (node) => node.getAttribute('data-cumulative-month') === focusedMonth,
    );
    (replacement ?? element).focus({ preventScroll: true });
    if (!wasVisible) hideTooltip();
  }
}
