// @vitest-environment jsdom
import * as d3 from 'd3';
import { describe, expect, it } from 'vitest';

import { drawFinancialTargetLine } from './draw-financial-target-line';

const cases = [
  { name: 'FIRE desktop', innerWidth: 480, targetY: 37.25, strokeColor: '#123456', label: true },
  { name: 'goal mobile', innerWidth: 98, targetY: 0, strokeColor: '#654321', label: false },
  { name: 'unclamped signed position', innerWidth: 240, targetY: -12.5, strokeColor: '#abcdef', label: true },
];

describe('financial target reference line', () => {
  it.each(cases)('preserves $name SVG and caller layer order', ({ innerWidth, targetY, strokeColor, label }) => {
    const render = (legacy: boolean) => {
      const svg = d3.create('svg');
      const g = svg.append('g').attr('transform', 'translate(40,12)');
      g.append('path').attr('class', 'caller-series');
      if (legacy) {
        g.append('line')
          .attr('x1', 0)
          .attr('x2', innerWidth)
          .attr('y1', targetY)
          .attr('y2', targetY)
          .attr('stroke', strokeColor)
          .attr('stroke-width', 1.5)
          .attr('stroke-dasharray', '5 4');
      } else {
        drawFinancialTargetLine({ g, innerWidth, targetY, strokeColor });
      }
      if (label)
        g.append('text')
          .attr('y', targetY - 6)
          .text('Synthetic target');
      g.append('circle').attr('class', 'caller-point');
      return { svg: svg.node()!, group: g.node()! };
    };

    const actual = render(false);
    expect(actual.svg.outerHTML).toBe(render(true).svg.outerHTML);
    expect(Array.from(actual.group.children, (node) => node.localName)).toEqual(
      label ? ['path', 'line', 'text', 'circle'] : ['path', 'line', 'circle'],
    );
    const line = actual.group.querySelector('line')!;
    expect(actual.group.querySelectorAll('line')).toHaveLength(1);
    expect(line.getAttribute('x1')).toBe('0');
    expect(line.getAttribute('x2')).toBe(String(innerWidth));
    expect(line.getAttribute('y1')).toBe(String(targetY));
    expect(line.getAttribute('y2')).toBe(String(targetY));
    expect(line.getAttribute('stroke')).toBe(strokeColor);
    expect(line.getAttribute('stroke-width')).toBe('1.5');
    expect(line.getAttribute('stroke-dasharray')).toBe('5 4');
    expect(line.getAttribute('style')).toBeNull();
    expect(line.getAttribute('pointer-events')).toBeNull();
    expect(line.getAttribute('tabindex')).toBeNull();
  });
});
