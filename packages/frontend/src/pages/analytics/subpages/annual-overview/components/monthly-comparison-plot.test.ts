import type { RecordId } from '@bt/shared/types';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { renderMonthlyComparisonPlot } from './monthly-comparison-plot';
import type { MonthlyComparisonPoint } from './monthly-comparison-series';

const food = { categoryId: 'food' as RecordId, name: 'Food', color: 'red', expenseAmount: 70.25, incomeAmount: 0 };
const refunds = {
  categoryId: 'refunds' as RecordId,
  name: 'Refunds',
  color: 'red',
  expenseAmount: -30.25,
  incomeAmount: 0,
};
const start = '2026-09-01';
const end = '2026-09-30';
const first: MonthlyComparisonPoint = { periodStart: start, periodEnd: end, value: 40, categories: [food, refunds] };
const second: MonthlyComparisonPoint = {
  periodStart: '2026-10-01',
  periodEnd: '2026-10-31',
  value: -30.25,
  momChange: -176,
  categories: [refunds],
};
const third: MonthlyComparisonPoint = {
  periodStart: '2026-11-01',
  periodEnd: '2026-11-30',
  value: 0,
  momChange: 100,
  categories: [],
};

const frame = () => {
  const host = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  host.setAttribute('tabindex', '-1');
  document.body.append(host);

  return {
    host,
    width: 600,
    height: 250,
    series: {
      points: [first, second, third],
      categories: [food, refunds],
      metric: 'expenses' as const,
      pickOrder: ['refunds', 'food'] as string[] | null,
      averageValue: 3.25 as number | null,
    },
    colors: { grid: 'gray', text: 'black', bar: 'red', averageLabelBg: 'white', positive: 'green', negative: 'red' },
    format: {
      formatPeriodLabel: (value: string) => value,
      formatAxisValue: (value: number) => String(value),
      formatAverageLabel: (value: number) => `Synthetic average: ${value}`,
    },
    interaction: {
      bindPeriodKeyboard: vi.fn<Parameters<typeof renderMonthlyComparisonPlot>[0]['interaction']['bindPeriodKeyboard']>(
        ({ element, period, category }) => {
          element.setAttribute(
            'data-period-action',
            JSON.stringify([period.periodStart, category?.categoryId ?? null]),
          );
          element.setAttribute('data-period-range', JSON.stringify([period.periodStart, period.periodEnd]));
          element.setAttribute('tabindex', '0');
        },
      ),
      handleMouseEnter: vi.fn(),
      handleStackedMouseEnter: vi.fn(),
      handleStackedMouseLeave: vi.fn(),
      handleAverageLabelMouseEnter: vi.fn(),
      handleMouseMove: vi.fn(),
      handleMouseLeave: vi.fn(),
      handleBarClick: vi.fn(),
    },
  };
};

const originalBBox = Object.getOwnPropertyDescriptor(SVGElement.prototype, 'getBBox');
beforeEach(() =>
  Object.defineProperty(SVGElement.prototype, 'getBBox', {
    configurable: true,
    value: () => ({ x: 0, y: 0, width: 70, height: 12 }),
  }),
);
afterEach(() => {
  if (originalBBox) Object.defineProperty(SVGElement.prototype, 'getBBox', originalBBox);
  else Reflect.deleteProperty(SVGElement.prototype, 'getBBox');
  document.body.replaceChildren();
});

