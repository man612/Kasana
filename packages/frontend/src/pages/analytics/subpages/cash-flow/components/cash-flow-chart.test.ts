import type { CashFlowPeriodData } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import { renderCashFlowPlot } from './cash-flow-chart-plot';
import { buildCashFlowChartSeries, calculateCashFlowMovingAverage } from './cash-flow-chart-series';
import CashFlowChart from './cash-flow-chart.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `IDR ${value}`,
    getCurrencySymbol: () => 'Rp',
  }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { format } = await import('date-fns');
  const { ref } = await import('vue');
  return { useDateLocale: () => ({ format, locale: ref('en-US') }) };
});

const periods: CashFlowPeriodData[] = [
  { periodStart: '2026-10-06', periodEnd: '2026-10-21', income: 10, expenses: -40.25, netFlow: 50.25 },
  { periodStart: '2026-11-01', periodEnd: '2026-11-30', income: 20, expenses: 70, netFlow: -50 },
  { periodStart: '2026-12-01', periodEnd: '2026-12-31', income: 30, expenses: 110, netFlow: -80 },
  { periodStart: '2027-01-01', periodEnd: '2027-01-31', income: 40, expenses: 15, netFlow: 25 },
];

afterEach(() => {
  document.body.replaceChildren();
});

describe('cash flow chart frame', () => {
  it('retains negative expense for readout, clamps the plotted magnitude, and uses signed rolling values', () => {
    const points = buildCashFlowChartSeries({ data: periods });
    expect(points[0]).toMatchObject({ expenses: 0, expensesValue: -40.25, netFlow: 50.25 });
    expect(points[1]).toMatchObject({ expenses: 70, expensesValue: 70, netFlow: -50 });
    expect(calculateCashFlowMovingAverage({ data: points })).toEqual([50.25, 0.125, -79.75 / 3, -105 / 3]);
    expect(periods[0]!.expenses).toBe(-40.25);
  });

  it.each(['stacked', 'mirrored', 'grouped'] as const)(
    'retains the %s layout, redraw cleanup and highlighted period',
    (type) => {
      const host = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      document.body.append(host);
      const handleClick = vi.fn();
      const input = {
        host,
        width: 600,
        height: 300,
        series: {
          points: buildCashFlowChartSeries({ data: periods }),
          type,
          showMovingAverage: false,
          highlightedKey: '2026-10-06|2026-10-21',
        },
        colors: { grid: 'gray', text: 'black', income: 'green', expenses: 'red', movingAverage: 'blue' },
        format: { formatPeriodLabel: (value: string) => value, formatAxisValue: (value: number) => String(value) },
        interaction: { handleClick, handleMouseEnter: vi.fn(), handleMouseLeave: vi.fn(), handleMouseMove: vi.fn() },
      };
      renderCashFlowPlot(input);
      const [refund, expense] = host.querySelectorAll('.bar-expenses');
      const [, income] = host.querySelectorAll('.bar-income');
      expect(Number(refund!.getAttribute('height'))).toBe(0);
      expect(Number(expense!.getAttribute('height'))).toBeGreaterThan(0);
      expect(refund!.getAttribute('stroke')).toBe('black');
      expect(expense!.getAttribute('stroke')).toBe('none');
      if (type === 'mirrored') {
        const center = host.querySelector('.zero-line')!.getAttribute('y1');
        expect(expense!.getAttribute('y')).toBe(center);
        expect(Number(income!.getAttribute('y'))).toBeLessThan(Number(center));
      } else {
        expect(host.querySelector('.zero-line')).toBeNull();
        if (type === 'stacked') {
          expect(expense!.getAttribute('x')).toBe(income!.getAttribute('x'));
          expect(Number(income!.getAttribute('y'))).toBeLessThan(Number(expense!.getAttribute('y')));
        } else {
          expect(Number(expense!.getAttribute('x'))).toBeGreaterThan(Number(income!.getAttribute('x')));
        }
      }

      income!.dispatchEvent(new MouseEvent('click'));
      expect(handleClick).toHaveBeenCalledExactlyOnceWith(expect.any(MouseEvent), input.series.points[1]);

      input.series.showMovingAverage = true;
      input.width = 330;
      renderCashFlowPlot(input);
      expect(host.querySelectorAll('.x-axis')).toHaveLength(1);
      expect(host.querySelectorAll('.bar-expenses')).toHaveLength(4);
      expect(host.querySelectorAll('.ma-dot')).toHaveLength(4);
      expect(host.querySelector('.moving-average-line')?.getAttribute('d')).toMatch(/^M/);
      expect(income!.isConnected).toBe(false);
    },
  );

  it('preserves signed tooltip and selects the exact input dates in the mounted cash flow chart', async () => {
    const view = mount(CashFlowChart, {
      attachTo: document.body,
      props: { data: periods.slice(0, 1), chartType: 'mirrored' },
      global: {
        plugins: [
          createI18n({
            legacy: false,
            locale: 'en-US',
            messages: { 'en-US': {} },
            missingWarn: false,
            fallbackWarn: false,
          }),
        ],
      },
    });
    try {
      const host = view.get('svg');
      const container = host.element.parentElement!;
      Object.defineProperty(container, 'clientWidth', { value: 600 });
      Object.defineProperty(container, 'clientHeight', { value: 300 });
      await view.setProps({ data: [{ ...periods[0]! }] });

      const bar = view.get('.bar-income');
      await bar.trigger('mouseenter');
      expect(view.text()).toContain('IDR -40.25');
      await bar.trigger('click');
      expect(view.emitted('selectPeriod')).toEqual([[{ from: new Date(2026, 9, 6), to: new Date(2026, 9, 21) }]]);
    } finally {
      view.unmount();
    }
  });
});
