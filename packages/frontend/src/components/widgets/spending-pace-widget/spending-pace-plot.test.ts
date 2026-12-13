// @vitest-environment jsdom
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD, TRANSACTION_TYPES } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { nextTick, ref as vueRef } from 'vue';
import { createI18n } from 'vue-i18n';

import SpendingPaceWidget from './index.vue';

const api = vi.hoisted(() => ({ getCashFlow: vi.fn(), loadTransactions: vi.fn(), saveConfig: vi.fn() }));
const width = vueRef(300);
const height = vueRef(100);

vi.mock('@/api/stats', () => ({ getCashFlow: api.getCashFlow }));
vi.mock('@/api/transactions', () => ({ loadTransactions: api.loadTransactions }));
vi.mock('@vueuse/core', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@vueuse/core')>()),
  useElementSize: () => ({ width, height }),
}));
vi.mock('@/stores/root', async () => {
  const { reactive, ref } = await import('vue');
  return { useRootStore: () => reactive({ isAppInitialized: ref(true) }) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { reactive, ref } = await import('vue');
  return { useCategoriesStore: () => reactive({ categoriesMap: ref({ 3: { name: 'Utilities' } }) }) };
});
vi.mock('@/composable/data-queries/payees', async () => {
  const { ref } = await import('vue');
  return { usePayeeLookup: () => ({ byId: ref(new Map([[7, { name: 'Power supplier' }]])) }) };
});
vi.mock('@/composable/data-queries/user-settings', async () => {
  const { ref } = await import('vue');
  return { useUserSettings: () => ({ data: ref({ payday: 5 }), isPending: ref(false) }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn(), addSuccessNotification: vi.fn() }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { format } = await import('date-fns');
  return { useDateLocale: () => ({ format }) };
});
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount.toFixed(2)}`,
    formatWholeBaseCurrency: (amount: number) => `IDR ${amount}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `Axis ${amount}`,
  }),
}));

const i18n = createI18n({
  legacy: false,
  locale: 'en-US',
  missingWarn: false,
  fallbackWarn: false,
  messages: {
    'en-US': {
      dashboard: {
        widgets: {
          spendingPace: {
            chart: { today: 'Today', ariaLabel: 'Spending pace chart' },
            spentIn: 'Spent in {month}',
            onTrackFor: 'On track for {amount}',
            vsComparison: '{percent} vs {name}',
            stats: { byToday: '{name} by today', total: '{name} total', daysLeft: 'Days left' },
            tooltip: { spent: 'Spent', forecast: 'Forecast', spikeFrom: 'Spike from {date}' },
            tabs: { average: 'Average', lastMonth: 'Last month' },
            hints: { noHistory: 'No previous period' },
          },
        },
      },
    },
  },
});

const actualPeriods = [
  { periodStart: '2025-12-05', income: 0, expenses: 40 },
  { periodStart: '2025-12-25', income: 0, expenses: 120 },
  { periodStart: '2026-01-05', income: 0, expenses: 80 },
  { periodStart: '2026-01-14', income: 0, expenses: 20 },
];

function mountWidget() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = mount(SpendingPaceWidget, {
    global: {
      plugins: [i18n, [VueQueryPlugin, { queryClient }]],
      provide: {
        'dashboard-widget-config': vueRef({ widgetId: 'spending-pace', colSpan: 2, config: { compare: 'last' } }),
        'dashboard-save-widget-config': api.saveConfig,
      },
      stubs: { SpendingPaceSettingsPopover: true },
    },
  });
  return {
    wrapper,
    dispose() {
      wrapper.unmount();
      queryClient.clear();
    },
  };
}

const getPlot = (wrapper: ReturnType<typeof mountWidget>['wrapper']) => wrapper.get('.touch-pan-y');
const getTooltip = (wrapper: ReturnType<typeof mountWidget>['wrapper']) => wrapper.find('.pointer-events-none.top-0');
const getStats = (wrapper: ReturnType<typeof mountWidget>['wrapper']) =>
  wrapper.findAll('dl > div').map((item) => [item.get('dt').text(), item.get('dd').text()]);
