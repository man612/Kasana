// @vitest-environment jsdom
import * as d3 from 'd3';
import { describe, expect, it } from 'vitest';

import { drawFinancialTimeAxes } from './draw-financial-time-axes';

const cases = [
  { isMobile: false, legacyVehicleGridClass: false },
  { isMobile: false, legacyVehicleGridClass: true },
  { isMobile: true, legacyVehicleGridClass: false },
  { isMobile: true, legacyVehicleGridClass: true },
];

describe('drawFinancialTimeAxes', () => {
  it.each(cases)('preserves axis output (mobile=$isMobile, vehicle grid=$legacyVehicleGridClass)', (testCase) => {
    const { isMobile, legacyVehicleGridClass } = testCase;
    const innerWidth = isMobile ? 250 : 520;
    const innerHeight = isMobile ? 180 : 260;
    const fontSize = isMobile ? '10px' : '11px';
    const colors = { grid: '#123456', text: '#654321' };
    const formatAxisValue = (value: number) => `USD ${value}`;
    // Local calendar dates match scaleTime/timeYear; do not snapshot UTC offsets.
    const xDomain = [new Date(2020, 0, 1), new Date(2024, 0, 1)];
    const xScale = d3.scaleTime().domain(xDomain).range([0, innerWidth]);
    const yScale = d3.scaleLinear().domain([0, 60]).range([innerHeight, 0]);
    const svg = d3.create('svg');
    const g = svg.append('g').attr('transform', 'translate(52,16)');

    drawFinancialTimeAxes({
      g,
      xScale,
      yScale,
      innerWidth,
      innerHeight,
      isMobile,
      formatAxisValue,
      colors,
      fontSize,
      ...(legacyVehicleGridClass ? { legacyVehicleGridClass: true } : {}),
    });

    const groups = Array.from(g.node()!.children);
    expect(groups.map((element) => element.localName)).toEqual(['g', 'g', 'g']);
    const grid = groups[0]!;
    const yAxis = groups[1]!;
    const xAxis = groups[2]!;
    expect(grid.getAttribute('class')).toBe(legacyVehicleGridClass ? 'grid' : null);
    expect(yAxis.getAttribute('class')).toBeNull();
    expect(xAxis.getAttribute('class')).toBeNull();
    expect(g.attr('transform')).toBe('translate(52,16)');
    expect(xAxis.getAttribute('transform')).toBe(`translate(0,${innerHeight})`);
    expect(grid.querySelector('.domain')).toBeNull();
    expect(yAxis.querySelector('.domain')).toBeNull();
    expect(yAxis.querySelectorAll('.tick line')).toHaveLength(0);

    const expectedY = isMobile ? [0, 20, 40, 60] : [0, 10, 20, 30, 40, 50, 60];
    const expectedYears = isMobile ? ['2020', '2022', '2024'] : ['2020', '2021', '2022', '2023', '2024'];
    const gridLines = Array.from(grid.querySelectorAll('.tick line'));
    const gridLabels = Array.from(grid.querySelectorAll('.tick text'));
    const yLabels = Array.from(yAxis.querySelectorAll('.tick text'));
    const xLabels = Array.from(xAxis.querySelectorAll('.tick text'));
    const xLines = Array.from(xAxis.querySelectorAll('.tick line'));

    expect(gridLines).toHaveLength(expectedY.length);
    expect(gridLabels.map((label) => label.textContent)).toEqual(expectedY.map(() => ''));
    expect(yLabels.map((label) => label.textContent)).toEqual(expectedY.map(formatAxisValue));
    expect(xLabels.map((label) => label.textContent)).toEqual(expectedYears);
    expect(xLines).toHaveLength(expectedYears.length);

    // D3 uses a half-pixel offset on standard-density displays.
    const offset = window.devicePixelRatio > 1 ? 0 : 0.5;
    const tickTransforms = (axis: Element) =>
      Array.from(axis.querySelectorAll('.tick'), (tick) => tick.getAttribute('transform'));
    const expectedYTransforms = expectedY.map((value) => `translate(0,${yScale(value) + offset})`);
    expect(tickTransforms(grid)).toEqual(expectedYTransforms);
    expect(tickTransforms(yAxis)).toEqual(expectedYTransforms);
    expect(tickTransforms(xAxis)).toEqual(
      expectedYears.map((year) => `translate(${xScale(new Date(Number(year), 0, 1)) + offset},0)`),
    );

    for (const line of gridLines) {
      expect(line.getAttribute('x2')).toBe(String(innerWidth));
      expect(line.getAttribute('stroke')).toBe(colors.grid);
      expect(line.getAttribute('stroke-opacity')).toBe('0.45');
    }
    const xDomainPath = xAxis.querySelector('.domain');
    expect(xDomainPath).not.toBeNull();
    for (const element of [xDomainPath!, ...xLines]) {
      expect(element.getAttribute('stroke')).toBe(colors.grid);
      expect(element.getAttribute('stroke-opacity')).toBe('0.5');
    }
    for (const label of [...yLabels, ...xLabels]) {
      expect(label.getAttribute('fill')).toBe(colors.text);
      expect(label.getAttribute('font-size')).toBe(fontSize);
    }

    expect(xScale.domain()).toEqual(xDomain);
    expect(xScale.range()).toEqual([0, innerWidth]);
    expect(yScale.domain()).toEqual([0, 60]);
    expect(yScale.range()).toEqual([innerHeight, 0]);
  });
});
