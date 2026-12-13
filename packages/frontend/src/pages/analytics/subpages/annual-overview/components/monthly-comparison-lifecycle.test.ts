import type { CashFlowPeriodData, RecordId } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import { emptyTrendsFilters } from '../trends-filters';
import MonthlyComparisonChart from './monthly-comparison-chart.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({ formatBaseCurrency: (value: number) => `IDR ${value}`, getCurrencySymbol: () => 'Rp' }),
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

const monthly: CashFlowPeriodData = {
  periodStart: '2026-09-03',
  periodEnd: '2026-09-25',
  income: 0,
  expenses: 40,
  netFlow: -40,
  categories: [
    { categoryId: 'food' as RecordId, name: 'Food', color: '#ff0000', expenseAmount: 70.25, incomeAmount: 0 },
    { categoryId: 'refunds' as RecordId, name: 'Refunds', color: '#00ff00', expenseAmount: -30.25, incomeAmount: 0 },
  ],
};

class ControlledResizeObserver {
  static instances: ControlledResizeObserver[] = [];
  readonly observe = vi.fn<ResizeObserver['observe']>();
  readonly unobserve = vi.fn<ResizeObserver['unobserve']>();
  readonly disconnect = vi.fn<ResizeObserver['disconnect']>();

  constructor(private callback: ResizeObserverCallback) {
    ControlledResizeObserver.instances.push(this);
  }

  resize() {
    this.callback([], this);
  }
}

const bbox = Object.getOwnPropertyDescriptor(SVGElement.prototype, 'getBBox');
beforeEach(() => {
  ControlledResizeObserver.instances = [];
  vi.stubGlobal('ResizeObserver', ControlledResizeObserver);
  Object.defineProperty(SVGElement.prototype, 'getBBox', {
    configurable: true,
    value: () => ({ x: 0, y: 0, width: 60, height: 12 }),
  });
});
afterEach(() => {
  if (bbox) Object.defineProperty(SVGElement.prototype, 'getBBox', bbox);
  else Reflect.deleteProperty(SVGElement.prototype, 'getBBox');
  vi.unstubAllGlobals();
});

function render() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': {} },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(MonthlyComparisonChart, {
    attachTo: document.body,
    props: {
      periods: [monthly],
      filters: emptyTrendsFilters(),
      metric: 'expenses',
      granularity: 'monthly',
      colors: {},
    },
    global: { plugins: [i18n], stubs: { DesktopOnlyTooltip: { template: '<span><slot /></span>' } } },
  });
  const svg = wrapper.get('svg');
  const container = svg.element.parentElement;
  if (!container) throw new Error('Missing chart host');
  const size = { width: 600 };
  Object.defineProperties(container, {
    clientWidth: { get: () => size.width },
    clientHeight: { value: 260 },
  });
  const observer = () => {
    const match = ControlledResizeObserver.instances.find((item) =>
      item.observe.mock.calls.some(([observed]) => observed === container),
    );
    if (!match) throw new Error('Missing chart host observer');
    return match;
  };
  return {
    wrapper,
    size,
    observer,
    svg,
    bar: (id = 'food') => wrapper.get<SVGElement>(`[data-category-id="${id}"]`),
    tooltip: () => wrapper.get('[data-testid="trends-period-tooltip"]'),
  };
}

const key = (element: SVGElement, value: string) =>
  element.dispatchEvent(new KeyboardEvent('keydown', { key: value, bubbles: true, cancelable: true }));
const pointer = (element: SVGElement, type: string) =>
  element.dispatchEvent(new MouseEvent(type, { clientX: 120, clientY: 55 }));

describe('monthly comparison mounted scene lifecycle', () => {
  it('resizes using the chart host observer, restores exact segment focus and emits the same monthly bounds', async () => {
    const f = render();
    try {
      await vi.waitFor(() => expect(f.observer()).toBeDefined());
      const ro = f.observer();
      ro.resize();
      const previous = f.bar();
      const initialPath = previous.attributes('d');
      previous.element.focus();
      expect(document.activeElement).toBe(previous.element);

      f.size.width = 320;
      ro.resize();
      const replacement = f.bar();
      expect(previous.element.isConnected).toBe(false);
      expect(replacement.element).not.toBe(previous.element);
      expect(document.activeElement).toBe(replacement.element);
      expect(replacement.attributes('d')).not.toBe(initialPath);
      expect(replacement.attributes('aria-label')).toContain('IDR 70.25');
      key(replacement.element, 'Enter');
      expect(f.wrapper.emitted('select-period')).toEqual([
        [{ from: new Date(2026, 8, 1), to: new Date(2026, 8, 30, 23, 59, 59, 999) }],
      ]);
      expect(ro.disconnect).not.toHaveBeenCalled();
    } finally {
      const ro = f.observer();
      f.wrapper.unmount();
      expect(ro.disconnect).toHaveBeenCalledTimes(1);
    }
  });

  it('keeps live touch readout and exact category date navigation across pointer hover, leave and activation', async () => {
    vi.stubGlobal('ontouchstart', null);
    const f = render();
    try {
      await vi.waitFor(() => expect(f.observer()).toBeDefined());
      f.observer().resize();
      const food = f.bar().element;
      pointer(food, 'mouseenter');
      await f.wrapper.vm.$nextTick();
      expect(f.tooltip().isVisible()).toBe(true);
      expect(f.tooltip().text()).toContain('Food');
      expect(f.tooltip().text()).toContain('IDR 70.25');
      expect(f.tooltip().text()).toContain('IDR 40');

      pointer(food, 'click');
      expect(f.wrapper.emitted('select-period')).toBeUndefined();
      pointer(food, 'mouseleave');
      await f.wrapper.vm.$nextTick();
      expect(f.tooltip().isVisible()).toBe(false);
      const refunds = f.bar('refunds').element;
      pointer(refunds, 'mouseenter');
      await f.wrapper.vm.$nextTick();
      expect(f.tooltip().text()).toContain('IDR -30.25');
      await f.tooltip().get('button').trigger('touchend');
      expect(f.tooltip().isVisible()).toBe(false);
      expect(f.wrapper.emitted('select-period')).toEqual([
        [{ from: new Date(2026, 8, 1), to: new Date(2026, 8, 30, 23, 59, 59, 999) }],
      ]);
    } finally {
      f.wrapper.unmount();
    }
  });
});
