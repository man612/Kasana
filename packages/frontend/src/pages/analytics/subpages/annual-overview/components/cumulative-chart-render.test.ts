import type { CumulativeMonthData } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import CumulativeChart from './cumulative-chart.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `IDR ${value}`,
    getCurrencySymbol: () => 'Rp',
  }),
}));

const current: CumulativeMonthData[] = [
  { month: 1, monthLabel: 'Jan current', value: -21.25, periodValue: -21.25 },
  { month: 3, monthLabel: 'Mar current', value: 58.75, periodValue: 80 },
];
const previous: CumulativeMonthData[] = [
  { month: 1, monthLabel: 'Jan comparison', value: 15, periodValue: 15 },
  { month: 2, monthLabel: 'Feb comparison', value: -2.5, periodValue: -17.5 },
];

function chart() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: {
      'en-US': {
        analytics: {
          trends: {
            chart: { selectedPeriod: 'Selected', comparisonPeriod: 'Comparison', cumulativeNote: 'Cumulative' },
          },
        },
      },
    },
  });
  const wrapper = mount(CumulativeChart, {
    attachTo: document.body,
    props: { currentPeriodData: [], previousPeriodData: previous, metric: 'expenses' },
    global: { plugins: [i18n] },
  });
  const svg = wrapper.get('svg');
  const container = svg.element.parentElement;
  if (!container) throw new Error('Expected SVG host');
  const size = { width: 600, height: 280 };
  Object.defineProperties(container, {
    clientWidth: { get: () => size.width },
    clientHeight: { get: () => size.height },
  });
  const point = (month: number, label: string) =>
    wrapper.get<SVGElement>(`[data-cumulative-month='${JSON.stringify([month, label])}']`);
  return { wrapper, svg, size, point };
}

describe('mounted annual cumulative chart', () => {
  it('retains signed paths, month union order, same-month preference and nonselectable pointer/keyboard readout', async () => {
    const { wrapper, point } = chart();
    try {
      await wrapper.setProps({ currentPeriodData: current });
      expect(wrapper.get('path.line-current').attributes('d')).toMatch(/^M/);
      expect(wrapper.get('path.line-previous').attributes('stroke-dasharray')).toBe('6,4');
      expect(wrapper.find('.zero-line').exists()).toBe(true);
      expect(wrapper.findAll('circle.dot-current')).toHaveLength(2);
      expect(wrapper.findAll('circle.dot-previous')).toHaveLength(2);
      expect(
        wrapper.findAll('[data-cumulative-month]').map((node) => node.attributes('data-cumulative-month')),
      ).toEqual(['[1,"Jan current"]', '[2,"Feb comparison"]', '[3,"Mar current"]']);
      const jan = point(1, 'Jan current');
      const feb = point(2, 'Feb comparison');
      const mar = point(3, 'Mar current');
      const tooltip = wrapper.get('[data-testid="trends-cumulative-readout"]');
      expect(jan.attributes('aria-label')).toBe('Jan current, Selected: IDR -21.25, Comparison: IDR 15, Cumulative');
      expect(feb.attributes('aria-label')).toBe('Feb comparison, Selected: IDR 0, Comparison: IDR -2.5, Cumulative');
      expect(mar.attributes('aria-label')).toBe('Mar current, Selected: IDR 58.75, Comparison: IDR 0, Cumulative');
      expect(jan.attributes('tabindex')).toBe('0');
      expect(jan.attributes('role')).toBe('img');

      await jan.trigger('mouseenter', { clientX: 140, clientY: 90 });
      expect(tooltip.isVisible()).toBe(true);
      expect(tooltip.text()).toContain('IDR -21.25');
      expect(tooltip.attributes('style')).toContain('left: 150px;');
      await jan.trigger('mousemove', { clientX: 180, clientY: 90 });
      expect(tooltip.attributes('style')).toContain('left: 190px;');
      await jan.trigger('mouseleave');
      expect(tooltip.isVisible()).toBe(false);

      feb.element.focus();
      await wrapper.vm.$nextTick();
      expect(document.activeElement).toBe(feb.element);
      expect(tooltip.text()).toContain('IDR -2.5');
      expect(tooltip.isVisible()).toBe(true);
      await feb.trigger('keydown', { key: 'Enter' });
      await feb.trigger('click');
      expect(wrapper.emitted('select-period')).toBeUndefined();
      expect(tooltip.isVisible()).toBe(true);
      await feb.trigger('keydown', { key: 'Escape' });
      expect(document.activeElement).toBe(feb.element);
      expect(tooltip.isVisible()).toBe(false);
    } finally {
      wrapper.unmount();
    }
  });

  it('preserves the exact focused month on redraw, falls back to SVG when absent, and never steals outside focus', async () => {
    const { wrapper, svg, size, point } = chart();
    const outside = document.createElement('button');
    document.body.append(outside);
    try {
      await wrapper.setProps({ currentPeriodData: current });
      const jan = point(1, 'Jan current');
      jan.element.focus();
      await wrapper.vm.$nextTick();
      expect(document.activeElement).toBe(jan.element);
      await jan.trigger('keydown', { key: 'Escape' });
      const tooltip = wrapper.get('[data-testid="trends-cumulative-readout"]');
      expect(tooltip.isVisible()).toBe(false);

      size.width = 320;
      await wrapper.setProps({ metric: 'income' });
      const replacement = point(1, 'Jan current');
      expect(replacement.element).not.toBe(jan.element);
      expect(document.activeElement).toBe(replacement.element);
      expect(tooltip.isVisible()).toBe(false);
      expect(wrapper.get('.x-axis .tick text').attributes('font-size')).toBe('10px');
      expect(wrapper.get('path.line-current').attributes('stroke')).toBe('rgb(34, 197, 94)');

      await wrapper.setProps({ currentPeriodData: [] });
      expect(document.activeElement).toBe(svg.element);
      expect(wrapper.find('path.line-current').exists()).toBe(false);

      outside.focus();
      await wrapper.setProps({ currentPeriodData: current });
      expect(document.activeElement).toBe(outside);
    } finally {
      outside.remove();
      wrapper.unmount();
    }
  });
});
