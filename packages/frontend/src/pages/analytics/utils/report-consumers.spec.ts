import { getCashFlow, getInvestmentContributions, getNetWorthDrivers, getNetWorthHistory } from '@/api';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import type { RecordId } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { enableAutoUnmount, shallowMount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';
import { createI18n } from 'vue-i18n';

import CashFlow from '../subpages/cash-flow/index.vue';
import Contributions from '../subpages/investment-contributions/index.vue';
import Drivers from '../subpages/net-worth-drivers/index.vue';
import History from '../subpages/net-worth-history/index.vue';
import { CASH_FLOW_PERIOD_STORAGE_KEYS } from './index';

vi.mock('@/api', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api')>()),
  getCashFlow: vi.fn(),
  getInvestmentContributions: vi.fn(),
  getNetWorthDrivers: vi.fn(),
  getNetWorthHistory: vi.fn(),
}));

vi.mock('@/composable/data-queries/user-settings', () => ({
  useUserSettings: () => ({ data: ref({ payday: 10 }) }),
}));

vi.mock('../composables/use-portfolio-gated-report', () => ({
  usePortfolioGatedReport: () => ({
    isPortfoliosLoading: ref(false),
    showNoPortfoliosPlaceholder: ref(false),
    goToInvestments: vi.fn(),
  }),
}));

const warningMessages = {
  title: 'Approximate data',
  unpricedSecuritiesTruncated: '{count} unpriced: {securities}',
  unpricedSecurities: 'Unpriced: {securities}',
  fxFallback: 'Approximate currencies: {currencies}',
};

function mountReport(component: typeof CashFlow | typeof Contributions | typeof Drivers | typeof History) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = shallowMount(component, {
    global: {
      plugins: [
        createPinia(),
        [VueQueryPlugin, { queryClient: client }],
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: { netWorthDrivers: { degraded: warningMessages }, netWorthHistory: { degraded: warningMessages } },
          },
        }),
      ],
      renderStubDefaultSlot: true,
    },
  });
  return { wrapper, client };
}

enableAutoUnmount(afterEach);
beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  vi.resetAllMocks();
  vi.setSystemTime(new Date(2026, 5, 16, 12));
});
afterEach(() => vi.useRealTimers());

describe('analytics report consumers', () => {
  it('uses identical calendar defaults while retaining three report-specific request keys', async () => {
    vi.mocked(getInvestmentContributions).mockResolvedValue({ buckets: [], portfolios: [] });
    vi.mocked(getNetWorthDrivers).mockResolvedValue({ buckets: [], portfolios: [] });
    vi.mocked(getNetWorthHistory).mockResolvedValue({ points: [] });
    const request = {
      from: new Date(2025, 6, 1),
      to: new Date(2026, 5, 30, 23, 59, 59, 999),
      granularity: 'monthly',
    };
    localStorage.setItem('net-worth-drivers-portfolio-ids', JSON.stringify(['test-portfolio']));
    const { client: contributions } = mountReport(Contributions);
    const { client: drivers } = mountReport(Drivers);
    const { client: history } = mountReport(History);

    await vi.waitFor(() => {
      expect(getInvestmentContributions).toHaveBeenCalledWith({ ...request, portfolioIds: undefined });
      expect(getNetWorthDrivers).toHaveBeenCalledWith({ ...request, portfolioIds: ['test-portfolio'] });
      expect(getNetWorthHistory).toHaveBeenCalledWith({ ...request, granularity: 'weekly' });
    });
    expect(
      contributions.getQueryCache().findAll({ queryKey: VUE_QUERY_CACHE_KEYS.analyticsInvestmentContributions }),
    ).toHaveLength(2);
    expect(drivers.getQueryCache().findAll({ queryKey: VUE_QUERY_CACHE_KEYS.analyticsNetWorthDrivers })).toHaveLength(
      1,
    );
    expect(history.getQueryCache().findAll({ queryKey: VUE_QUERY_CACHE_KEYS.analyticsNetWorthHistory })).toHaveLength(
      1,
    );
  });

  it('requests the immediately preceding equal-day span on both comparison pages', async () => {
    const from = new Date(2024, 2, 1);
    const to = new Date(2024, 2, 31, 23, 59, 59, 999);
    const persisted = JSON.stringify({ from, to });
    sessionStorage.setItem(CASH_FLOW_PERIOD_STORAGE_KEYS[0], persisted);
    sessionStorage.setItem('investment-contributions-period', persisted);
    localStorage.setItem('investment-contributions-portfolio-ids', JSON.stringify(['test-portfolio']));
    vi.mocked(getInvestmentContributions).mockResolvedValue({ buckets: [], portfolios: [] });
    vi.mocked(getCashFlow).mockResolvedValue({
      periods: [],
      totals: { income: 0, expenses: 0, netFlow: 0, savingsRate: 0 },
    });
    mountReport(CashFlow);
    mountReport(Contributions);

    const previous = { from: new Date(2024, 0, 30), to: new Date(2024, 1, 29), granularity: 'monthly' };
    await vi.waitFor(() => {
      expect(getCashFlow).toHaveBeenCalledWith({ from, to, granularity: 'monthly', alignToPayday: true });
      expect(getCashFlow).toHaveBeenCalledWith({ ...previous, alignToPayday: true });
      expect(getInvestmentContributions).toHaveBeenCalledWith({
        from,
        to,
        granularity: 'monthly',
        portfolioIds: ['test-portfolio'],
      });
      expect(getInvestmentContributions).toHaveBeenCalledWith({ ...previous, portfolioIds: ['test-portfolio'] });
    });
  });

  it('renders the first five security labels, total count, and independent FX warning on both net-worth pages', async () => {
    const degraded = {
      unpricedSecurities: [
        { symbol: 'SYM', name: 'Ignored' },
        { symbol: null, name: 'Name fallback' },
        { symbol: null, name: null },
        { symbol: 'FOUR', name: null },
        { symbol: 'FIVE', name: null },
        { symbol: 'SIX', name: null },
      ].map((security, index) => ({
        ...security,
        securityId: `synthetic-${index}` as RecordId,
      })),
      fxFallbackCurrencies: ['JPY', 'EUR'],
    };
    vi.mocked(getNetWorthDrivers).mockResolvedValue({ buckets: [], portfolios: [], degraded });
    vi.mocked(getNetWorthHistory).mockResolvedValue({ points: [], degraded });

    for (const report of [Drivers, History]) {
      const { wrapper } = mountReport(report);
      await vi.waitFor(() => {
        expect(wrapper.text()).toContain('6 unpriced: SYM, Name fallback, synthetic-2, FOUR, FIVE');
        expect(wrapper.text()).toContain('Approximate currencies: JPY, EUR');
        expect(wrapper.text()).not.toContain('SIX');
      });
    }
  });
});
