import { getCashFlow } from '@/api/stats';
import type { DashboardWidgetConfig } from '@/api/user-settings';
import FitAmount from '@/components/common/fit-amount.vue';
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import { ROUTES_NAMES } from '@/routes/constants';
import type { CashFlowPeriodData } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { type DOMWrapper, mount } from '@vue/test-utils';
import { endOfMonth } from 'date-fns';
import { type Ref, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import CashFlowWidget from './index.vue';

vi.mock('@/api/stats', () => ({ getCashFlow: vi.fn() }));
vi.mock('pinia', async (importOriginal) => ({
  ...(await importOriginal<typeof import('pinia')>()),
  storeToRefs: (store: Record<string, unknown>) => store,
}));
vi.mock('@/stores/root', async () => {
  const { ref: value } = await import('vue');
  return { useRootStore: () => ({ isAppInitialized: value(true) }) };
});
vi.mock('@/composable/data-queries/user-settings', async () => {
  const { ref: value } = await import('vue');
  return { useUserSettings: () => ({ data: value({ payday: 1 }), isPending: value(false) }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `IDR ${amount}`,
  }),
}));
const animation = vi.hoisted(() => ({ offset: 0 }));
vi.mock('@/composable/use-animated-number', async () => {
  const { computed } = await import('vue');
  return {
    useAnimatedNumber: ({ value }: { value: Ref<number> }) => ({
      displayValue: computed(() => value.value + animation.offset),
    }),
  };
});

const periods: CashFlowPeriodData[] = [
  [100, 50],
  [0, 60],
  [0, 0],
  [30, -30],
  [50, 70],
  [20, -10],
].map(([income, expenses], index) => ({
  periodStart: `2026-0${index + 1}-01`,
  periodEnd: `2026-0${index + 1}-28`,
  income: income!,
  expenses: expenses!,
  netFlow: income! - expenses!,
}));
const month = { from: new Date(2026, 5, 1), to: endOfMonth(new Date(2026, 5, 1)) };
const custom = { from: new Date(2026, 5, 10), to: new Date(2026, 5, 12) };

beforeEach(() => {
  animation.offset = 0;
  vi.setSystemTime(new Date(2026, 5, 20, 13));
  vi.mocked(getCashFlow)
    .mockReset()
    .mockImplementation(async ({ from }) => {
      if (from.getTime() === new Date(2026, 5, 10).getTime()) {
        return { periods: [], totals: { income: 80, expenses: 10, netFlow: 70, savingsRate: 88 } };
      }
      if (from.getTime() === new Date(2026, 5, 7).getTime()) {
        return { periods: [], totals: { income: 30, expenses: 10, netFlow: 20, savingsRate: 67 } };
      }
      return { periods, totals: { income: 200, expenses: 140, netFlow: 60, savingsRate: 30 } };
    });
});
afterEach(() => {
  vi.useRealTimers();
});

function render(selectedPeriod = month) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const widget = ref<DashboardWidgetConfig>({
    widgetId: 'cash-flow',
    colSpan: 1,
    config: { includePlanned: false, excludedCategoryIds: ['synthetic-category'] },
  });
  const save = vi.fn(async ({ config }: { widgetId: string; config: Record<string, unknown> }) => {
    widget.value = { ...widget.value, config: { ...widget.value.config, ...config } };
  });
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': dashboardMessages },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(CashFlowWidget, {
    attachTo: document.body,
    props: { selectedPeriod },
    global: {
      plugins: [i18n, [VueQueryPlugin, { queryClient }]],
      provide: { 'dashboard-widget-config': widget, 'dashboard-save-widget-config': save },
      stubs: {
        HintIcon: true,
        IncludePlannedMenuItem: true,
        ExcludeCategoriesMenu: { template: '<div><slot /></div>' },
        RouterLink: { props: ['to'], template: '<a :data-route="to.name"><slot /></a>' },
      },
    },
  });
  return {
    wrapper,
    save,
    bars: (): DOMWrapper<HTMLElement>[] => wrapper.get('.relative.h-25').findAll<HTMLElement>('.min-h-1'),
    cleanup() {
      wrapper.unmount();
      queryClient.clear();
    },
  };
}

