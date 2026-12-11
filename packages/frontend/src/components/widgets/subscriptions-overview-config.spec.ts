import { loadSubscriptionsSummary } from '@/api/subscriptions';
import type { DashboardWidgetConfig } from '@/api/user-settings';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { enableAutoUnmount, mount, type MountingOptions, RouterLinkStub, shallowMount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';
import { createI18n } from 'vue-i18n';

import SettingsPopover from './components/subscriptions-overview-settings-popover.vue';
import SubscriptionsOverview from './subscriptions-overview.vue';

vi.mock('@/api/subscriptions', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/subscriptions')>()),
  loadSubscriptionsSummary: vi.fn(),
}));

vi.mock('@/stores/root', () => ({ useRootStore: () => ({ isAppInitialized: ref(true) }) }));
vi.mock('@/stores/currencies', () => ({ useCurrenciesStore: () => ({ baseCurrency: ref(undefined) }) }));
vi.mock('@/composable/use-currency-not-connected-notification', () => ({
  useCurrencyNotConnectedNotification: vi.fn(),
}));
vi.mock('@/composable/data-queries/currencies', () => ({
  useExchangeRates: () => ({ convert: vi.fn(), isPlaceholderData: ref(false) }),
}));
vi.mock('@/composable/data-queries/subscriptions', () => ({
  useSubscriptionsList: () => ({
    list: ref([]),
    isFetching: ref(false),
    isPlaceholderData: ref(false),
    isError: ref(false),
    refetch: vi.fn(),
  }),
}));

vi.mock('@/pages/planned/subscriptions/components/subscription-mark-paid-dialog.vue', () => ({
  default: { render: () => null },
}));

const i18n = createI18n({
  legacy: false,
  locale: 'en',
  fallbackWarn: false,
  missingWarn: false,
  messages: {
    en: {
      common: { actions: { settings: 'Settings' } },
      dashboard: {
        widgets: {
          subscriptions: {
            settings: {
              incomeWindow: 'Income window',
              lookbackOption: { 1: '1 month', 3: '3 months', 6: '6 months', 12: '12 months' },
            },
          },
        },
      },
    },
  },
});

function mountOptions(config: Record<string, unknown> | undefined) {
  const widgetConfig = ref<DashboardWidgetConfig>({
    widgetId: 'subscriptions-overview',
    colSpan: 1,
    config,
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const saveWidgetConfig = vi.fn();
  const global: MountingOptions<unknown>['global'] = {
    provide: { 'dashboard-widget-config': widgetConfig, 'dashboard-save-widget-config': saveWidgetConfig },
    stubs: { RouterLink: RouterLinkStub },
    plugins: [i18n, [VueQueryPlugin, { queryClient: client }]],
  };
  return { client, global, saveWidgetConfig };
}

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(loadSubscriptionsSummary).mockResolvedValue({
    estimatedMonthlyCost: 0,
    projectedYearlyCost: 0,
    expectedMonthlyIncome: 0,
    activeCount: { expense: 0, income: 0 },
    currencyCode: 'IDR',
    averageMonthlyIncome: 0,
    percentOfIncome: null,
    lookbackMonths: 6,
  });
});

describe('subscriptions overview lookback', () => {
  it.each([
    [undefined, 6, '6 months'],
    [{ lookbackMonths: '12' }, 6, '6 months'],
    [{ lookbackMonths: 0 }, 6, '6 months'],
    [{ lookbackMonths: 1 }, 1, '1 month'],
    [{ lookbackMonths: 3 }, 3, '3 months'],
    [{ lookbackMonths: 6 }, 6, '6 months'],
    [{ lookbackMonths: 12 }, 12, '12 months'],
  ] as const)('uses the same lookback in settings and the summary query for %j', async (config, months, text) => {
    const { client, global, saveWidgetConfig } = mountOptions(config);
    shallowMount(SubscriptionsOverview, { global });
    const settings = mount(SettingsPopover, {
      global: {
        ...global,
        stubs: {
          Popover: { template: '<div><slot /></div>' },
          PopoverTrigger: { template: '<div><slot /></div>' },
          PopoverContent: { template: '<div><slot /></div>' },
          SlidingPanels: { props: ['modelValue'], template: '<div><slot :name="modelValue" /></div>' },
        },
      },
    });

    expect(settings.find('button[aria-label="Settings"]').exists()).toBe(true);
    expect(
      settings
        .findAll('button')
        .find((button) => button.text().includes('Income window'))
        ?.text(),
    ).toContain(text);
    await vi.waitFor(() => {
      expect(loadSubscriptionsSummary).toHaveBeenCalledExactlyOnceWith({ type: undefined, lookbackMonths: months });
    });
    expect(
      client
        .getQueryCache()
        .find({ queryKey: [...VUE_QUERY_CACHE_KEYS.subscriptionsSummary, 'all', months], exact: true }),
    ).toBeDefined();
    expect(saveWidgetConfig).not.toHaveBeenCalled();
  });
});
