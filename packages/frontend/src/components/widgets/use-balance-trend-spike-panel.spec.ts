import { loadTransactions } from '@/api/transactions';
import { ROUTES_NAMES } from '@/routes/constants';
import type { TransactionModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { endOfDay, startOfDay } from 'date-fns';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, defineComponent, nextTick, ref } from 'vue';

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
  const chartData = ref([
    point(new Date(2026, 0, 1).getTime(), 100, 50),
    point(date, 150, 75),
    point(new Date(2026, 0, 3).getTime(), 200, 100),
  ]);
  const pointIndices = computed(() => new Map(chartData.value.map((p, index) => [p.date, index])));
  const hidePoint = vi.fn();
  const showDetails = ref(true);
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } });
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
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  document.body.append(svg);
  const createMarker = () => {
    const marker = document.createElementNS('http://www.w3.org/2000/svg', 'circle');
    marker.setAttribute('aria-expanded', 'false');
    svg.append(marker);
    return marker;
  };
  let mounted = true;
  const unmount = () => {
    if (!mounted) return;
    mounted = false;
    wrapper.unmount();
  };
  cleanup.push(() => {
    unmount();
    queryClient.clear();
    svg.remove();
  });
  const marker = createMarker();
  const spike = { date, value: 225, deltaAbsolute: 75, deltaPercent: 50, isPositive: true };
  const otherMarker = createMarker();
  const otherSpike = { ...spike, date: new Date(2026, 0, 3).getTime(), value: 300 };
  return {
    ...result,
    marker,
    spike,
    otherMarker,
    otherSpike,
    createMarker,
    unmount,
    queryClient,
    hidePoint,
    showDetails,
  };
}
function deferredTransactions() {
  let resolve!: (transactions: TransactionModel[]) => void;
  const promise = new Promise<TransactionModel[]>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

function dayRequest(date: number) {
  return { offset: 0, limit: 20, from: startOfDay(date).toISOString(), to: endOfDay(date).toISOString() };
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

  it('owns only the current marker through repeated opens, switching and close', () => {
    const s = setup();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    expect(s.marker.getAttribute('aria-expanded')).toBe('true');
    expect(s.spikeAnchor.value).toBe(s.marker);

    s.openSpikePanel({ marker: s.otherMarker, spike: s.otherSpike });
    expect(s.marker.getAttribute('aria-expanded')).toBe('false');
    expect(s.otherMarker.getAttribute('aria-expanded')).toBe('true');
    expect(s.spikeAnchor.value).toBe(s.otherMarker);
    expect(s.spikePanel.spikePoint?.date).toBe(s.otherSpike.date);

    s.closeSpikePanel();
    s.closeSpikePanel();
    expect(s.spikePanel.visible).toBe(false);
    expect(s.otherMarker.getAttribute('aria-expanded')).toBe('false');
    expect(s.spikeAnchor.value).toBe(s.otherMarker); // close-auto-focus still needs the connected marker
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    expect(s.marker.getAttribute('aria-expanded')).toBe('true');
    expect(s.otherMarker.getAttribute('aria-expanded')).toBe('false');
  });

  it('rebinds after SVG replacement, closes when the marker disappears and releases closed anchors', () => {
    const s = setup();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    s.marker.remove();
    const replacement = s.createMarker();
    s.rebindSpikeAnchor(replacement);
    expect(s.marker.getAttribute('aria-expanded')).toBe('false');
    expect(replacement.getAttribute('aria-expanded')).toBe('true');
    expect(s.spikeAnchor.value).toBe(replacement);
    expect(s.spikePanel.visible).toBe(true);
    expect(s.spikePanel.spikePoint?.date).toBe(s.spike.date);

    replacement.remove();
    s.rebindSpikeAnchor();
    expect(replacement.getAttribute('aria-expanded')).toBe('false');
    expect(s.spikeAnchor.value).toBeUndefined();
    expect(s.spikePanel.visible).toBe(false);

    s.openSpikePanel({ marker: s.otherMarker, spike: s.otherSpike });
    s.closeSpikePanel();
    s.otherMarker.remove();
    s.rebindSpikeAnchor();
    expect(s.spikeAnchor.value).toBeUndefined();
    expect(s.otherMarker.getAttribute('aria-expanded')).toBe('false');
  });

  it('releases the expanded anchor when the owning component unmounts', () => {
    const s = setup();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    s.unmount();
    expect(s.marker.getAttribute('aria-expanded')).toBe('false');
    expect(s.spikeAnchor.value).toBeUndefined();
    expect(s.spikePanel.visible).toBe(false);
  });

  it('keeps late results in their own day cache after switching markers', async () => {
    const first = deferredTransactions();
    const second = deferredTransactions();
    const firstRows = [{ refAmount: 11 }] as TransactionModel[];
    const secondRows = [{ refAmount: 22 }] as TransactionModel[];
    load.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    const s = setup();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    await vi.waitFor(() => expect(load).toHaveBeenNthCalledWith(1, dayRequest(s.spike.date)));
    s.openSpikePanel({ marker: s.otherMarker, spike: s.otherSpike });
    await vi.waitFor(() => expect(load).toHaveBeenNthCalledWith(2, dayRequest(s.otherSpike.date)));
    second.resolve(secondRows);
    await vi.waitFor(() => expect(s.spikeTransactions.value).toEqual(secondRows));
    first.resolve(firstRows);
    await vi.waitFor(() => expect(s.queryClient.getQueryData(['spike-transactions', '2026-01-02'])).toEqual(firstRows));
    expect(s.queryClient.getQueryData(['spike-transactions', '2026-01-03'])).toEqual(secondRows);
    expect(s.spikeTransactions.value).toEqual(secondRows);
    expect(s.spikePanel.spikePoint?.date).toBe(s.otherSpike.date);

    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    await vi.waitFor(() => expect(s.spikeTransactions.value).toEqual(firstRows));
    expect(load).toHaveBeenCalledTimes(2);
  });

  it('refetches an inactive day using its own key even while another day is selected', async () => {
    const firstRows = [{ refAmount: 11 }] as TransactionModel[];
    const secondRows = [{ refAmount: 22 }] as TransactionModel[];
    const refreshedRows = [{ refAmount: 33 }] as TransactionModel[];
    load.mockResolvedValueOnce(firstRows).mockResolvedValueOnce(secondRows).mockResolvedValueOnce(refreshedRows);
    const s = setup();
    s.openSpikePanel({ marker: s.marker, spike: s.spike });
    await vi.waitFor(() => expect(s.spikeTransactions.value).toEqual(firstRows));
    s.openSpikePanel({ marker: s.otherMarker, spike: s.otherSpike });
    await vi.waitFor(() => expect(s.spikeTransactions.value).toEqual(secondRows));

    await s.queryClient.refetchQueries({ queryKey: ['spike-transactions', '2026-01-02'], exact: true });
    expect(load).toHaveBeenNthCalledWith(3, dayRequest(s.spike.date));
    expect(s.queryClient.getQueryData(['spike-transactions', '2026-01-02'])).toEqual(refreshedRows);
    expect(s.queryClient.getQueryData(['spike-transactions', '2026-01-03'])).toEqual(secondRows);
    expect(s.spikeTransactions.value).toEqual(secondRows);

    s.closeSpikePanel();
    await nextTick();
    s.openSpikePanel({ marker: s.otherMarker, spike: s.otherSpike });
    await nextTick();
    expect(s.spikeTransactions.value).toEqual(secondRows);
    expect(load).toHaveBeenCalledTimes(3);
  });
});
