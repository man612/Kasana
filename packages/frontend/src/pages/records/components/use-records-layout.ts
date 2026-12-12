import type { TransactionsView } from '@/api/user-settings';
import { useElementSize, useEventListener, useMediaQuery } from '@vueuse/core';
import { computed, nextTick, ref } from 'vue';

import { useTransactionsView } from './use-transactions-view';

/** Coordinates viewport modes and view transitions, without owning filter or table state. */
export function useRecordsLayout() {
  // Mobile mode keys off the content container, not the viewport – the sidebar
  // eats ~300px, so viewport breakpoints would flip at the wrong widths.
  const MOBILE_MODE_MAX_WIDTH_PX = 672;
  const pageContentRef = ref<HTMLElement | null>(null);
  const { width: pageContentWidth } = useElementSize(pageContentRef);
  // Width is 0 until the first measurement – stay in desktop mode for that frame
  // so the page doesn't flash the mobile layout on wide screens.
  const isMobileMode = computed(() => pageContentWidth.value > 0 && pageContentWidth.value < MOBILE_MODE_MAX_WIDTH_PX);

  const { mobileView, setMobileView, desktopView, setDesktopView, alwaysShowLockedCells, setAlwaysShowLockedCells } =
    useTransactionsView();

  // User's preferred view for the current screen-size class. Drives both the
  // active layout and which setting the toggle writes back to.
  const activeView = computed<TransactionsView>(() => (isMobileMode.value ? mobileView.value : desktopView.value));
  // Interpolate the named content-card bounds when switching layout;
  // non-supporting browsers and reduced-motion users get an immediate update.
  const animateLayoutChange = (update: () => void) => {
    const start = (
      document as Document & {
        startViewTransition?: (callback: () => Promise<void>) => unknown;
      }
    ).startViewTransition;
    if (!start || window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      update();
      return;
    }
    start.call(document, async () => {
      update();
      await nextTick();
    });
  };
  const setActiveView = (view: TransactionsView) => {
    if (activeView.value === view) return;
    animateLayoutChange(() => {
      if (isMobileMode.value) setMobileView(view);
      else setDesktopView(view);
    });
  };

  // Mobile compact layout = view toggle + filters dialog + list/table card.
  const showMobileLayout = computed(() => !isFullscreenMode.value && isMobileMode.value);

  // Desktop list view restores the classic two-pane layout: a sticky sidebar of
  // the full FiltersPanel on the left, the transactions list on the right.
  const showDesktopListLayout = computed(
    () => !isFullscreenMode.value && !isMobileMode.value && desktopView.value === 'list',
  );

  // Desktop's inline filter row with the full table. The computed shields the
  // v-if'd block from vue-tsc narrowing `desktopView` to `'table'`, which would
  // make the toggle's `desktopView === 'list'` check unreachable.
  const showDesktopToolbar = computed(
    () => !isMobileMode.value && !isFullscreenMode.value && desktopView.value === 'table',
  );

  // Focus mode: a fixed-inset overlay that shows only the filters button and the
  // table, hiding the surrounding page chrome (app header, sidebar/toolbar, view
  // toggle) so the user can focus on reading rows.
  const isFullscreenMode = ref(false);
  // `pointer: coarse` flags touch input – used to hide the "Esc" hint on tablets
  // where pressing Esc isn't an option.
  const isTouchPointer = useMediaQuery('(pointer: coarse)');
  const enterFullscreen = () =>
    animateLayoutChange(() => {
      isFullscreenMode.value = true;
    });
  const exitFullscreen = () =>
    animateLayoutChange(() => {
      isFullscreenMode.value = false;
    });
  // An open reka layer (dialog, popover, select) takes Escape first. This listener is registered before any layer's
  // window listener, so the layer is still open here. Tooltip layers use other data-state values and don't block.
  useEventListener('keydown', (event: KeyboardEvent) => {
    if (
      event.key === 'Escape' &&
      isFullscreenMode.value &&
      !document.querySelector('[data-dismissable-layer][data-state="open"]')
    ) {
      exitFullscreen();
    }
  });

  // List view is unavailable in focus mode (which always shows the table); the
  // wrapping div otherwise stays as `contents` so the table card sits in the
  // page's flex flow.
  const showTableCard = computed(() => isFullscreenMode.value || activeView.value === 'table');

  return {
    pageContentRef,
    isMobileMode,
    desktopView,
    alwaysShowLockedCells,
    setAlwaysShowLockedCells,
    activeView,
    setActiveView,
    showMobileLayout,
    showDesktopListLayout,
    showDesktopToolbar,
    isFullscreenMode,
    isTouchPointer,
    enterFullscreen,
    exitFullscreen,
    showTableCard,
  };
}