const pointerAt = async (plot: ReturnType<typeof getPlot>, type: string, clientX: number) => {
  vi.spyOn(plot.element, 'getBoundingClientRect').mockReturnValue(new DOMRect(20, 0, width.value, height.value));
  plot.element.dispatchEvent(new MouseEvent(type, { clientX, bubbles: true }));
  await nextTick();
};

beforeEach(() => {
  vi.setSystemTime(new Date(2026, 0, 14, 12));
  width.value = 300;
  height.value = 100;
  api.getCashFlow.mockResolvedValue({ periods: actualPeriods });
  api.loadTransactions.mockResolvedValue([
    { id: 'primary', refAmount: -100, payeeId: 7, note: 'Ignored note', categoryId: 3 },
    { id: 'omitted', refAmount: -20, payeeId: null, note: 'Ignored remainder', categoryId: 3 },
  ]);
});

afterEach(() => {
  vi.useRealTimers();
  vi.clearAllMocks();
});

describe('spending pace mounted plot', () => {
  it('keeps real plot paths, localized fixed-payday values, spike query and placement through viewport changes', async () => {
    const { wrapper, dispose } = mountWidget();
    try {
      const svg = () => wrapper.get('svg[aria-label="Spending pace chart"]');
      await vi.waitFor(() => expect(svg().findAll('path')).toHaveLength(4));
      expect(wrapper.text()).toContain('IDR 100.00');
      expect(wrapper.text()).toContain('~IDR 220');
      expect(wrapper.text()).toContain('Spent in Jan');
      expect(wrapper.text()).toContain('+38% vs Dec');
      expect(wrapper.get('dl').classes()).toEqual(['hidden', 'gap-4.5', '@lg:flex']);
      expect(getStats(wrapper)).toEqual([
        ['Dec by today', 'IDR 40'],
        ['Dec total', 'IDR 160'],
        ['Days left', '21'],
      ]);
      expect(api.getCashFlow).toHaveBeenCalledExactlyOnceWith({
        from: new Date(2025, 9, 5),
        to: new Date(2026, 1, 4, 23, 59, 59, 999),
        granularity: 'daily',
        excludePlanned: true,
      });
      expect(svg().attributes('role')).toBe('img');
      expect(svg().attributes('tabindex')).toBeUndefined();
      const lastMonthButton = wrapper.get('button[data-value="last"]');
      const lastMonthElement = lastMonthButton.element;
      if (!(lastMonthElement instanceof HTMLButtonElement)) throw new Error('Expected a native comparison button');
      expect(lastMonthButton.attributes('aria-pressed')).toBe('true');
      expect(lastMonthElement.tabIndex).toBe(0);
      expect(lastMonthButton.text()).toBe('Last month');
      expect(
        svg()
          .findAll('circle')
          .map((mark) => mark.attributes('cx')),
      ).toEqual(['200', '90', '300']);
      expect(svg().find('text').text()).toBe('Axis 100');
      expect(api.loadTransactions).not.toHaveBeenCalled();

      const plot = getPlot(wrapper);
      await pointerAt(plot, 'pointermove', 110);
      expect(getTooltip(wrapper).text()).toContain('Jan 14 · Today');
      expect(getTooltip(wrapper).text()).toContain('SpentIDR 100');
      expect(getTooltip(wrapper).attributes('style')).toContain('left: 100px;');
      expect(api.loadTransactions).not.toHaveBeenCalled();

      await pointerAt(plot, 'pointerdown', 220);
      await vi.waitFor(() => expect(getTooltip(wrapper).text()).toContain('Power supplier'));
      expect(getTooltip(wrapper).text()).toContain('Jan 25');
      expect(getTooltip(wrapper).text()).toContain('Forecast~IDR 220');
      expect(getTooltip(wrapper).text()).toContain('Spike from Dec 25');
      expect(getTooltip(wrapper).text()).toContain('Power supplierIDR 100');
      expect(getTooltip(wrapper).text()).not.toContain('Ignored');
      expect(getTooltip(wrapper).attributes('style')).toContain('right: 110px;');
      expect(api.loadTransactions).toHaveBeenCalledExactlyOnceWith({
        from: '2025-12-25T00:00:00.000Z',
        to: '2025-12-25T23:59:59.999Z',
        transactionType: TRANSACTION_TYPES.expense,
        excludeTransfer: true,
        isPlanned: false,
        sortBy: TRANSACTION_SORT_FIELD.refAmount,
        order: SORT_DIRECTIONS.desc,
        limit: 3,
      });

      width.value = 150;
      await nextTick();
      expect(svg().attributes('width')).toBe('150');
      expect(wrapper.get('button[data-value="last"]').element).toBe(lastMonthButton.element);
      expect(
        svg()
          .findAll('circle')
          .map((mark) => mark.attributes('cx')),
      ).toEqual(['100', '45', '150']);
      expect(getTooltip(wrapper).attributes('style')).toContain('right: 60px;');
      await plot.trigger('pointerleave');
      expect(getTooltip(wrapper).exists()).toBe(false);
      expect(api.loadTransactions).toHaveBeenCalledTimes(1);
      expect(api.saveConfig).not.toHaveBeenCalled();
      width.value = 0;
      await nextTick();
      expect(wrapper.find('svg[aria-label="Spending pace chart"]').exists()).toBe(false);
    } finally {
      dispose();
    }
  });

  it('retains current spend with no history, clamping past hover and suppressing future forecast and spike fetch', async () => {
    api.getCashFlow.mockResolvedValue({ periods: actualPeriods.slice(2) });
    const { wrapper, dispose } = mountWidget();
    try {
      await vi.waitFor(() => expect(wrapper.text()).toContain('No previous period'));
      const plot = getPlot(wrapper);
      expect(wrapper.text()).toContain('IDR 100.00');
      expect(wrapper.text()).not.toContain('On track for');
      expect(wrapper.find('dl').exists()).toBe(false);
      expect(plot.findAll('path')).toHaveLength(2);
      expect(wrapper.get('button[data-value="last"]').attributes('disabled')).toBeDefined();
      expect(plot.findAll('circle')).toHaveLength(1);
      await pointerAt(plot, 'pointermove', -40);
      expect(getTooltip(wrapper).text()).toContain('Jan 5');
      expect(getTooltip(wrapper).text()).toContain('SpentIDR 80');
      await pointerAt(plot, 'pointerdown', 450);
      expect(getTooltip(wrapper).exists()).toBe(false);
      expect(api.loadTransactions).not.toHaveBeenCalled();
    } finally {
      dispose();
    }
  });

  it('keeps ordered comparison totals on the actual final day without a forecast headline', async () => {
    vi.setSystemTime(new Date(2026, 1, 4, 12));
    const { wrapper, dispose } = mountWidget();
    try {
      await vi.waitFor(() => expect(wrapper.text()).toContain('-37% vs Dec'));
      expect(wrapper.text()).toContain('Spent in Jan');
      expect(wrapper.text()).toContain('IDR 100.00');
      expect(wrapper.text()).not.toContain('On track for');
      expect(getStats(wrapper)).toEqual([
        ['Dec by today', 'IDR 160'],
        ['Dec total', 'IDR 160'],
        ['Days left', '0'],
      ]);
      expect(api.getCashFlow).toHaveBeenCalledTimes(1);
      expect(api.loadTransactions).not.toHaveBeenCalled();
      expect(api.saveConfig).not.toHaveBeenCalled();
    } finally {
      dispose();
    }
  });

  it('retains a forecast and comparison stats but omits an undefined percent for zero prior spending', async () => {
    api.getCashFlow.mockResolvedValue({
      periods: [{ periodStart: '2025-12-05', income: 40, expenses: 0 }, ...actualPeriods.slice(2)],
    });
    const { wrapper, dispose } = mountWidget();
    try {
      await vi.waitFor(() => expect(wrapper.text()).toContain('On track for ~IDR 100'));
      expect(wrapper.text()).not.toContain('% vs Dec');
      expect(getStats(wrapper)).toEqual([
        ['Dec by today', 'IDR 0'],
        ['Dec total', 'IDR 0'],
        ['Days left', '21'],
      ]);
      expect(api.getCashFlow).toHaveBeenCalledTimes(1);
      expect(api.loadTransactions).not.toHaveBeenCalled();
      expect(api.saveConfig).not.toHaveBeenCalled();
    } finally {
      dispose();
    }
  });
});
