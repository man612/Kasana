import { loadTransactions } from '@/api/transactions';
import type { SpikePoint } from '@/composable/charts/use-spike-detection';
import { ROUTES_NAMES } from '@/routes/constants';
import { useQuery } from '@tanstack/vue-query';
import { startOfDay, endOfDay, parseISO, format } from 'date-fns';
import { computed, reactive, ref, shallowRef, type Ref } from 'vue';
import { useRouter } from 'vue-router';

import type { ChartPoint } from './balance-trend-series';
import { compareBalancePeriods } from './compare-balance-periods';

export function useBalanceTrendSpikePanel({
  chartData,
  pointIndices,
  formatDate,
  hidePoint,
  showDetails,
}: {
  chartData: Readonly<Ref<ChartPoint[]>>;
  pointIndices: Readonly<Ref<Map<number, number>>>;
  formatDate: (date: number, pattern: string) => string;
  hidePoint: () => void;
  showDetails: Ref<boolean>;
}) {
  // Spike panel state
  const router = useRouter();
  const spikeAnchor = shallowRef<SVGCircleElement>();

  const spikePanel = reactive({
    visible: false,
    spikePoint: null as SpikePoint | null,
    accountsDelta: 0,
    portfoliosDelta: 0,
    deltaPercent: null as number | null,
  });

  const spikeDateLabel = computed(() => {
    if (!spikePanel.spikePoint) return '';
    return formatDate(spikePanel.spikePoint.date, 'PP');
  });

  const selectedSpikeDate = ref<string | null>(null);

  const { data: spikeTransactions, isLoading: isSpikeTransactionsLoading } = useQuery({
    queryKey: ['spike-transactions', selectedSpikeDate],
    queryFn: async () => {
      if (!selectedSpikeDate.value) return [];
      const dateStart = startOfDay(parseISO(selectedSpikeDate.value));
      const dateEnd = endOfDay(parseISO(selectedSpikeDate.value));
      const transactions = await loadTransactions({
        offset: 0,
        limit: 20,
        from: dateStart.toISOString(),
        to: dateEnd.toISOString(),
      });
      // Sort by highest refAmount (base currency) so the biggest transactions show first
      return transactions.sort((a, b) => Math.abs(b.refAmount) - Math.abs(a.refAmount));
    },
    enabled: computed(() => spikePanel.visible && selectedSpikeDate.value !== null),
    staleTime: Infinity,
  });

  function openSpikePanel({ marker, spike }: { marker: SVGCircleElement; spike: SpikePoint }) {
    spikeAnchor.value = marker;
    marker.setAttribute('aria-expanded', 'true');
    spikePanel.spikePoint = spike;

    // Compute per-component deltas from chartData
    const spikeIndex = pointIndices.value.get(spike.date) ?? 0;
    const priorValue = chartData.value[spikeIndex - 1]?.value;
    spikePanel.deltaPercent = compareBalancePeriods({ current: spike.value, previous: priorValue }).percent;
    if (spikeIndex > 0) {
      const curr = chartData.value[spikeIndex]!;
      const prev = chartData.value[spikeIndex - 1]!;
      spikePanel.accountsDelta = curr.accountsBalance - prev.accountsBalance;
      spikePanel.portfoliosDelta = curr.portfoliosBalance - prev.portfoliosBalance;
    } else {
      spikePanel.accountsDelta = 0;
      spikePanel.portfoliosDelta = 0;
    }

    hidePoint();
    spikePanel.visible = true;

    // Trigger transaction fetch by setting the date
    selectedSpikeDate.value = format(spike.date, 'yyyy-MM-dd');
  }

  function closeSpikePanel() {
    spikePanel.visible = false;
    spikeAnchor.value?.setAttribute('aria-expanded', 'false');
  }

  function navigateToSpikeTransactions() {
    if (!spikePanel.visible || !spikePanel.spikePoint) return;
    const dateStr = format(new Date(spikePanel.spikePoint.date), 'yyyy-MM-dd');

    closeSpikePanel();
    showDetails.value = false;
    router.push({
      name: ROUTES_NAMES.transactions,
      query: { start: dateStr, end: dateStr },
    });
  }

  return {
    spikeAnchor,
    spikePanel,
    spikeDateLabel,
    spikeTransactions,
    isSpikeTransactionsLoading,
    openSpikePanel,
    closeSpikePanel,
    navigateToSpikeTransactions,
  };
}
