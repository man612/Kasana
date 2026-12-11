import { useElementSize, useLocalStorage } from '@vueuse/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { useSectionNavigationLayout } from './use-section-navigation-layout';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from './window-breakpoints';

vi.mock('@vueuse/core', async () => {
  const { ref } = await import('vue');
  return {
    useElementSize: vi.fn(() => ({ width: ref(0), height: ref(0), stop: vi.fn() })),
    useLocalStorage: vi.fn((_key: string, initial: boolean) => ref(initial)),
  };
});

vi.mock('./window-breakpoints', async () => {
  const { ref } = await import('vue');
  return {
    CUSTOM_BREAKPOINTS: { uiMobile: 767, uiDesktop: 1024 },
    useWindowBreakpoints: vi.fn(() => ref(false)),
  };
});

const wideHeight = 'max-h-[calc(100dvh-var(--header-height)-2rem)]';

beforeEach(() => {
  vi.clearAllMocks();
});

describe('section navigation layout', () => {
  it('passes the same element ref to measurement and preserves the initial compact state', () => {
    const layout = useSectionNavigationLayout({ storageKey: 'analytics-sidebar-collapsed' });
    expect(layout.containerRef.value).toBeNull();
    expect(useElementSize).toHaveBeenCalledExactlyOnceWith(layout.containerRef);
    expect(useWindowBreakpoints).toHaveBeenCalledExactlyOnceWith(CUSTOM_BREAKPOINTS.uiMobile, { wait: 50 });
    expect(layout.isMobileView).toBe(vi.mocked(useWindowBreakpoints).mock.results[0]!.value);
    expect(layout.isMobileView.value).toBe(false);
    expect(layout.isCompactLayout.value).toBe(true);
    expect(layout.navMaxHeight.value).toBe('');
    expect(layout.isCollapsed.value).toBe(false);
  });

  it('uses measured container width, including the exact 920px boundary and resize back', () => {
    const layout = useSectionNavigationLayout({ storageKey: 'settings-sidebar-collapsed' });
    const width = vi.mocked(useElementSize).mock.results[0]!.value.width;
    for (const [size, compact] of [
      [919, true],
      [920, false],
      [1440, false],
      [390, true],
    ] as const) {
      width.value = size;
      expect(layout.isCompactLayout.value).toBe(compact);
      expect(layout.navMaxHeight.value).toBe(compact ? '' : wideHeight);
      expect(layout.isMobileView.value).toBe(false);
    }
  });

  it('keeps independent caller-owned measurements and collapse keys through compact/wide changes', () => {
    const analytics = useSectionNavigationLayout({ storageKey: 'analytics-sidebar-collapsed' });
    const settings = useSectionNavigationLayout({ storageKey: 'settings-sidebar-collapsed' });
    expect(useLocalStorage).toHaveBeenNthCalledWith(1, 'analytics-sidebar-collapsed', false);
    expect(useLocalStorage).toHaveBeenNthCalledWith(2, 'settings-sidebar-collapsed', false);
    expect(analytics.containerRef).not.toBe(settings.containerRef);
    expect(analytics.isCollapsed).not.toBe(settings.isCollapsed);
    const analyticsWidth = vi.mocked(useElementSize).mock.results[0]!.value.width;
    const settingsWidth = vi.mocked(useElementSize).mock.results[1]!.value.width;
    analyticsWidth.value = 920;
    settingsWidth.value = 919;
    analytics.isCollapsed.value = true;
    expect(analytics.isCompactLayout.value).toBe(false);
    expect(settings.isCompactLayout.value).toBe(true);
    expect(settings.isCollapsed.value).toBe(false);
    analyticsWidth.value = 390;
    expect(analytics.isCompactLayout.value).toBe(true);
    expect(analytics.isCollapsed.value).toBe(true);
    analyticsWidth.value = 920;
    expect(analytics.isCollapsed.value).toBe(true);
    expect(settings.navMaxHeight.value).toBe('');
  });
});
