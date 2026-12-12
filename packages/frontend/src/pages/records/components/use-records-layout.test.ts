import type { UserSettingsSchema } from '@/api/user-settings';
import { mount } from '@vue/test-utils';
import { defineComponent, nextTick, ref } from 'vue';

import { useRecordsLayout } from './use-records-layout';

const patch = vi.hoisted(() => vi.fn());
let width = ref(0);
let coarse = ref(false);
let settings = ref<Partial<UserSettingsSchema>>({});
vi.mock('@vueuse/core', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@vueuse/core')>()),
  useElementSize: () => ({ width }),
  useMediaQuery: () => coarse,
}));
vi.mock('@/composable/data-queries/user-settings', () => ({
  useUserSettings: () => ({ data: settings, patch }),
}));

beforeEach(() => {
  width = ref(0);
  coarse = ref(false);
  settings = ref<Partial<UserSettingsSchema>>({});
  patch.mockReset();
});
afterEach(() => vi.unstubAllGlobals());

const setup = () => {
  let layout!: ReturnType<typeof useRecordsLayout>;
  const wrapper = mount(
    defineComponent({
      setup() {
        layout = useRecordsLayout();
        return () => null;
      },
    }),
  );
  return { layout, wrapper };
};

it('does not flash mobile before measurement and routes each view choice to its own setting', () => {
  const { layout, wrapper } = setup();
  try {
    expect(layout.isMobileMode.value).toBe(false);
    expect(layout.showDesktopToolbar.value).toBe(true);
    expect(layout.showTableCard.value).toBe(true);
    width.value = 671;
    expect(layout.activeView.value).toBe('list');
    expect(layout.showMobileLayout.value).toBe(true);
    expect(layout.showTableCard.value).toBe(false);
    layout.setActiveView('table');
    expect(patch).toHaveBeenLastCalledWith({ ui: { transactionsTable: { mobileView: 'table' } } });
    width.value = 672;
    expect(layout.showMobileLayout.value).toBe(false);
    layout.setActiveView('table');
    expect(patch).toHaveBeenCalledTimes(1);
    layout.setActiveView('list');
    expect(patch).toHaveBeenLastCalledWith({ ui: { transactionsTable: { desktopView: 'list' } } });
    expect(layout.showDesktopListLayout.value).toBe(true);
    layout.setAlwaysShowLockedCells(true);
    expect(layout.alwaysShowLockedCells.value).toBe(true);
    expect(patch).toHaveBeenLastCalledWith({ ui: { transactionsTable: { alwaysShowLockedCells: true } } });
  } finally {
    wrapper.unmount();
  }
});

it('opens table focus mode but lets an open dismissable layer consume Escape first', async () => {
  const { layout, wrapper } = setup();
  const overlay = document.createElement('div');
  overlay.setAttribute('data-dismissable-layer', '');
  overlay.dataset.state = 'open';
  document.body.append(overlay);
  try {
    width.value = 600;
    coarse.value = true;
    expect(layout.isTouchPointer.value).toBe(true);
    expect(layout.showTableCard.value).toBe(false);
    layout.enterFullscreen();
    expect(layout.isFullscreenMode.value).toBe(true);
    expect(layout.showTableCard.value).toBe(true);
    expect(layout.showMobileLayout.value).toBe(false);
    await nextTick();
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(layout.isFullscreenMode.value).toBe(true);
    overlay.dataset.state = 'closed';
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(layout.isFullscreenMode.value).toBe(false);
    expect(layout.showMobileLayout.value).toBe(true);
    expect(layout.showTableCard.value).toBe(false);
    expect(patch).not.toHaveBeenCalled();
  } finally {
    wrapper.unmount();
    overlay.remove();
  }
});