describe('monthly comparison plot', () => {
  it('retains signed geometry, stack order, labels and the original click intent', () => {
    const input = frame();
    renderMonthlyComparisonPlot(input);
    const { host, interaction } = input;
    const all = Array.from(host.querySelectorAll<SVGElement>('.bar-segment'));
    expect(all.map((segment) => segment.getAttribute('data-category-id'))).toEqual(['refunds', 'food', 'refunds']);
    const [negative, positive] = all;
    const zeroLine = Array.from(host.querySelector('g')!.children).find((element) => element.localName === 'line');
    const zeroY = Number(zeroLine?.getAttribute('y1'));
    expect(zeroY).toBeGreaterThan(0);
    expect(negative!.getAttribute('y')).toBe(String(zeroY));
    expect(Number(negative!.getAttribute('height'))).toBeGreaterThan(0);
    expect(positive!.localName).toBe('path');
    expect(host.querySelector('.segment-shadow')).not.toBeNull();
    expect(host.querySelector('.average-label')?.textContent).toBe('Synthetic average: 3.25');
    expect(host.querySelector('.average-line-group')!.compareDocumentPosition(negative!)).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
    expect(
      [...host.querySelectorAll('.mom-badge')].map((badge) => [badge.textContent, badge.getAttribute('fill')]),
    ).toEqual([
      ['-176%', 'green'],
      ['+100%', 'red'],
    ]);
    expect(interaction.bindPeriodKeyboard).toHaveBeenCalledTimes(3);

    negative!.dispatchEvent(new MouseEvent('mouseenter'));
    negative!.dispatchEvent(new MouseEvent('click'));
    expect(interaction.handleStackedMouseEnter).toHaveBeenCalledExactlyOnceWith(expect.any(MouseEvent), first, refunds);
    expect(interaction.handleBarClick).toHaveBeenCalledExactlyOnceWith(expect.any(MouseEvent), first);
  });

  it('replaces exact focused segment on redraw, then falls back to the aggregate bar in the same period', () => {
    const input = frame();
    renderMonthlyComparisonPlot(input);
    const focused = input.host.querySelector<SVGElement>('[data-category-id="food"]')!;
    focused.focus();
    expect(document.activeElement).toBe(focused);
    input.width = 320;
    renderMonthlyComparisonPlot(input);
    const updated = input.host.querySelector<SVGElement>('[data-category-id="food"]')!;
    expect(focused.isConnected).toBe(false);
    expect(document.activeElement).toBe(updated);
    expect(input.interaction.handleMouseLeave).toHaveBeenCalledOnce();

    input.series.categories = [food];
    renderMonthlyComparisonPlot(input);
    const [aggregate, negative, zero] = Array.from(input.host.querySelectorAll<SVGElement>('.bar'));
    expect(document.activeElement).toBe(aggregate);
    expect(aggregate!.getAttribute('data-period-range')).toBe(JSON.stringify([start, end]));
    expect(Number(negative!.getAttribute('height'))).toBeGreaterThan(0);
    expect(zero!.getAttribute('tabindex')).toBeNull();

    input.series.points = [second, third];
    renderMonthlyComparisonPlot(input);
    expect(document.activeElement).toBe(input.host);
  });

  it('never reclaims focus from a control that takes it during redraw', () => {
    const input = frame();
    renderMonthlyComparisonPlot(input);
    input.host.querySelector<SVGElement>('[data-category-id="food"]')!.focus();
    const outside = document.createElement('button');
    document.body.append(outside);
    input.interaction.handleMouseLeave.mockImplementationOnce(() => outside.focus());
    renderMonthlyComparisonPlot(input);
    expect(document.activeElement).toBe(outside);
  });

  it('keeps MoM signed anchors, metric palette, measured SVG backing and the exact density cutoff', () => {
    const input = frame();
    input.series.points = [{ ...first, momChange: 0 }, second, third];
    renderMonthlyComparisonPlot(input);
    const groups = () => [...input.host.querySelectorAll('.mom-badge-group')];
    const badges = () => [...input.host.querySelectorAll('.mom-badge')];
    expect(badges().map((badge) => [badge.textContent, badge.getAttribute('fill')])).toEqual([
      ['0%', 'black'],
      ['-176%', 'green'],
      ['+100%', 'red'],
    ]);
    const firstGroup = groups()[0]!;
    expect([...firstGroup.children].map((node) => node.localName)).toEqual(['rect', 'text']);
    const back = firstGroup.firstElementChild!;
    expect(['x', 'y', 'width', 'height', 'fill'].map((key) => back.getAttribute(key))).toEqual([
      '-4',
      '-2',
      '78',
      '16',
      'white',
    ]);
    const refund = input.host.querySelector('rect[data-category-id="refunds"]')!;
    expect(Number(badges()[0]?.getAttribute('x'))).toBeCloseTo(
      Number(refund.getAttribute('x')) + Number(refund.getAttribute('width')) / 2,
    );
    expect(Number(badges()[0]?.getAttribute('y'))).toBeCloseTo(48.6666666667);
    expect(Number(badges()[1]?.getAttribute('y'))).toBeCloseTo(148.1875);
    expect(badges()[0]?.getAttribute('font-size')).toBe('11px');
    expect(refund.compareDocumentPosition(firstGroup)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);

    input.width = 320;
    input.series.categories = [food];
    renderMonthlyComparisonPlot(input);
    expect(badges()[0]?.getAttribute('font-size')).toBe('9px');
    const negativeBar = input.host.querySelectorAll('.bar')[1]!;
    expect(Number(badges()[1]?.getAttribute('y'))).toBeCloseTo(Number(negativeBar.getAttribute('y')) - 8);

    renderMonthlyComparisonPlot({ ...input, series: { ...input.series, metric: 'income' } });
    expect(badges().map((badge) => badge.getAttribute('fill'))).toEqual(['black', 'red', 'green']);

    const dense = Array.from({ length: 25 }, (_, index) => {
      const date = `2026-09-${String(index + 1).padStart(2, '0')}`;
      return { ...first, periodStart: date, periodEnd: date, momChange: index };
    });
    input.series.points = dense.slice(0, 24);
    renderMonthlyComparisonPlot(input);
    expect(badges()).toHaveLength(24);
    input.series.points = dense;
    renderMonthlyComparisonPlot(input);
    expect(badges()).toHaveLength(0);
    expect(input.host.querySelectorAll('.bar')).toHaveLength(25);
  });
});
