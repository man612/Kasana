import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { observeDialogHeight, springHeightState, springHeightFrames } from './animate-dialog-height';

type Notify = (height: number) => void;

let notify: Notify = () => {};
const disconnect = vi.fn();
const observe = vi.fn();

class FakeResizeObserver {
  constructor(callback: ResizeObserverCallback) {
    notify = (height: number) => {
      callback(
        [{ borderBoxSize: [{ blockSize: height }] } as unknown as ResizeObserverEntry],
        this as unknown as ResizeObserver,
      );
    };
  }

  observe = observe;
  disconnect = disconnect;
}

describe('dialog height transitions', () => {
  const originalResizeObserver = globalThis.ResizeObserver;
  const originalMatchMedia = window.matchMedia;

  beforeEach(() => {
    vi.clearAllMocks();
    vi.stubGlobal('ResizeObserver', FakeResizeObserver);
    window.matchMedia = vi.fn().mockReturnValue({ matches: false });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    window.matchMedia = originalMatchMedia;
    globalThis.ResizeObserver = originalResizeObserver;
  });

  function mountDialog() {
    const el = document.createElement('div');
    el.dataset.state = 'open';
    const cancel = vi.fn();
    const animate = vi.fn().mockImplementation((_frames: Keyframe[], _options: KeyframeAnimationOptions) => ({
      finished: new Promise<void>(() => {}),
      cancel,
    }));
    Object.defineProperty(el, 'animate', { value: animate });
    const cleanup = observeDialogHeight(el);
    return { el, animate, cancel, cleanup };
  }

  it('only animates subsequent meaningful height changes, not initial mount', () => {
    const { animate, cleanup } = mountDialog();
    expect(observe).toHaveBeenCalled();
    notify(300);
    notify(302);
    expect(animate).not.toHaveBeenCalled();
    notify(380);
    expect(animate).toHaveBeenCalledOnce();
    expect(animate.mock.calls[0]![0][0].height).toBe('302px');
    expect(animate.mock.calls[0]![0].at(-1).height).toBe('380px');
    cleanup();
    expect(disconnect).toHaveBeenCalledOnce();
  });

  it('avoids animating height when reduced-motion is requested', () => {
    vi.mocked(window.matchMedia).mockReturnValue({ matches: true } as MediaQueryList);
    const { animate, cleanup } = mountDialog();
    notify(300);
    notify(380);
    expect(animate).not.toHaveBeenCalled();
    cleanup();
  });

  it('allows a large resize only after the dialog opens', () => {
    const { el, animate, cleanup } = mountDialog();
    el.dataset.state = 'closed';
    notify(240);
    notify(270);
    expect(animate).not.toHaveBeenCalled();
    el.dataset.state = 'open';
    notify(700);
    expect(animate.mock.calls[0]![0][0].height).toBe('270px');
    expect(animate.mock.calls[0]![0].at(-1).height).toBe('700px');
    cleanup();
  });

  it('cancels an active resize when the keyboard resizes the viewport', () => {
    const { el, animate, cancel, cleanup } = mountDialog();
    notify(300);
    notify(380);
    el.setAttribute('data-keyboard-resize', '');
    notify(220);
    expect(cancel).toHaveBeenCalledOnce();
    el.removeAttribute('data-keyboard-resize');
    notify(380);
    expect(animate).toHaveBeenCalledOnce();
    cleanup();
  });

  it('uses sizes seen during the entrance as the baseline without starting a resize animation', () => {
    const { el, animate, cleanup } = mountDialog();
    const getAnimations = vi.fn().mockReturnValue([{ animationName: 'enter', playState: 'running' }]);
    Object.defineProperty(el, 'getAnimations', { value: getAnimations });
    notify(240);
    notify(330);
    expect(animate).not.toHaveBeenCalled();

    getAnimations.mockReturnValue([]);
    notify(390);
    expect(animate.mock.calls[0]![0][0].height).toBe('330px');
    expect(animate.mock.calls[0]![0].at(-1).height).toBe('390px');
    cleanup();
  });
});

describe('height spring', () => {
  it('starts from the exact position and velocity and settles without bounce from rest', () => {
    expect(springHeightState(200, 400, 0, 0)).toEqual({height: 200, velocity: 0});
    const { frames, duration } = springHeightFrames(200, 400);
    expect(frames[0]?.height).toBe('200px');
    expect(frames.at(-1)?.height).toBe('400px');
    expect(duration).toBeLessThan(0.6);
    const values = frames.map(f => Number.parseFloat(f.height));
    expect(values.every((v, i) => i === 0 || v >= values[i - 1]!)).toBe(true);
  });
  it('carries momentum across a target reversal', () => {
    const moving = springHeightState(200, 400, 0, 0.07);
    const next = springHeightState(moving.height, 160, moving.velocity, 0);
    expect(next.height).toBeCloseTo(moving.height);
    expect(next.velocity).toBeCloseTo(moving.velocity);
    expect(springHeightFrames(moving.height, 160, moving.velocity).frames.at(-1)?.height).toBe('160px');
  });
});