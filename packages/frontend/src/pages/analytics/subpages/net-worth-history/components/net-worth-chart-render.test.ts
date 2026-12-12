import { ACCOUNT_CATEGORIES } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import type { NetWorthDisplayPoint } from '../composables/net-worth-history-derivations';
import NetWorthChart from './net-worth-chart.vue';

vi.mock('@/composable/formatters', () => ({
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

const below: NetWorthDisplayPoint = {
  date: '2026-03-07',
  assetsByKind: { cash: -50.5, investments: 450.25 },
  assetsTotal: 399.75,
  liabilitiesByKind: { [ACCOUNT_CATEGORIES.loan]: -25.5 },
  liabilitiesTotal: -25.5,
  netWorth: 374.25,
};
const above: NetWorthDisplayPoint = {
  date: '2026-04-19',
  assetsByKind: { cash: 150, investments: 925 },
  assetsTotal: 1075,
  liabilitiesByKind: { [ACCOUNT_CATEGORIES.creditCard]: 8.25 },
  liabilitiesTotal: 8.25,
  netWorth: 1083.25,
};

const mountChart = ({ points }: { points: NetWorthDisplayPoint[] }) => {
  const view = mount(NetWorthChart, {
    attachTo: document.body,
    props: {
      points,
      granularity: 'weekly',
      averageOwed: 20.25,
      zoomLiabilitiesScale: true,
    },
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
  return view;
};
const sizeChart = (svg: Element) => {
  Object.defineProperty(svg.parentElement, 'clientWidth', { value: 600 });
  Object.defineProperty(svg.parentElement, 'clientHeight', { value: 300 });
};
afterEach(() => document.body.replaceChildren());

describe('net worth chart actual render path', () => {
  it('draws each signed stack on its original side and snaps the tooltip to unchanged local bucket ends', async () => {
    const view = mountChart({ points: [below, above] });
    try {
      const svg = view.get('svg');
      sizeChart(svg.element);
      await view.setProps({ points: [{ ...below }, { ...above }] });
      const line = svg.get('.zero-line');
      const zero = Number(line.attributes('y1'));

      expect(line.attributes('stroke-width')).toBe('1.5');
      expect(svg.findAll('.bar-asset-segment')).toHaveLength(4);
      const [negativeCash, positiveInvestments] = svg.findAll('.bar-asset-segment');
      expect(Number(negativeCash!.attributes('y'))).toBe(zero);
      expect(Number(negativeCash!.attributes('height'))).toBeGreaterThan(0);
      expect(Number(positiveInvestments!.attributes('y'))).toBeLessThan(zero);

      const [owed, overpaid] = svg.findAll('.bar-liabilities');
      expect(Number(owed!.attributes('y'))).toBe(zero);
      expect(Number(overpaid!.attributes('y'))).toBeLessThan(zero);
      expect(Number(svg.get('.average-liabilities-line').attributes('y1'))).toBeGreaterThan(zero);
      expect(svg.get('.net-worth-peak').attributes('cx')).toBe(svg.findAll('.net-worth-dot')[1]!.attributes('cx'));
      expect(svg.get('.x-axis').text()).toContain('Mar 7');

      const overlay = svg.get('rect[fill="transparent"]');
      const tooltip = view.get('.pointer-events-none.absolute');
      await overlay.trigger('mouseenter');
      await overlay.trigger('mousemove', { clientX: 0, clientY: 30 });
      expect(tooltip.isVisible()).toBe(true);
      expect(tooltip.text()).toContain('Mar 7, 2026');
      expect(tooltip.text()).toContain('IDR -25.5');
      expect(tooltip.text()).toContain('IDR 374.25');
      await overlay.trigger('mousemove', { clientX: 800, clientY: 30 });
      expect(tooltip.text()).toContain('Apr 19, 2026');
      expect(tooltip.text()).toContain('+IDR 8.25');
      expect(tooltip.text()).toContain('IDR 1083.25');
      await overlay.trigger('mouseleave');
      expect(tooltip.isVisible()).toBe(false);
      expect(Object.keys(view.emitted())).toEqual(['mousemove']);
      expect(view.emitted('mousemove')).toHaveLength(2);
    } finally {
      view.unmount();
    }
  });

  it('observes host resize, keeps the signed axis paint order and preserves pointer redraw across bucket labels', async () => {
    class ChartObserver {
      static readonly active: ChartObserver[] = [];
      readonly observe = vi.fn<ResizeObserver['observe']>();
      readonly unobserve = vi.fn<ResizeObserver['unobserve']>();
      readonly disconnect = vi.fn<ResizeObserver['disconnect']>();

      constructor(private readonly callback: ResizeObserverCallback) {
        ChartObserver.active.push(this);
      }

      redraw() {
        this.callback([], this);
      }
    }

    vi.stubGlobal('ResizeObserver', ChartObserver);
    const view = mountChart({ points: [below, above] });
    let observer: ChartObserver | undefined;
    try {
      const svg = view.get('svg');
      const host = svg.element.parentElement;
      if (!host) throw new Error('Expected the real chart host');
      const size = { width: 600 };
      Object.defineProperties(host, {
        clientWidth: { get: () => size.width },
        clientHeight: { value: 300 },
      });
      await vi.waitFor(() => {
        observer = ChartObserver.active.find((candidate) =>
          candidate.observe.mock.calls.some(([target]) => target === host),
        );
        expect(observer).toBeDefined();
      });
      if (!observer) throw new Error('Expected original host ResizeObserver');
      observer.redraw();

      const layerOrder = () => [...svg.get('g').element.children].map((layer) => layer.getAttribute('class'));
      const getOverlay = () => svg.get('rect[fill=transparent]');
      const tooltip = view.get('.pointer-events-none.absolute');
      expect(layerOrder().slice(0, 4)).toEqual(['owed-region-tint', 'grid', 'y-axis', 'x-axis']);
      expect(svg.get('.grid .tick line').attributes('x2')).toBe('520');
      expect(svg.get('.y-axis .tick text').attributes('font-size')).toBe('12px');
      const originalHit = getOverlay().element;
      await getOverlay().trigger('mousemove', { clientX: 510, clientY: 80 });
      expect(tooltip.text()).toContain('Apr 19, 2026');
      expect(tooltip.text()).toContain('+IDR 8.25');

      size.width = 320;
      observer.redraw();
      expect(originalHit.isConnected).toBe(false);
      expect(getOverlay().element).not.toBe(originalHit);
      expect(layerOrder().slice(0, 4)).toEqual(['owed-region-tint', 'grid', 'y-axis', 'x-axis']);
      expect(svg.get('.grid .tick line').attributes('x2')).toBe('270');
      expect(svg.get('.y-axis .tick text').attributes('font-size')).toBe('10px');

      await view.setProps({ granularity: 'quarterly' });
      expect(svg.get('.x-axis').text()).toContain('Q1 26');
      await getOverlay().trigger('mousemove', { clientX: 0, clientY: 80 });
      expect(tooltip.text()).toContain('Q1 2026');
      expect(tooltip.text()).toContain('IDR -25.5');
      expect(tooltip.text()).toContain('IDR 374.25');
      await getOverlay().trigger('mouseleave');
      expect(tooltip.isVisible()).toBe(false);
      expect(observer.disconnect).not.toHaveBeenCalled();
    } finally {
      view.unmount();
      expect(observer?.disconnect).toHaveBeenCalledTimes(1);
      vi.unstubAllGlobals();
    }
  });

  it('preserves the split owed scale, shared-scale choice, marker limits and empty-frame cleanup', async () => {
    const smallDebt = {
      ...above,
      liabilitiesByKind: { [ACCOUNT_CATEGORIES.loan]: -15.25 },
      liabilitiesTotal: -15.25,
      netWorth: 1059.75,
    };
    const view = mountChart({ points: [above, smallDebt] });
    try {
      const svg = view.get('svg');
      sizeChart(svg.element);
      await view.setProps({ points: [{ ...above }, { ...smallDebt }] });
      expect(svg.get('.zero-line').attributes('stroke-width')).toBe('2');
      expect(svg.findAll('.y-axis')).toHaveLength(2);
      expect(svg.get('.owed-region-tint').attributes('y')).toBe(svg.get('.zero-line').attributes('y1'));
      expect(view.text()).toContain('netWorthHistory.chart.liabilitiesZoomed');
      await view.setProps({ zoomLiabilitiesScale: false });
      expect(svg.get('.zero-line').attributes('stroke-width')).toBe('1.5');
      expect(svg.findAll('.y-axis')).toHaveLength(1);
      expect(view.text()).not.toContain('netWorthHistory.chart.liabilitiesZoomed');

      const series = Array.from({ length: 63 }, (_, index) => ({
        ...smallDebt,
        date: new Date(Date.UTC(2026, 0, index + 1)).toISOString().slice(0, 10),
      }));
      await view.setProps({ points: series.slice(0, 62), granularity: 'monthly', averageOwed: 0 });
      expect(svg.findAll('.net-worth-dot')).toHaveLength(62);
      expect(svg.find('.average-liabilities-line').exists()).toBe(false);
      await view.setProps({ points: series });
      expect(svg.findAll('.net-worth-dot')).toHaveLength(0);
      expect(svg.findAll('.net-worth-peak')).toHaveLength(1);
      await view.setProps({ points: [] });
      expect(svg.element.children).toHaveLength(0);
    } finally {
      view.unmount();
    }
  });
});
