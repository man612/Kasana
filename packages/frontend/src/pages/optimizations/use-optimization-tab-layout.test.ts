import { useElementSize } from '@vueuse/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';

import { useOptimizationTabLayout } from './use-optimization-tab-layout';

vi.mock('@vueuse/core', () => ({ useElementSize: vi.fn() }));

const width = ref(0);
beforeEach(() => {
  width.value = 0;
  vi.mocked(useElementSize).mockReturnValue({ width, height: ref(0), stop: () => {} });
});

describe('optimization tab layout', () => {
  it('uses measured page width with the original strict threshold and zero-width behavior', () => {
    const activeTab = ref('history');
    const { pageRef, isMobileMode } = useOptimizationTabLayout({ activeTab });
    expect(useElementSize).toHaveBeenCalledWith(pageRef);
    expect(isMobileMode.value).toBe(false);
    width.value = 671;
    expect(isMobileMode.value).toBe(true);
    width.value = 672;
    expect(isMobileMode.value).toBe(false);
    width.value = 900;
    expect(isMobileMode.value).toBe(false);
  });

  it('does not override the hidden attribute on inactive tabs and follows active changes', () => {
    const activeTab = ref<'history' | 'transactions'>('history');
    const { tabContentClass } = useOptimizationTabLayout({ activeTab });
    expect(tabContentClass({ tab: 'history' })).toBe('mt-3 flex min-h-0 flex-1 flex-col');
    expect(tabContentClass({ tab: 'transactions' })).toBe(undefined);
    activeTab.value = 'transactions';
    expect(tabContentClass({ tab: 'history' })).toBe(undefined);
    expect(tabContentClass({ tab: 'transactions' })).toBe('mt-3 flex min-h-0 flex-1 flex-col');
  });
});
