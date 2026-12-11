// @vitest-environment jsdom
import * as d3 from 'd3';
import { describe, expect, it } from 'vitest';

import {
  drawAnalyticsHorizontalGrid,
  drawAnalyticsNumericYAxis,
  drawAnalyticsZeroLine,
  styleAnalyticsBandAxis,
  styleAnalyticsGrid,
} from './draw-analytics-axes';

// The chart owns layer placement, class names and whether a zero baseline is
// present. Exercise the different existing orders without mounting tooltips.
type Layer = 'grid' | 'vertical' | 'x' | 'y' | 'zero' | 'series';
interface AxisCase {
  name: string;
  layers: Layer[];
  namedAxes: boolean;
  band: boolean;
  zeroClass?: 'zero-line';
  pointerEvents?: 'none';
  domain: [number, number];
  isMobile: boolean;
  rotate: boolean;
  sparseTicks?: boolean;
}

const cases: AxisCase[] = [
  {
    name: 'cumulative signed',
    layers: ['grid', 'x', 'y', 'zero', 'series'],
    namedAxes: true,
    band: false,
    zeroClass: 'zero-line',
    domain: [-20, 60],
    isMobile: false,
    rotate: false,
  },
  {
    name: 'cumulative positive',
    layers: ['grid', 'x', 'y', 'series'],
    namedAxes: true,
    band: false,
    domain: [0, 60],
    isMobile: true,
    rotate: false,
  },
  {
    name: 'monthly signed sparse ticks',
    layers: ['grid', 'zero', 'x', 'y', 'series'],
    namedAxes: true,
    band: true,
    domain: [-20, 60],
    isMobile: true,
    rotate: true,
    sparseTicks: true,
  },
  {
    name: 'monthly positive sparse ticks',
    layers: ['grid', 'x', 'y', 'series'],
    namedAxes: true,
    band: true,
    domain: [0, 60],
    isMobile: false,
    rotate: false,
    sparseTicks: true,
  },
  {
    name: 'cash-flow mirrored',
    layers: ['grid', 'x', 'zero', 'y', 'series'],
    namedAxes: true,
    band: true,
    zeroClass: 'zero-line',
    domain: [-60, 20],
    isMobile: true,
    rotate: true,
  },
  {
    name: 'cash-flow grouped',
    layers: ['grid', 'x', 'y', 'series'],
    namedAxes: true,
    band: true,
    domain: [-20, 60],
    isMobile: false,
    rotate: false,
  },
  {
    name: 'projection vertical grid',
    layers: ['grid', 'vertical', 'x', 'y', 'series'],
    namedAxes: true,
    band: false,
    domain: [0, 60],
    isMobile: false,
    rotate: false,
  },
  {
    name: 'contributions zero',
    layers: ['grid', 'x', 'y', 'zero', 'series'],
    namedAxes: true,
    band: true,
    zeroClass: 'zero-line',
    pointerEvents: 'none',
    domain: [0, 1],
    isMobile: true,
    rotate: true,
  },
  {
    name: 'breakdown signed',
    layers: ['grid', 'x', 'y', 'zero', 'series'],
    namedAxes: false,
    band: true,
    zeroClass: 'zero-line',
    pointerEvents: 'none',
    domain: [-20, 60],
    isMobile: false,
    rotate: false,
  },
  {
    name: 'drivers negative',
    layers: ['grid', 'zero', 'series', 'x', 'y'],
    namedAxes: false,
    band: false,
    zeroClass: 'zero-line',
    domain: [-60, 0],
    isMobile: true,
    rotate: false,
  },
];

const colors = { grid: '#123456', text: '#654321' };
const formatAxisValue = (value: number) => `IDR ${value}`;