describe('dashboard cash-flow trend owner', () => {
  it('keeps a single monthly union, signed geometry, and an open tooltip across the savings overlay toggle', async () => {
    const previous = Object.getOwnPropertyDescriptor(window, 'matchMedia');
    Object.defineProperty(window, 'matchMedia', {
      configurable: true,
      value: (media: string) =>
        Object.assign(new EventTarget(), {
          matches: media === '(pointer: coarse)',
          media,
          onchange: null,
          addListener: () => {},
          removeListener: () => {},
        }),
    });
    const f = render();
    try {
      await vi.waitFor(() => expect(f.wrapper.find('.relative.h-25').exists()).toBe(true));
      expect(getCashFlow).toHaveBeenCalledExactlyOnceWith({
        from: new Date(2026, 0, 1),
        to: month.to,
        granularity: 'monthly',
        alignToPayday: true,
        excludedCategoryIds: ['synthetic-category'],
        excludePlanned: true,
      });
      expect(f.wrapper.text()).toContain('+IDR 30');
      expect(f.wrapper.text()).toContain('June 2026');
      expect(f.wrapper.text()).toContain('150%');
      expect(f.wrapper.get(`a[data-route="${ROUTES_NAMES.analyticsCashFlow}"]`).attributes('aria-label')).toBe(
        'View details',
      );
      const initial = f.bars().map(({ element }) => element);
      expect(initial.map(({ style }) => Math.round(Number.parseFloat(style.height)))).toEqual([
        83, 100, 4, 100, 33, 50,
      ]);
      expect(
        initial.map(({ classList }) => [
          classList.contains('bg-app-income-color/90'),
          classList.contains('bg-app-expense-color/90'),
        ]),
      ).toEqual([
        [true, false],
        [false, true],
        [false, false],
        [true, false],
        [false, true],
        [true, false],
      ]);
      const lines: DOMWrapper<SVGPolylineElement>[] = f.wrapper.get('.h-25').findAll<SVGPolylineElement>('polyline');
      expect(lines.map((line) => line.attributes('points'))).toEqual([
        '8.333333333333332,31 25,100',
        '8.333333333333332,31 25,100',
        '58.333333333333336,8 75,72.4 91.66666666666666,8',
        '58.333333333333336,8 75,72.4 91.66666666666666,8',
      ]);
      const trigger = f.wrapper.get('.h-25').findAll<HTMLElement>('[aria-haspopup="dialog"]')[1]!;
      await trigger.trigger('click');
      const popup = () => document.querySelector<HTMLElement>('[data-state="open"][role="dialog"]');
      await vi.waitFor(() => expect(popup()?.textContent).toContain('IDR -60'));
      expect(popup()?.textContent).toContain('Feb');
      expect(popup()?.textContent).toContain('no income');

      const toggle = f.wrapper.get<HTMLButtonElement>('[data-testid="cf-savings-rate-line-switch"]');
      toggle.element.focus();
      await toggle.trigger('click');
      expect(f.save).toHaveBeenCalledExactlyOnceWith({ widgetId: 'cash-flow', config: { showSavingsRateLine: false } });
      expect(document.activeElement).toBe(toggle.element);
      expect(f.wrapper.get('.h-25').find('polyline').exists()).toBe(false);
      expect(f.bars().every(({ element }, i) => element === initial[i])).toBe(true);
      expect(popup()?.textContent).toContain('IDR -60');
      expect(popup()?.textContent).not.toContain('no income');
      expect(getCashFlow).toHaveBeenCalledTimes(1);
      popup()?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      await vi.waitFor(() => expect(trigger.attributes('data-state')).toBe('closed'));
    } finally {
      f.cleanup();
      if (previous) Object.defineProperty(window, 'matchMedia', previous);
      else Reflect.deleteProperty(window, 'matchMedia');
    }
  });

  it('keeps the exact current and previous reads for custom ranges and displays the exact response in the current bar', async () => {
    const f = render(custom);
    try {
      await vi.waitFor(() => expect(f.wrapper.text()).toContain('+IDR 70'));
      const calls = vi.mocked(getCashFlow).mock.calls.map(([args]) => args);
      expect(calls).toHaveLength(3);
      expect(calls).toEqual(
        expect.arrayContaining([
          expect.objectContaining({ from: new Date(2026, 4, 26), to: custom.to, alignToPayday: false }),
          expect.objectContaining({ from: custom.from, to: custom.to }),
          expect.objectContaining({ from: new Date(2026, 5, 7), to: new Date(2026, 5, 9) }),
        ]),
      );
      expect(f.wrapper.text()).toContain('+250%');
      expect(f.bars().at(-1)?.element.style.height).toBe('100%');
      expect(f.wrapper.get('.h-25').text()).toContain('Jun');
    } finally {
      f.cleanup();
    }
  });
});

