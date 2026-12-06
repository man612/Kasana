import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope, nextTick, ref } from 'vue';

import { useDetailReveal } from './use-detail-reveal';

const { reveal } = vi.hoisted(() => ({ reveal: vi.fn() }));
vi.mock('@/composable/reveal-in-scroll-viewport', () => ({ revealInScrollViewport: reveal }));

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.clearAllMocks();
  vi.unstubAllGlobals();
});

function setup(mobile = false) {
  const scope = effectScope();
  cleanup.push(() => scope.stop());
  const frames = new Map<number, FrameRequestCallback>();
  let id = 0;
  vi.stubGlobal('requestAnimationFrame', (fn: FrameRequestCallback) => {
    frames.set(++id, fn);
    return id;
  });
  vi.stubGlobal('cancelAnimationFrame', (frame: number) => frames.delete(frame));
  const state = scope.run(() => useDetailReveal({ isMobileView: ref(mobile) }))!;
  const viewport = document.createElement('div');
  viewport.className = 'lajur-transaction-scroll';
  const header = document.createElement('div');
  header.setAttribute('data-transaction-sticky-header', '');
  const field = document.createElement('div');
  field.dataset.optionalField = 'tags';
  viewport.append(header, field);
  document.body.append(viewport);
  cleanup.push(() => viewport.remove());
  const tick = () => {
    const callbacks = [...frames.values()];
    frames.clear();
    callbacks.forEach((fn) => fn(0));
  };
  return { scope, ...state, frames, viewport, header, field, tick };
}

describe('optional detail reveal lifecycle', () => {
  it.each([false, true])(
    'defers selection until picker close and preserves mobile focus behavior (%s)',
    async (mobile) => {
      const s = setup(mobile);
      const select = vi.fn();
      const event = new Event('close', { cancelable: true });
      s.isAddDetailOpen.value = true;
      s.selectDetail(select);
      expect(s.isAddDetailOpen.value).toBe(false);
      expect(select).not.toHaveBeenCalled();
      s.restoreDetailFocus(event);
      expect(event.defaultPrevented).toBe(!mobile);
      expect(select).not.toHaveBeenCalled();
      await nextTick();
      expect(select).toHaveBeenCalledTimes(1);
      s.restoreDetailFocus(new Event('close'));
      await nextTick();
      expect(select).toHaveBeenCalledTimes(1);
    },
  );

  it('reveals only the requested field after its transition, with the sticky header inset', () => {
    const s = setup();
    vi.spyOn(s.header, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 10, 100, 45));
    vi.spyOn(s.viewport, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 10, 100, 200));
    s.onReveal({ field: 'tags' });
    s.revealOptionalField(s.header);
    expect(s.frames.size).toBe(0);
    s.revealOptionalField(s.field);
    s.revealOptionalField(s.field);
    expect(s.frames.size).toBe(1);
    s.tick();
    expect(reveal).toHaveBeenCalledExactlyOnceWith({ target: s.field, viewport: s.viewport, topInset: 45 });
  });

  it('cancels a pending reveal on user interaction and permits the next explicit reveal', () => {
    const s = setup();
    s.onReveal({ field: 'tags' });
    s.cancelPendingReveal();
    s.revealOptionalField(s.field);
    s.tick();
    expect(s.frames.size).toBe(0);
    expect(reveal).not.toHaveBeenCalled();

    s.onReveal({ field: 'tags' });
    s.revealOptionalField(s.field);
    s.tick();
    expect(reveal).toHaveBeenCalledTimes(1);
  });

  it('cancels both pending selection and scroll work when the entry is discarded', async () => {
    const s = setup();
    const select = vi.fn();
    s.selectDetail(select);
    s.restoreDetailFocus(new Event('close'));
    s.onReveal({ field: 'tags' });
    s.revealOptionalField(s.field);
    expect(s.frames.size).toBe(1);
    s.scope.stop();
    expect(s.frames.size).toBe(0);
    await nextTick();
    s.tick();
    expect(select).not.toHaveBeenCalled();
    expect(reveal).not.toHaveBeenCalled();
  });
});
