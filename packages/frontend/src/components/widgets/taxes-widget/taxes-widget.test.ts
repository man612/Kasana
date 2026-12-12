import { getCashFlow } from '@/api/stats';
import type { DashboardWidgetConfig } from '@/api/user-settings';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import { ROUTES_NAMES } from '@/routes/constants';
import type { CashFlowPeriodData, RecordId } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { type VueWrapper, mount } from '@vue/test-utils';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import TaxesWidget from './index.vue';

const root = '00000000-0000-4000-8000-000000000071' as RecordId;
const child = '00000000-0000-4000-8000-000000000072' as RecordId;
const grandchild = '00000000-0000-4000-8000-000000000073' as RecordId;
const { taxIdsValue } = vi.hoisted(() => ({ taxIdsValue: { ids: [] as RecordId[] } }));

vi.mock('@/api/stats', () => ({ getCashFlow: vi.fn() }));
vi.mock('pinia', async (importOriginal) => ({
  ...(await importOriginal<typeof import('pinia')>()),
  storeToRefs: (store: Record<string, unknown>) => store,
}));
vi.mock('@/stores/root', async () => {
  const { ref: value } = await import('vue');
  return { useRootStore: () => ({ isAppInitialized: value(true) }) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { ref: value } = await import('vue');
  return {
    useCategoriesStore: () => ({
      categories: value([
        { id: root, parentId: null },
        { id: child, parentId: root },
        { id: grandchild, parentId: child },
      ]),
    }),
  };
});
vi.mock('@/composable/data-queries/user-settings', async () => {
  const { ref: value } = await import('vue');
  return {
    useUserSettings: () => ({
      data: value({ taxCategoryIds: taxIdsValue.ids.slice() }),
      isPending: value(false),
      isError: value(false),
    }),
  };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `Compact ${amount.toFixed(2)}`,
  }),
}));

const periods = [100, 200, 0, 400, 500, 600].map(
  (income, i): CashFlowPeriodData => ({
    periodStart: `2026-0${i + 1}-01`,
    periodEnd: `2026-0${i + 1}-28`,
    income,
    expenses: 0,
    netFlow: income,
  }),
);
const taxPeriods = periods.map(
  (period, i): CashFlowPeriodData => ({
    ...period,
    income: 0,
    categories: [
      {
        categoryId: child,
        name: 'Synthetic tax',
        color: '#334455',
        incomeAmount: 0,
        expenseAmount: [100, 50, -20, 25, 0, 10][i]!,
      },
    ],
  }),
);

beforeEach(() => {
  vi.setSystemTime(new Date(2026, 5, 20, 13));
  taxIdsValue.ids = [root];
  vi.mocked(getCashFlow)
    .mockReset()
    .mockImplementation(async (input) => {
      return input.categoryIds
        ? { periods: taxPeriods, totals: { income: 0, expenses: 165, netFlow: -165, savingsRate: 0 } }
        : { periods, totals: { income: 1800, expenses: 0, netFlow: 1800, savingsRate: 100 } };
    });
});
afterEach(() => {
  vi.useRealTimers();
});

function render({ realTooltip = false }: { realTooltip?: boolean } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const widget = ref<DashboardWidgetConfig>({ widgetId: 'taxes', colSpan: 1, config: { months: '3' } });
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': dashboardMessages },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(TaxesWidget, {
    attachTo: realTooltip ? document.body : undefined,
    global: {
      plugins: [i18n, [VueQueryPlugin, { queryClient }]],
      provide: { 'dashboard-widget-config': widget },
      stubs: {
        ResponsiveTooltip: realTooltip
          ? false
          : {
              props: ['variant', 'contentClassName', 'delayDuration'],
              template: '<div><slot /><section><slot name="content" /></section></div>',
            },
        RouterLink: {
          props: ['to'],
          template: '<a :data-route="to.name"><slot /></a>',
        },
        HintIcon: true,
      },
    },
  });
  return {
    wrapper,
    async setWindow(months: string) {
      widget.value = { ...widget.value, config: { months } };
      await nextTick();
    },
    cleanup() {
      wrapper.unmount();
      queryClient.clear();
    },
  };
}

