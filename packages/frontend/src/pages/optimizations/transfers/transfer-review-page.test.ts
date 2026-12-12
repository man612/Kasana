// @vitest-environment jsdom
import { bulkScanTransferRecommendations, dismissTransferSuggestion, linkTransactions } from '@/api/transactions';
import type { BulkTransferScanItem, BulkTransferScanResponse, RecordId } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { flushPromises, mount } from '@vue/test-utils';
import { endOfDay, parseISO, startOfDay } from 'date-fns';
import { afterEach, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import TransferReviewPage from './index.vue';

const { virtualScrollInput } = vi.hoisted(() => ({ virtualScrollInput: vi.fn() }));
vi.mock('@/api/transactions', () => ({
  bulkScanTransferRecommendations: vi.fn(),
  dismissTransferSuggestion: vi.fn(),
  linkTransactions: vi.fn(),
}));
vi.mock('@/composable/data-queries/ai-settings', () => ({
  useAiSettings: () => ({ getFeatureStatus: () => ({ servedBy: 'synthetic' }) }),
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: vi.fn(), addErrorNotification: vi.fn() }),
}));
vi.mock('@/components/transactions-list/use-manage-transaction-dialog', async () => {
  const { ref } = await import('vue');
  return {
    useManageTransactionDialog: () => ({
      isDialogVisible: ref(false),
      editSession: ref(),
      dialogProps: ref({}),
      isCompactDialog: ref(false),
      handleRecordClick: vi.fn(),
      closeDialog: vi.fn(),
    }),
  };
});
vi.mock('@/composable/window-breakpoints', async (importOriginal) => {
  const { ref } = await import('vue');
  return {
    ...(await importOriginal<typeof import('@/composable/window-breakpoints')>()),
    useWindowBreakpoints: () => ref(true),
  };
});
vi.mock('@/composable/virtualized-infinite-scroll', async () => {
  const { ref } = await import('vue');
  return {
    useVirtualizedInfiniteScroll: (options: { fetchNextPage: () => Promise<void> }) => {
      virtualScrollInput(options.fetchNextPage);
      return { virtualRows: ref([]), totalSize: ref(0) };
    },
  };
});
vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal<typeof import('vue-router')>()),
  useRoute: () => ({ query: { from: '2026-11-01', to: '2026-11-30' } }),
}));

const cleanups: (() => void)[] = [];
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  localStorage.removeItem('optimizations:transfers:ai-review');
  vi.resetAllMocks();
});

const id = (suffix: number) => `00000000-0000-0000-0000-${String(suffix).padStart(12, '0')}` as RecordId;
const makeItem = (index: number): BulkTransferScanItem => ({
  expense: buildSystemExpenseTransaction({ id: id(index) }),
  matches: [{ transaction: buildSystemIncomeTransaction({ id: id(index + 10) }), confidence: 62 }],
});

it('renders the applied scan, page error and compact rescan transitions without owning scan requests', async () => {
  localStorage.removeItem('optimizations:transfers:ai-review');
  const full = Promise.withResolvers<BulkTransferScanResponse>();
  const ai = Promise.withResolvers<BulkTransferScanResponse>();
  vi.mocked(bulkScanTransferRecommendations)
    .mockReturnValueOnce(full.promise)
    .mockRejectedValueOnce(new Error('Synthetic page response failure'))
    .mockResolvedValueOnce({ total: 2, items: [makeItem(2)] })
    .mockReturnValueOnce(ai.promise);
  const expected = {
    from: startOfDay(parseISO('2026-11-01')).toISOString(),
    to: endOfDay(parseISO('2026-11-30')).toISOString(),
    includeOutOfWallet: false,
  };

  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false, gcTime: 0 } } });
  const wrapper = mount(TransferReviewPage, {
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient }],
        createI18n({
          legacy: false,
          locale: 'en-US',
          missingWarn: false,
          messages: { 'en-US': { optimizations: { transferSuggestions: { appliedPeriod: '{from} through {to}' } } } },
        }),
      ],
      stubs: {
        ScanControls: true,
        OptimizationHelp: true,
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
        ResponsiveDialog: true,
        RouterLink: true,
        ExpenseListItem: true,
        SuggestionsPanel: true,
        TransactionDetailsModal: {
          emits: ['committed'],
          template: '<button data-test-commit @click="$emit(\'committed\')">Test commit notification</button>',
        },
      },
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  const byText = (text: string) => {
    const button = wrapper.findAll('button').find((candidate) => candidate.text() === text);
    if (!button) throw new Error(`Missing action ${text}`);
    return button;
  };

  expect(bulkScanTransferRecommendations).toHaveBeenNthCalledWith(1, {
    ...expected,
    aiReview: false,
    offset: 0,
    limit: 20,
  });
  expect(wrapper.text()).toContain('optimizations.transferSuggestions.scanning');
  expect(wrapper.text()).not.toContain('potentialTransfersFound');
  full.resolve({ total: 2, items: [makeItem(1)] });
  await flushPromises();
  expect(wrapper.text()).toContain('Nov 1, 2026 through Nov 30, 2026');
  expect(wrapper.text()).toContain('2 optimizations.transferSuggestions.potentialTransfersFound');

  const triggerScroll = virtualScrollInput.mock.calls[0]?.[0] as (() => Promise<void>) | undefined;
  expect(triggerScroll).toBeTypeOf('function');
  await triggerScroll?.();
  await flushPromises();
  expect(wrapper.get('[role="status"]').text()).toBe('optimizations.transferSuggestions.notifications.loadError');
  await byText('common.actions.retry').trigger('click');
  await flushPromises();
  expect(bulkScanTransferRecommendations).toHaveBeenNthCalledWith(3, {
    ...expected,
    aiReview: false,
    offset: 1,
    limit: 20,
  });
  expect(wrapper.find('[role="status"]').exists()).toBe(false);

  const compactRescan = wrapper
    .findAll('button')
    .find(
      (button) =>
        button.classes().includes('-my-1') && button.text() === 'optimizations.transferSuggestions.aiReview.rescanHint',
    );
  expect(compactRescan).toBeDefined();
  await compactRescan?.trigger('click');
  expect(bulkScanTransferRecommendations).toHaveBeenNthCalledWith(4, {
    ...expected,
    aiReview: true,
    offset: 0,
    limit: 20,
  });
  ai.resolve({ total: 1, items: [makeItem(3)] });
  await flushPromises();
  expect(wrapper.text()).toContain('1 optimizations.transferSuggestions.potentialTransfersFound');
  expect(wrapper.text()).not.toContain('optimizations.transferSuggestions.aiReview.rescanHint');

  await wrapper.get('[data-test-commit]').trigger('click');
  expect(wrapper.get('[role="status"]').text()).toBe('optimizations.transferSuggestions.resultsNeedRefresh');
  expect(bulkScanTransferRecommendations).toHaveBeenCalledTimes(4);
  expect(linkTransactions).not.toHaveBeenCalled();
  expect(dismissTransferSuggestion).not.toHaveBeenCalled();
});
