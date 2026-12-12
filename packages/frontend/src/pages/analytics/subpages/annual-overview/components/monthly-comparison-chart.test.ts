import type { CashFlowPeriodData } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import { emptyTrendsFilters } from '../trends-filters';
import MonthlyComparisonChart from './monthly-comparison-chart.vue';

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
vi.mock('@/stores/categories/categories', async () => {
  const { reactive, ref } = await import('vue');
  return { useCategoriesStore: () => reactive({ categories: ref([]) }) };
});

afterEach(() => {
  document.body.replaceChildren();
  vi.unstubAllGlobals();
});

it('preserves the mounted chart keyboard date identity and focused tooltip without re-emitting a repeated key', async () => {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': {} },
    missingWarn: false,
    fallbackWarn: false,
  });
  const quarter: CashFlowPeriodData = {
    periodStart: '2026-10-15',
    periodEnd: '2026-12-05',
    income: 0,
    expenses: -21.25,
    netFlow: 21.25,
  };
  const wrapper = mount(MonthlyComparisonChart, {
    attachTo: document.body,
    props: {
      periods: [quarter],
      filters: emptyTrendsFilters(),
      metric: 'expenses',
      granularity: 'quarterly',
      colors: {},
    },
    global: { plugins: [i18n] },
  });
  try {
    const host = wrapper.get('svg');
    const container = host.element.parentElement!;
    Object.defineProperty(container, 'clientWidth', { value: 600 });
    Object.defineProperty(container, 'clientHeight', { value: 250 });
    // The call creates a fresh props array and drives the real post-flush chart watcher.
    await wrapper.setProps({ periods: [{ ...quarter }] });
    const action = wrapper.get<SVGElement>('[data-period-action]');
    const tooltip = wrapper.get('[data-testid="trends-period-tooltip"]');

    expect(action.attributes('data-period-action')).toBe(JSON.stringify(['quarterly', quarter.periodStart, null]));
    expect(action.attributes('aria-label')).toMatch(/Q4 2026.*IDR -21\.25/);
    const from = new Date(2026, 9, 1);
    const to = new Date(2026, 11, 31, 23, 59, 59, 999);
    expect(action.attributes('data-period-range')).toBe(JSON.stringify([from.toISOString(), to.toISOString()]));
    const nativeMatches = action.element.matches.bind(action.element);
    Object.defineProperty(action.element, 'matches', {
      value: (selector: string) => selector === ':focus-visible' || nativeMatches(selector),
    });
    action.element.focus();
    await wrapper.vm.$nextTick();
    expect(tooltip.isVisible()).toBe(true);
    expect(tooltip.text()).toContain('IDR -21.25');
    expect(wrapper.emitted('select-period')).toBeUndefined();

    await action.trigger('keydown', { key: 'Escape' });
    expect(tooltip.isVisible()).toBe(false);
    await action.trigger('keydown', { key: 'Enter', repeat: true });
    expect(wrapper.emitted('select-period')).toBeUndefined();
    await action.trigger('keydown', { key: 'Enter' });
    expect(wrapper.emitted('select-period')).toEqual([[{ from, to }]]);
  } finally {
    wrapper.unmount();
  }
});