describe('Taxes widget monthly chart ownership', () => {
  it('retains query window and grouped filter; highlights the existing periods and projects the same geometry without refetch', async () => {
    const f = render();
    try {
      await vi.waitFor(() => expect(f.wrapper.find('.min-h-16').exists()).toBe(true));
      const calls = vi.mocked(getCashFlow).mock.calls.map(([arg]) => arg);
      expect(calls).toHaveLength(2);
      expect(calls).toEqual(
        expect.arrayContaining([
          { from: new Date(2025, 6, 1), to: new Date(2026, 5, 30, 23, 59, 59, 999), granularity: 'monthly' },
          {
            from: new Date(2025, 6, 1),
            to: new Date(2026, 5, 30, 23, 59, 59, 999),
            granularity: 'monthly',
            categoryIds: [root, child],
          },
        ]),
      );
      const trend = f.wrapper.get('.min-h-16');
      const bars = () => trend.findAll<HTMLElement>('.before\\:inset-0');
      const barNodes = bars().map(({ element }) => element);
      const average = trend.get<HTMLElement>('.border-dashed');
      expect(barNodes.map((element) => element.style.height)).toEqual(['100%', '50%', '3%', '25%', '3%', '10%']);
      expect(bars().map((bar) => bar.classes().includes('bg-primary'))).toEqual([
        false,
        false,
        false,
        true,
        true,
        true,
      ]);
      expect(Number.parseFloat(average.element.style.bottom)).toBeCloseTo(35 / 3);
      expect(average.element.style.left).toMatch(/^calc\(50% \+ 0\.125rem\)$/);
      const axis = trend.element.nextElementSibling;
      expect([...axis!.children].map(({ textContent }) => textContent)).toEqual([
        'Jan',
        'Feb',
        'Mar',
        'Apr',
        'May',
        'Jun',
      ]);
      expect([...axis!.children].map(({ classList }) => classList.contains('font-bold'))).toEqual([
        false,
        false,
        false,
        true,
        true,
        true,
      ]);
      const tooltips: VueWrapper[] = trend.findAllComponents(ResponsiveTooltip);
      expect(tooltips.map((tip) => tip.props('variant'))).toEqual(Array(6).fill('chart'));
      expect(tooltips.map((tip) => tip.props('delayDuration'))).toEqual(Array(6).fill(100));
      expect(tooltips[2]?.text()).toContain('Mar 2026');
      expect(tooltips[2]?.text()).toContain('IDR -20');
      expect(tooltips[2]?.text()).toContain('Share of income–');
      expect(f.wrapper.text()).toContain('avg Compact 11.67');
      expect(f.wrapper.text()).toContain('-6.8 pp vs 12-month rate 9.2%');
      const details = f.wrapper.get(`a[data-route="${ROUTES_NAMES.analyticsCashFlow}"]`);
      expect(details.attributes('aria-label')).toBe('View cash flow');

      await f.setWindow('6');
      await vi.waitFor(() => expect(f.wrapper.text()).toContain('avg Compact 27.50'));
      expect(bars().map((bar) => bar.classes().includes('bg-primary'))).toEqual(Array(6).fill(true));
      expect(Number.parseFloat(average.element.style.bottom)).toBeCloseTo(27.5);
      expect(average.element.style.left).toMatch(/^calc\(0% \+ 0rem\)$/);
      expect(bars().every(({ element }, index) => element === barNodes[index])).toBe(true);
      expect(getCashFlow).toHaveBeenCalledTimes(2);
    } finally {
      f.cleanup();
    }
  });

  it('does not mount chart controls or query cash flow when no category is configured', async () => {
    taxIdsValue.ids = [];
    const f = render();
    try {
      await vi.waitFor(() => expect(f.wrapper.find('[data-testid="taxes-no-categories"]').exists()).toBe(true));
      expect(f.wrapper.find('.min-h-16').exists()).toBe(false);
      expect(f.wrapper.get(`a[data-route="${ROUTES_NAMES.settingsGeneral}"]`).text()).toBe('Choose categories');
      expect(getCashFlow).not.toHaveBeenCalled();
    } finally {
      f.cleanup();
    }
  });

  it('opens the existing coarse-pointer chart tooltip, preserves the live trigger across window change, and closes it on Escape', async () => {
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
    const f = render({ realTooltip: true });
    try {
      await vi.waitFor(() => expect(f.wrapper.find('.min-h-16').exists()).toBe(true));
      const getBar = () => f.wrapper.get('.min-h-16').findAll<HTMLElement>('.before\\:inset-0')[2]!;
      const bar = getBar();
      expect(bar.attributes('data-state')).toBe('closed');
      await bar.trigger('click');
      await vi.waitFor(() => expect(bar.attributes('data-state')).toBe('open'));
      const popup = () => document.querySelector<HTMLElement>('[data-state="open"][role="dialog"]');
      await vi.waitFor(() => expect(popup()?.textContent).toContain('IDR -20'));
      await f.setWindow('6');
      expect(getBar().element).toBe(bar.element);
      expect(popup()?.textContent).toContain('Mar 2026');
      popup()?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      await vi.waitFor(() => expect(bar.attributes('data-state')).toBe('closed'));
    } finally {
      f.cleanup();
      if (previous) Object.defineProperty(window, 'matchMedia', previous);
      else Reflect.deleteProperty(window, 'matchMedia');
    }
  });
});