// Independent inline baseline from the old renderers. Compare actual SVG,
// including default D3 attributes, not mocked chain calls or screenshots.
function render({ testCase, legacy }: { testCase: AxisCase; legacy: boolean }) {
  const { domain, isMobile, rotate, namedAxes, band, layers, zeroClass, pointerEvents, sparseTicks } = testCase;
  const innerWidth = isMobile ? 240 : 480;
  const innerHeight = 180;
  const fontSize = isMobile ? '10px' : '12px';
  const yScale = d3.scaleLinear().domain(domain).nice().range([innerHeight, 0]);
  const linear = d3.scaleLinear().domain([0, 3]).range([0, innerWidth]);
  const periods = ['Jan', 'Feb', 'Mar', 'Apr'];
  const xBand = d3.scaleBand().domain(periods).range([0, innerWidth]).padding(0.3);
  const svg = d3.create('svg').attr('tabindex', -1);
  const g = svg.append('g').attr('transform', 'translate(52,16)');

  for (const layer of layers) {
    if (layer === 'grid') {
      if (legacy) {
        g.append('g')
          .attr('class', 'grid')
          .call(
            d3
              .axisLeft(yScale)
              .tickSize(-innerWidth)
              .tickFormat(() => ''),
          )
          .call((grid) => {
            grid.select('.domain').remove();
            grid.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.5);
          });
      } else {
        drawAnalyticsHorizontalGrid({ g, yScale, innerWidth, gridColor: colors.grid });
      }
    } else if (layer === 'vertical') {
      g.append('g')
        .attr('class', 'grid-vertical')
        .attr('transform', `translate(0,${innerHeight})`)
        .call(
          d3
            .axisBottom(linear)
            .tickValues([0, 1, 3])
            .tickSize(-innerHeight)
            .tickFormat(() => ''),
        )
        .call((grid) => {
          if (legacy) {
            grid.select('.domain').remove();
            grid.selectAll('.tick line').attr('stroke', colors.grid).attr('stroke-opacity', 0.5);
          } else styleAnalyticsGrid(grid, colors.grid);
        });
    } else if (layer === 'x') {
      const axis = g.append('g');
      if (namedAxes) axis.attr('class', 'x-axis');
      axis.attr('transform', `translate(0,${innerHeight})`);
      if (band) {
        const generator = d3.axisBottom(xBand).tickFormat((d) => d);
        if (sparseTicks) generator.tickValues(['Jan', 'Mar']);
        axis.call(generator);
        if (legacy) {
          axis.select('.domain').attr('stroke', colors.grid);
          axis
            .selectAll('.tick text')
            .attr('fill', colors.text)
            .attr('font-size', fontSize)
            .attr('transform', `rotate(${rotate ? -45 : 0})`)
            .attr('text-anchor', rotate ? 'end' : 'middle')
            .attr('dx', rotate ? '-0.5em' : '0')
            .attr('dy', rotate ? '0.5em' : '0.7em');
          axis.selectAll('.tick line').attr('stroke', colors.grid);
        } else styleAnalyticsBandAxis(axis, { colors, fontSize, shouldRotateLabels: rotate });
      } else {
        // Linear X axes deliberately remain caller-owned.
        axis.call(
          d3
            .axisBottom(linear)
            .tickValues([0, 1, 3])
            .tickFormat((d) => `${d}yr`),
        );
        axis.select('.domain').attr('stroke', colors.grid);
        axis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
        axis.selectAll('.tick line').attr('stroke', colors.grid);
      }
    } else if (layer === 'y') {
      if (legacy) {
        const axis = g.append('g');
        if (namedAxes) axis.attr('class', 'y-axis');
        axis
          .call(
            d3
              .axisLeft(yScale)
              .ticks(isMobile ? 5 : 6)
              .tickFormat((d) => formatAxisValue(d as number)),
          )
          .call((yAxis) => {
            yAxis.select('.domain').attr('stroke', colors.grid);
            yAxis.selectAll('.tick text').attr('fill', colors.text).attr('font-size', fontSize);
            yAxis.selectAll('.tick line').attr('stroke', colors.grid);
          });
      } else {
        drawAnalyticsNumericYAxis({
          g,
          yScale,
          isMobile,
          formatAxisValue,
          colors,
          fontSize,
          ...(namedAxes ? { className: 'y-axis' } : {}),
        });
      }
    } else if (layer === 'zero') {
      if (legacy) {
        const line = g.append('line');
        if (zeroClass) line.attr('class', zeroClass);
        line
          .attr('x1', 0)
          .attr('x2', innerWidth)
          .attr('y1', yScale(0))
          .attr('y2', yScale(0))
          .attr('stroke', colors.grid)
          .attr('stroke-width', 1);
        if (pointerEvents) line.style('pointer-events', pointerEvents);
      } else {
        drawAnalyticsZeroLine({
          g,
          innerWidth,
          zeroY: yScale(0),
          gridColor: colors.grid,
          ...(zeroClass ? { className: zeroClass } : {}),
          ...(pointerEvents ? { pointerEvents } : {}),
        });
      }
    } else {
      // A sentinel for chart-owned data marks and accessibility attributes.
      g.append('rect').attr('role', 'img').attr('tabindex', 0).attr('aria-label', 'Synthetic period');
    }
  }
  return { svg: svg.node()!, groups: Array.from(g.node()!.children), yScale, innerWidth, innerHeight, fontSize };
}

