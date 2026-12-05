import { loadTransactions } from '@/api/transactions';
import { ROUTES_NAMES } from '@/routes/constants';
import type { TransactionModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { endOfDay, startOfDay } from 'date-fns';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, defineComponent, ref } from 'vue';

import type { ChartPoint } from './balance-trend-series';
import { useBalanceTrendSpikePanel } from './use-balance-trend-spike-panel';

const { push } = vi.hoisted(() => ({ push: vi.fn() }));
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }));
vi.mock('@/api/transactions', () => ({ loadTransactions: vi.fn() }));
const load = vi.mocked(loadTransactions);
const cleanup: (() => void)[] = [];
beforeEach(() => {
  push.mockReset();
  load.mockReset().mockResolvedValue([]);
});
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const date = new Date(2026, 0, 2).getTime();
  const point = (day: number, accounts: number, portfolios: number): ChartPoint => ({
    date: day,
    value: accounts + portfolios,
    accountsBalance: accounts,
    portfoliosBalance: portfolios,
    venturesBalance: 0,
    vehiclesBalance: 0,
    loansBalance: 0,
    totalBalance: accounts + portfolios,
  });
  const chartData = ref([point(new Date(2026, 0, 1).getTime(), 100, 50), point(date, 150, 75)]);
  const pointIndices = computed(() => new Map(chartData.value.map((p, index) => [p.date, index])));
  const hidePoint = vi.fn();
  const showDetails = ref(true);
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  let result!: ReturnType<typeof useBalanceTrendSpikePanel>;
  const wrapper = mount(
    defineComponent({
      setup() {
        result = useBalanceTrendSpikePanel({
          chartData,
          pointIndices,
          hidePoint,
          showDetails,
          formatDate: () => '2 Jan',
        });
        return () => null;
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  );
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  const marker = document.createElementNS('http://www.w3.org/2000/svg', 'circle');
  const spike = { date, value: 225, deltaAbsolute: 75, deltaPercent: 50, isPositive: true };
  return { ...result, marker, spike, hidePoint, showDetails };
}
describe('balance trend spike panel', () => {
  it('only fetches when opened, calculates component deltas, and sorts by absolute reference amount', async () => {
    load.mockResolvedValue([{ refAmount: 10 }, { refAmount: -90 }, { refAmount: 30 }] as TransactionModel[]);
    const s = setup();
    expect(load).not.toHaveBeenCalled();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    expect(s.marker.getAttribute('aria-expanded')).toBe('true');
    expect(s.spikePanel.accountsDelta).toBe(50);
    expect(s.spikePanel.portfoliosDelta).toBe(25);
    expect(s.spikePanel.deltaPercent).toBe(50);
    expect(s.spikeDateLabel.value).toBe('2 Jan');
    expect(s.hidePoint).toHaveBeenCalledTimes(1);
    await vi.waitFor(() => expect(s.spikeTransactions.value?.map((tx) => tx.refAmount)).toEqual([-90, 30, 10]));
    expect(load).toHaveBeenCalledExactlyOnceWith({
      offset: 0,
      limit: 20,
      from: startOfDay(s.spike.date).toISOString(),
      to: endOfDay(s.spike.date).toISOString(),
    });
  });
  it('closes the panel and navigates with the selected day only', () => {
    const s = setup();
    s.navigateToSpikeTransactions();
    expect(push).not.toHaveBeenCalled();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    s.navigateToSpikeTransactions();
    expect(s.spikePanel.visible).toBe(false);
    expect(s.showDetails.value).toBe(false);
    expect(s.marker.getAttribute('aria-expanded')).toBe('false');
    expect(push).toHaveBeenCalledExactlyOnceWith({
      name: ROUTES_NAMES.transactions,
      query: { start: '2026-01-02', end: '2026-01-02' },
    });
  });
});
