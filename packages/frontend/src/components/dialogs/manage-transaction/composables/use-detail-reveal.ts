import { revealInScrollViewport } from '@/composable/reveal-in-scroll-viewport';
import { nextTick, onScopeDispose, ref, type Ref } from 'vue';

import type { MountableField } from './use-field-reveal';

/** Coordinates the detail picker close, field mount transition and scroll reveal.
 * The parent retains the actual template, focus targets and scroll container. */
export function useDetailReveal({ isMobileView }: { isMobileView: Readonly<Ref<boolean>> }) {
  const isAddDetailOpen = ref(false);
  let afterDetailClose: (() => void) | undefined;
  let optionalFieldToReveal: MountableField | undefined;
  let disposed = false;
  const frames = new Set<number>();

  const selectDetail = (onSelect: () => void) => {
    afterDetailClose = onSelect;
    isAddDetailOpen.value = false;
  };
  const restoreDetailFocus = (event: Event) => {
    const reveal = afterDetailClose;
    afterDetailClose = undefined;
    if (!reveal) return;
    if (!isMobileView.value) event.preventDefault();
    void nextTick(() => {
      if (!disposed) reveal();
    });
  };
  const onReveal = ({ field }: { field: MountableField }) => {
    optionalFieldToReveal = field;
  };
  // User scroll/pointer activity supersedes an automatic reveal that has not mounted yet.
  const cancelPendingReveal = () => {
    optionalFieldToReveal = undefined;
  };
  const revealOptionalField = (element: Element) => {
    if (disposed || !optionalFieldToReveal) return;
    const selector = `[data-optional-field="${optionalFieldToReveal}"]`;
    const field = element.matches(selector) ? element : element.querySelector(selector);
    if (!field) return;
    optionalFieldToReveal = undefined;
    const viewport = element.closest<HTMLElement>('.lajur-transaction-scroll');
    if (!viewport) return;
    const header = viewport.querySelector('[data-transaction-sticky-header]');
    const frame = requestAnimationFrame(() => {
      frames.delete(frame);
      if (disposed || !field.isConnected) return;
      const topInset = Math.max(
        0,
        (header?.getBoundingClientRect().bottom ?? 0) - viewport.getBoundingClientRect().top,
      );
      revealInScrollViewport({ target: field, viewport, topInset });
    });
    frames.add(frame);
  };

  onScopeDispose(() => {
    disposed = true;
    afterDetailClose = undefined;
    optionalFieldToReveal = undefined;
    for (const frame of frames) cancelAnimationFrame(frame);
    frames.clear();
  });

  return { isAddDetailOpen, selectDetail, restoreDetailFocus, onReveal, revealOptionalField, cancelPendingReveal };
}