describe('analytics axis decorations', () => {
  it.each(cases)('preserves $name SVG attributes and layer order', (testCase) => {
    const original = render({ testCase, legacy: true });
    const actual = render({ testCase, legacy: false });
    expect(actual.svg.outerHTML).toBe(original.svg.outerHTML);
    const { layers, namedAxes, isMobile, band, rotate, sparseTicks, zeroClass, pointerEvents } = testCase;
    const { groups, yScale, innerWidth, innerHeight, fontSize } = actual;
    expect(groups.map((node) => node.localName)).toEqual(
      layers.map((layer) => (layer === 'zero' ? 'line' : layer === 'series' ? 'rect' : 'g')),
    );
    const grid = groups[layers.indexOf('grid')]!;
    const y = groups[layers.indexOf('y')]!;
    const x = groups[layers.indexOf('x')]!;
    const offset = window.devicePixelRatio > 1 ? 0 : 0.5;
    const tickTransforms = (axis: Element) =>
      Array.from(axis.querySelectorAll('.tick'), (tick) => tick.getAttribute('transform'));
    expect(grid.getAttribute('class')).toBe('grid');
    expect(grid.querySelector('.domain')).toBeNull();
    expect(tickTransforms(grid)).toEqual(yScale.ticks().map((value) => `translate(0,${yScale(value) + offset})`));
    for (const line of grid.querySelectorAll('.tick line')) {
      expect(line.getAttribute('x2')).toBe(String(innerWidth));
      expect(line.getAttribute('stroke')).toBe(colors.grid);
      expect(line.getAttribute('stroke-opacity')).toBe('0.5');
    }
    expect(y.getAttribute('class')).toBe(namedAxes ? 'y-axis' : null);
    expect(y.querySelector('.domain')?.getAttribute('stroke')).toBe(colors.grid);
    expect(tickTransforms(y)).toEqual(
      yScale.ticks(isMobile ? 5 : 6).map((value) => `translate(0,${yScale(value) + offset})`),
    );
    expect(Array.from(y.querySelectorAll('.tick text'), (label) => label.textContent)).toEqual(
      yScale.ticks(isMobile ? 5 : 6).map(formatAxisValue),
    );
    expect(y.querySelectorAll('.tick line')).toHaveLength(yScale.ticks(isMobile ? 5 : 6).length);
    expect(x.getAttribute('class')).toBe(namedAxes ? 'x-axis' : null);
    expect(x.getAttribute('transform')).toBe(`translate(0,${innerHeight})`);
    if (band) {
      const labels = Array.from(x.querySelectorAll('.tick text'));
      expect(labels.map((label) => label.textContent)).toEqual(
        sparseTicks ? ['Jan', 'Mar'] : ['Jan', 'Feb', 'Mar', 'Apr'],
      );
      for (const label of labels) {
        expect(label.getAttribute('transform')).toBe(`rotate(${rotate ? -45 : 0})`);
        expect(label.getAttribute('text-anchor')).toBe(rotate ? 'end' : 'middle');
        expect(label.getAttribute('dx')).toBe(rotate ? '-0.5em' : '0');
        expect(label.getAttribute('dy')).toBe(rotate ? '0.5em' : '0.7em');
        expect(label.getAttribute('fill')).toBe(colors.text);
        expect(label.getAttribute('font-size')).toBe(fontSize);
      }
    }
    if (layers.includes('vertical')) {
      const vertical = groups[layers.indexOf('vertical')]!;
      expect(vertical.getAttribute('class')).toBe('grid-vertical');
      expect(vertical.querySelector('.domain')).toBeNull();
      expect(vertical.querySelectorAll('.tick line')).toHaveLength(3);
      for (const line of vertical.querySelectorAll('.tick line')) {
        expect(line.getAttribute('y2')).toBe(String(-innerHeight));
        expect(line.getAttribute('stroke-opacity')).toBe('0.5');
      }
    }
    const zero = groups[layers.indexOf('zero')];
    if (zero) {
      expect(zero.getAttribute('class')).toBe(zeroClass ?? null);
      expect(zero.getAttribute('y1')).toBe(String(yScale(0)));
      expect(zero.getAttribute('y2')).toBe(String(yScale(0)));
      expect(zero.getAttribute('x2')).toBe(String(innerWidth));
      expect(zero.getAttribute('stroke-width')).toBe('1');
      expect((zero as SVGElement).style.pointerEvents).toBe(pointerEvents ?? '');
    } else expect(actual.svg.querySelector('.zero-line')).toBeNull();
    expect(actual.svg.getAttribute('tabindex')).toBe('-1');
    expect(actual.svg.querySelector('[role="img"]')?.getAttribute('aria-label')).toBe('Synthetic period');
    expect(actual.svg.querySelectorAll('[aria-label]')).toHaveLength(1);
    expect(yScale.domain()).toEqual(original.yScale.domain());
    expect(yScale.range()).toEqual(original.yScale.range());
  });
});
