import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { loadCombinedBalanceTrendData } from '@/services/stats';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { createApp, effectScope, ref } from 'vue';

import { useBalanceTrendHistory } from './use-balance-trend-history';

vi.mock('@/services/stats', () => ({ loadCombinedBalanceTrendData: vi.fn() }));

const load = vi.mocked(loadCombinedBalanceTrendData);
const period = (from: number, to: number) => ({ from: new Date(2025, 0, from), to: new Date(2025, 0, to) });

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

function fixture(initial = period(10, 12)) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const app = createApp({ render: () => null });
  app.use(VueQueryPlugin, { queryClient: client });
  const scope = effectScope();
  const selected = ref(initial);
  const history = app.runWithContext(() => scope.run(() => useBalanceTrendHistory(() => selected.value)))!;
  return {
    client,
    history,
    selected,
    stop() {
      scope.stop();
      client.clear();
    },
  };
}

afterEach(() => load.mockReset());

describe('balance trend history queries', () => {
  it('preserves the current and preceding inclusive periods and keeps their caches distinct', async () => {
    const selected = period(10, 12);
    load.mockResolvedValue([]);
    const f = fixture(selected);
    try {
      await vi.waitFor(() => expect(f.history.isWidgetDataFetching.value).toBe(false));
      expect(load.mock.calls).toEqual([[selected], [period(7, 9)]]);
      const key = `${selected.from.getTime()}-${selected.to.getTime()}`;
      expect(f.client.getQueryData([...VUE_QUERY_CACHE_KEYS.widgetBalanceTrend, key])).toEqual([]);
      expect(f.client.getQueryData([...VUE_QUERY_CACHE_KEYS.widgetBalanceTrendPrev, key])).toEqual([]);
      expect(f.history.isDataEmpty.value).toBe(true);
    } finally {
      f.stop();
    }
  });

  it('retains the displayed period and placeholder until both replacement queries resolve', async () => {
    const initial = period(10, 12);
    const next = period(20, 22);
    const comparison = deferred<Awaited<ReturnType<typeof loadCombinedBalanceTrendData>>>();
    const current = deferred<Awaited<ReturnType<typeof loadCombinedBalanceTrendData>>>();
    load.mockResolvedValueOnce([]).mockResolvedValueOnce([]);
    const f = fixture(initial);
    try {
      await vi.waitFor(() => expect(f.history.isWidgetDataFetching.value).toBe(false));
      load.mockImplementation(({ from }) => (from.getDate() === 20 ? current.promise : comparison.promise));
      f.selected.value = next;
      await vi.waitFor(() => expect(load).toHaveBeenCalledTimes(4));
      expect(f.history.actualDataPeriod.value).toEqual(initial);
      expect(f.history.balanceHistory.value).toEqual([]);
      expect(f.history.isInitialLoading.value).toBe(false);
      current.resolve([]);
      await vi.waitFor(() => expect(f.history.isWidgetDataFetching.value).toBe(true));
      expect(f.history.actualDataPeriod.value).toEqual(initial);
      comparison.resolve([]);
      await vi.waitFor(() => expect(f.history.actualDataPeriod.value).toEqual(next));
      expect(f.history.isWidgetDataFetching.value).toBe(false);
    } finally {
      f.stop();
    }
  });

  it('caps future fetches at the current time and keeps the selected projection range', async () => {
    const now = Date.now();
    const from = new Date(now - 86_400_000);
    const to = new Date(now + 86_400_000);
    load.mockResolvedValue([]);
    const f = fixture({ from, to });
    try {
      await vi.waitFor(() => expect(load).toHaveBeenCalledTimes(2));
      expect(load.mock.calls[0]?.[0].from).toEqual(from);
      const requestedEnd = load.mock.calls[0]?.[0].to?.getTime();
      expect(requestedEnd).toBeGreaterThanOrEqual(now);
      expect(requestedEnd).toBeLessThan(to.getTime());
      expect(f.history.actualDataPeriod.value.to).toEqual(to);
    } finally {
      f.stop();
    }
  });

  it('keeps the existing current-history error and retry surface', async () => {
    load.mockRejectedValueOnce(new Error('temporary history failure')).mockResolvedValue([]);
    const f = fixture();
    try {
      expect(f.history.isInitialLoading.value).toBe(true);
      await vi.waitFor(() => expect(f.history.balanceHistoryError.value).toBe(true));
      await f.history.refetchBalanceHistory();
      await vi.waitFor(() => expect(f.history.balanceHistoryError.value).toBe(false));
      expect(f.history.balanceHistory.value).toEqual([]);
      expect(load).toHaveBeenCalledTimes(3);
    } finally {
      f.stop();
    }
  });
});
