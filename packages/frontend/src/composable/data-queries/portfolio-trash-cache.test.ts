import { deletePortfolio, restorePortfolio } from '@/api/portfolios';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import type { PortfolioModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';

import { useDeletePortfolio, useRestorePortfolio } from './portfolios';

vi.mock('@/api/portfolios', () => ({
  createPortfolio: vi.fn(),
  deletePortfolio: vi.fn(),
  getDeletedPortfolios: vi.fn(),
  getPortfolio: vi.fn(),
  getPortfolios: vi.fn(),
  restorePortfolio: vi.fn(),
  updatePortfolio: vi.fn(),
}));

const portfolioId = 'synthetic-portfolio';
const queryKeys = [
  [...VUE_QUERY_CACHE_KEYS.portfoliosList, 'owned'],
  [...VUE_QUERY_CACHE_KEYS.portfoliosTrashList, 'owned'],
  VUE_QUERY_CACHE_KEYS.portfolioSummaries,
];
const unaffected = [...VUE_QUERY_CACHE_KEYS.holdingsList, portfolioId];

beforeEach(() => {
  vi.resetAllMocks();
});

function mountMutation(useAction: typeof useDeletePortfolio | typeof useRestorePortfolio) {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  [...queryKeys, unaffected].forEach((key) => queryClient.setQueryData(key, 'seed'));
  let action!: ReturnType<typeof useAction>;
  const wrapper = mount(
    defineComponent({
      setup() {
        action = useAction();
        return () => null;
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  );
  return { action, queryClient, dispose: () => wrapper.unmount() };
}

describe.each([
  { verb: 'soft-delete', useAction: useDeletePortfolio, api: vi.mocked(deletePortfolio) },
  { verb: 'restore', useAction: useRestorePortfolio, api: vi.mocked(restorePortfolio) },
])('$verb portfolio cache scope', ({ verb, useAction, api }) => {
  it('invalidates only the three lifecycle prefixes after the matching API action', async () => {
    if (verb === 'restore') vi.mocked(restorePortfolio).mockResolvedValue({ id: portfolioId } as PortfolioModel);
    else vi.mocked(deletePortfolio).mockResolvedValue(undefined);

    const state = mountMutation(useAction);
    try {
      await state.action.mutateAsync(portfolioId);
      expect(api).toHaveBeenCalledExactlyOnceWith({ portfolioId });
      for (const key of queryKeys) {
        expect(state.queryClient.getQueryState(key)?.isInvalidated).toBe(true);
      }
      expect(state.queryClient.getQueryState(unaffected)?.isInvalidated).toBe(false);
    } finally {
      state.dispose();
    }
  });

  it('does not invalidate any portfolio prefix on a rejected write', async () => {
    const failed = new Error('synthetic failure');
    api.mockRejectedValue(failed);
    const state = mountMutation(useAction);
    try {
      await expect(state.action.mutateAsync(portfolioId)).rejects.toBe(failed);
      expect(api).toHaveBeenCalledExactlyOnceWith({ portfolioId });
      for (const key of [...queryKeys, unaffected]) {
        expect(state.queryClient.getQueryState(key)?.isInvalidated).toBe(false);
      }
    } finally {
      state.dispose();
    }
  });
});
