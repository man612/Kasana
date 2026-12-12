import type { DashboardWidgetConfig } from '@/api/user-settings';
import commonMessages from '@/i18n/locales/chunks/en/common.json';
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import { ROUTES_NAMES } from '@/routes/constants';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { ref } from 'vue';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

import CategorySpendingTracker from './index.vue';

const api = vi.hoisted(() => ({ load: vi.fn(), trend: vi.fn(), save: vi.fn() }));

vi.mock('@/api', () => ({
  getSpendingsByCategoriesByType: api.load,
  getMonthlySpendingsByCategoriesByType: api.trend,
}));
vi.mock('@/stores/root', async () => {
  const { reactive, ref: makeRef } = await import('vue');
  return { useRootStore: () => reactive({ isAppInitialized: makeRef(true) }) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { reactive, ref: makeRef } = await import('vue');
  return {
    useCategoriesStore: () =>
      reactive({
        categories: makeRef([
          { id: 'food', name: 'Food', parentId: null },
          { id: 'bakery', name: 'Bakery', parentId: 'food' },
          { id: 'dessert', name: 'Dessert', parentId: 'bakery' },
          { id: 'rebate', name: 'Rebates', parentId: null },
        ]),
        categoriesMap: makeRef({ food: { name: 'Food' }, rebate: { name: 'Rebates' } }),
      }),
  };
});
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({ formatBaseCurrency: (amount: number) => `IDR ${amount.toFixed(2)}` }),
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));

const jan = { from: new Date(2026, 0, 5), to: new Date(2026, 0, 20, 23, 59, 59, 999) };
const feb = { from: new Date(2026, 1, 3), to: new Date(2026, 1, 24, 23, 59, 59, 999) };
const janSpending = { food: { income: 10.25, expense: 100.5 }, rebate: { income: 20.75, expense: 0 } };
const febSpending = { food: { income: 12.5, expense: 44 }, rebate: { income: 50, expense: 0 } };
const trend = [
  { categories: { food: { income: 0, expense: 20 }, rebate: { income: 7, expense: 0 } } },
  { categories: { food: { income: 0, expense: 40 }, rebate: { income: 2, expense: 0 } } },
];

async function mountTracker(options: { showTrend?: boolean; rowSpan?: number } = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/transactions', name: ROUTES_NAMES.transactions, component: { template: '<div />' } },
    ],
  });
  await router.push('/');
  await router.isReady();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: {
      'en-US': {
        ...commonMessages,
        ...dashboardMessages,
        errors: { api: { unexpectedError: 'Synthetic loading error' } },
      },
    },
    missingWarn: false,
    fallbackWarn: false,
  });
  const config = ref<DashboardWidgetConfig>({
    widgetId: 'category-spending-tracker',
    colSpan: 1,
    rowSpan: options.rowSpan ?? 1,
    config: {
      selectedCategoryIds: ['rebate', 'food'],
      sortBy: 'spend-desc',
      includePlanned: false,
      showTrend: options.showTrend ?? true,
    },
  });
  const wrapper = mount(CategorySpendingTracker, {
    attachTo: document.body,
    props: { selectedPeriod: jan },
    global: {
      plugins: [router, i18n, [VueQueryPlugin, { queryClient: client }]],
      provide: { 'dashboard-widget-config': config, 'dashboard-save-widget-config': api.save },
      stubs: {
        CategoryCircle: true,
        CategoryPickerDialog: true,
      },
    },
  });
  const row = (name: string) => {
    const button = wrapper.findAll('button').find((item) => item.text().startsWith(name));
    if (!button) throw new Error(`Expected category row ${name}`);
    return button;
  };
  return {
    wrapper,
    router,
    row,
    dispose() {
      wrapper.unmount();
      client.clear();
    },
  };
}

afterEach(() => vi.resetAllMocks());

