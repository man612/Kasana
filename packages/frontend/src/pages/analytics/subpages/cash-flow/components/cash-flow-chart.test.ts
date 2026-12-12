import type { CashFlowPeriodData } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import { renderCashFlowPlot } from './cash-flow-chart-plot';
import { buildCashFlowChartSeries, calculateCashFlowMovingAverage } from './cash-flow-chart-series';
import CashFlowChart from './cash-flow-chart.vue';

const { changeTheme } = vi.hoisted(() => ({ changeTheme: vi.fn<(theme: string) => void>() }));
vi.mock('@/common/utils/color-theme', async () => {
  const { ref } = await import('vue');
  const currentTheme = ref('test-dark');
  changeTheme.mockImplementation((theme) => {
    currentTheme.value = theme;
  });
  return { currentTheme };
});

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

describe('cash flow chart redraw and bar scene', () => {
  it('retains the signed layer order, scene geometry, palette and exact host event payload across redraws', async () => {
    const observations: Observer[] = [];
    class Observer implements ResizeObserver {
      observe = vi.fn();
      unobserve = vi.fn();
      disconnect = vi.fn();
      constructor(readonly callback: ResizeObserverCallback) {
        observations.push(this);
      }
    }
    vi.stubGlobal('ResizeObserver', Observer);
    const raisedSelection = { from: new Date(2026, 9, 6), to: new Date(2026, 9, 21) };
    const trigger = document.createElement('button');
    document.body.append(trigger);
    trigger.focus();
    const css = document.documentElement.style;
    const originalExpense = css.getPropertyValue('--app-expense-color');
    const originalIncome = css.getPropertyValue('--app-income-color');
    const originalText = css.getPropertyValue('--muted-foreground');
    css.setProperty('--app-expense-color', 'rgb(120, 20, 30)');
    css.setProperty('--app-income-color', 'rgb(10, 140, 30)');
    css.setProperty('--muted-foreground', 'rgb(20, 30, 90)');

    const view = mount(CashFlowChart, {
      attachTo: document.body,
      props: { data: periods, chartType: 'stacked', showMovingAverage: true, highlightedPeriod: raisedSelection },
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
      const host = view.get<SVGSVGElement>('svg').element;
      const container = host.parentElement!;
      let width = 600;
      Object.defineProperties(container, {
        clientWidth: { get: () => width },
        clientHeight: { value: 300 },
      });
      const resize = async (size: number) => {
        width = size;
        await vi.waitFor(() => expect(observations.at(-1)?.observe).toHaveBeenCalledWith(container, expect.anything()));
        const observer = observations.at(-1);
        if (observer) observer.callback([], observer);
        await nextTick();
      };
      const order = () =>
        Array.from(host.querySelectorAll('.bar-income, .bar-expenses, .moving-average-line, .ma-dot'), (node) =>
          node.getAttribute('class'),
        );
      const tooltip = view.get('.pointer-events-none');
      vi.spyOn(tooltip.element, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 0, 120, 60));
      await resize(600);
      expect(host.firstElementChild?.getAttribute('transform')).toBe('translate(60,20)');
      expect(host.getAttribute('tabindex')).toBeNull();
      expect(order()).toEqual([
        'bar-expenses',
        'bar-expenses',
        'bar-expenses',
        'bar-expenses',
        'bar-income',
        'bar-income',
        'bar-income',
        'bar-income',
        'moving-average-line',
        'ma-dot',
        'ma-dot',
        'ma-dot',
        'ma-dot',
      ]);
      const original = view.get<SVGRectElement>('.bar-expenses');
      expect(original.attributes('width')).toBe('60');
      expect(original.attributes('stroke')).toBe('rgb(20, 30, 90)');
      expect(original.attributes('fill')).toBe('rgb(120, 20, 30)');
      expect(original.attributes('stroke-dasharray')).toBe('3 2');
      expect(original.attributes('cursor')).toBe('pointer');
      await original.trigger('mouseenter', { clientX: 141, clientY: 95 });
      expect(tooltip.attributes('style')).not.toContain('display: none');
      expect(tooltip.text()).toContain('IDR -40.25');
      expect(tooltip.text()).toContain('IDR 50.25');
      const initialPosition = tooltip.attributes('style');
      await original.trigger('mousemove', { clientX: 183, clientY: 139 });
      expect(tooltip.attributes('style')).not.toBe(initialPosition);
      await original.trigger('mouseleave');
      expect(tooltip.attributes('style')).toContain('display: none');
      await original.trigger('click');
      expect(view.emitted('selectPeriod')).toEqual([[raisedSelection]]);

      await view.setProps({ chartType: 'mirrored' });
      expect(original.element.isConnected).toBe(false);
      const signedCenter = view.get('.zero-line').attributes('y1');
      const mirrored = view.findAll<SVGRectElement>('.bar-expenses')[1]!;
      expect(Number(signedCenter)).toBeCloseTo(80);
      expect(Number(view.get('.bar-expenses').attributes('height'))).toBe(0);
      expect(Number(mirrored.attributes('height'))).toBeCloseTo(93.3333333333);
      expect(mirrored.attributes('y')).toBe(signedCenter);
      expect(order().slice(0, 8)).toEqual([
        'bar-income',
        'bar-income',
        'bar-income',
        'bar-income',
        'bar-expenses',
        'bar-expenses',
        'bar-expenses',
        'bar-expenses',
      ]);

      await view.setProps({ chartType: 'grouped' });
      await resize(330);
      expect(host.firstElementChild?.getAttribute('transform')).toBe('translate(40,20)');
      expect(view.find('.zero-line').exists()).toBe(false);
      expect(order().slice(0, 8)).toEqual([
        'bar-income',
        'bar-income',
        'bar-income',
        'bar-income',
        'bar-expenses',
        'bar-expenses',
        'bar-expenses',
        'bar-expenses',
      ]);
      const mobileExpense = view.findAll<SVGRectElement>('.bar-expenses')[1]!;
      const mobileIncome = view.findAll<SVGRectElement>('.bar-income')[1]!;
      expect(Number(mobileExpense.attributes('width'))).toBeCloseTo(24.6666666667);
      expect(Number(mobileExpense.attributes('x')) - Number(mobileIncome.attributes('x'))).toBeCloseTo(28.6666666667);
      expect(mobileIncome.attributes('fill')).toBe('rgb(10, 140, 30)');
      css.setProperty('--app-income-color', 'rgb(90, 150, 30)');
      changeTheme('test-light');
      await nextTick();
      expect(mobileIncome.element.isConnected).toBe(false);
      expect(view.findAll<SVGRectElement>('.bar-income')[1]!.attributes('fill')).toBe('rgb(90, 150, 30)');
      expect(document.activeElement).toBe(trigger);
      expect(view.emitted('selectPeriod')).toHaveLength(1);
    } finally {
      const observer = observations.at(-1);
      view.unmount();
      expect(observer?.disconnect).toHaveBeenCalled();
      vi.unstubAllGlobals();
      changeTheme('test-dark');
      for (const [name, value] of [
        ['--app-expense-color', originalExpense],
        ['--app-income-color', originalIncome],
        ['--muted-foreground', originalText],
      ] as const) {
        if (value) css.setProperty(name, value);
        else css.removeProperty(name);
      }
    }
  });
});