describe('dashboard cash-flow grouped summary', () => {
  const displayPeriods = ({ income, expenses }: { income: number; expenses: number }) => {
    vi.mocked(getCashFlow).mockResolvedValue({
      periods: [
        ...periods.slice(0, -2),
        { ...periods[4]!, income: 80, expenses: 60, netFlow: 20 },
        { ...periods[5]!, income, expenses, netFlow: income - expenses },
      ],
      totals: { income: 0, expenses: 0, netFlow: 0, savingsRate: 0 },
    });
  };

  it('keeps animated amounts separate from authoritative sign, widths and responsive amount targets', async () => {
    animation.offset = 7;
    displayPeriods({ income: 10, expenses: 30 });
    const f = render();
    try {
      await vi.waitFor(() => expect(f.wrapper.text()).toContain('-200%'));
      expect(f.wrapper.get('p.text-2xl').text()).toBe('IDR -13');
      expect(f.wrapper.get('p.text-2xl').classes()).toContain('text-app-expense-color');
      expect(f.wrapper.get('.text-destructive-text').text()).toBe('-200%');
      expect(f.wrapper.get('.text-destructive-text svg').classes()).toContain('lucide-arrow-down-right');
      expect(f.wrapper.text()).toContain('June 2026');
      const flow = f.wrapper.get('.h-3.rounded-full');
      expect(flow.get<HTMLDivElement>('.bg-app-income-color').element.style.width).toBe('25%');
      expect(flow.get<HTMLDivElement>('.bg-app-expense-color').element.style.width).toBe('75%');
      expect(
        f.wrapper
          .findAllComponents(FitAmount)
          .map((component) => [component.props('value'), component.props('target')]),
      ).toEqual([
        [17, 10],
        [37, 30],
      ]);
      expect(f.wrapper.get('.grid-cols-3').text()).toContain('-200%');
      expect(getCashFlow).toHaveBeenCalledTimes(1);
      expect(f.save).not.toHaveBeenCalled();
    } finally {
      f.cleanup();
    }
  });

  it.each([
    { income: 15, expenses: -5, net: '+IDR 20', badge: '0%', widths: ['75%', '25%'] },
    { income: 25, expenses: 25, net: '+IDR 0', badge: '-100%', widths: ['50%', '50%'] },
    { income: 0, expenses: 0, net: '+IDR 0', badge: 'N/A', widths: [] },
  ])(
    'keeps the exact display for income $income and expenses $expenses',
    async ({ income, expenses, net, badge, widths }) => {
      displayPeriods({ income, expenses });
      const f = render();
      try {
        await vi.waitFor(() => expect(f.wrapper.text()).toContain('vs previous'));
        expect(f.wrapper.get('p.text-2xl').text()).toBe(net);
        expect(f.wrapper.get('p.text-2xl').classes()).toContain('text-app-income-color');
        const comparison = f.wrapper.get('.flex.flex-col.items-end').get('span');
        expect(comparison.text()).toBe(badge);
        if (badge === '0%' || badge === 'N/A') {
          expect(comparison.classes()).toContain('bg-muted');
          expect(comparison.find('svg').exists()).toBe(false);
        }
        expect(
          f.wrapper
            .get('.h-3.rounded-full')
            .findAll<HTMLDivElement>('div[style]')
            .map(({ element }) => element.style.width),
        ).toEqual(widths);
        expect(getCashFlow).toHaveBeenCalledTimes(1);
        expect(f.save).not.toHaveBeenCalled();
      } finally {
        f.cleanup();
      }
    },
  );
});