describe('category spending body mounted with real query cache', () => {
  it('retains signed amounts, actual sparkline geometry, keyed focus and selected-period activation through stale responses', async () => {
    const first = Promise.withResolvers<typeof janSpending>();
    const second = Promise.withResolvers<typeof febSpending>();
    const trendFirst = Promise.withResolvers<typeof trend>();
    const trendSecond = Promise.withResolvers<typeof trend>();
    api.load.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    api.trend.mockReturnValueOnce(trendFirst.promise).mockReturnValueOnce(trendSecond.promise);
    const f = await mountTracker();
    try {
      await vi.waitFor(() => expect(f.wrapper.findAll('.animate-pulse')).toHaveLength(21));
      expect(f.wrapper.findAll('[data-testid="cst-add-slot"]')).toHaveLength(0);
      expect(api.load).toHaveBeenCalledExactlyOnceWith({
        ...jan,
        categoryIds: ['rebate', 'food'],
        excludePlanned: true,
      });
      expect(api.trend).toHaveBeenCalledExactlyOnceWith({
        from: new Date(2025, 6, 1),
        to: new Date(2025, 11, 31, 23, 59, 59, 999),
        categoryIds: ['rebate', 'food'],
        excludePlanned: true,
      });
      first.resolve(janSpending);
      await vi.waitFor(() => expect(f.row('Food').text()).toContain('-IDR 90.25'));
      const expense = f.row('Food');
      const expenseButton = expense.element;
      if (!(expenseButton instanceof HTMLButtonElement)) throw new Error('Expected native category button');
      expect(expense.get('.text-amount').classes()).toContain('text-app-expense-color');
      expect(f.row('Rebates').get('.text-amount').text()).toBe('IDR 20.75');
      expect(f.row('Rebates').get('.text-amount').classes()).toContain('text-app-income-color');
      expect(f.wrapper.findAll('[data-testid="cst-add-slot"]')).toHaveLength(5);
      expect(expense.find('.animate-pulse').exists()).toBe(true);
      expect(expense.find('svg').exists()).toBe(false);
      expenseButton.focus();
      expect(document.activeElement).toBe(expenseButton);

      trendFirst.resolve(trend);
      const sparks = () => f.wrapper.findAll('[data-testid="cst-trend-sparkline"]');
      await vi.waitFor(() => expect(sparks()).toHaveLength(2));
      expect(sparks()[0]?.get('polyline').attributes('points')).toBe('2,18 62,2');
      expect(sparks()[1]?.get('polyline').attributes('points')).toBe('2,2 62,18');

      await f.wrapper.setProps({ selectedPeriod: feb });
      await vi.waitFor(() => expect(api.load).toHaveBeenCalledTimes(2));
      expect(f.row('Food').element).toBe(expenseButton);
      expect(document.activeElement).toBe(expenseButton);
      expect(f.row('Food').text()).toContain('-IDR 90.25');
      expect(sparks()[0]?.get('polyline').attributes('points')).toBe('2,18 62,2');
      expect(f.wrapper.findAll('.animate-pulse')).toHaveLength(0);
      expect(api.load).toHaveBeenNthCalledWith(2, { ...feb, categoryIds: ['rebate', 'food'], excludePlanned: true });
      expect(api.trend).toHaveBeenNthCalledWith(2, {
        from: new Date(2025, 7, 1),
        to: new Date(2026, 0, 31, 23, 59, 59, 999),
        categoryIds: ['rebate', 'food'],
        excludePlanned: true,
      });

      await expense.trigger('click');
      await vi.waitFor(() =>
        expect(f.router.currentRoute.value.query).toEqual({
          categoryIds: ['food', 'bakery', 'dessert'],
          start: '2026-02-03',
          end: '2026-02-24',
        }),
      );
      second.resolve(febSpending);
      trendSecond.resolve(trend);
      await vi.waitFor(() => expect(f.row('Food').text()).toContain('-IDR 31.50'));
      expect(f.row('Food').element).toBe(expenseButton);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      f.dispose();
    }
  });

  it('retains genuine query retry and roomy ghost slots without requesting a disabled sparkline', async () => {
    api.load.mockRejectedValueOnce(new Error('synthetic failure')).mockResolvedValueOnce(janSpending);
    const f = await mountTracker({ showTrend: false, rowSpan: 2 });
    try {
      await vi.waitFor(() => expect(f.wrapper.text()).toContain('Synthetic loading error'));
      const retry = f.wrapper.findAll('button').find((button) => button.text() === 'Try again');
      if (!retry) throw new Error('Expected native retry control');
      await retry.trigger('click');
      await vi.waitFor(() => expect(f.row('Food').text()).toContain('-IDR 90.25'));
      expect(api.load).toHaveBeenCalledTimes(2);
      expect(api.trend).not.toHaveBeenCalled();
      expect(f.wrapper.findAll('[data-testid="cst-trend-sparkline"]')).toHaveLength(0);
      expect(f.wrapper.findAll('[data-testid="cst-add-slot"]')).toHaveLength(14);

      const customize = f.wrapper.get('[data-testid="cst-customize-toggle"]');
      await customize.trigger('click');
      expect(f.wrapper.findAll('[data-testid="cst-remove-category"]')).toHaveLength(2);
      expect(f.wrapper.findAll('.text-amount')).toHaveLength(0);
      expect(f.wrapper.findAll('[data-testid="cst-add-slot"]')).toHaveLength(14);
      await customize.trigger('click');
      expect(f.wrapper.findAll('[data-testid="cst-remove-category"]')).toHaveLength(0);
      expect(f.row('Food').text()).toContain('-IDR 90.25');

      await f.wrapper.get('[data-testid="cst-add-slot"]').trigger('click');
      expect(f.wrapper.getComponent({ name: 'CategoryPickerDialog' }).props('open')).toBe(true);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      f.dispose();
    }
  });
});
