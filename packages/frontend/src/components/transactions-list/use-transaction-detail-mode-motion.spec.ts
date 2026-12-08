import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope, ref } from 'vue';

import { focusEnteredTransactionPanel, useTransactionDetailModeMotion } from './use-transaction-detail-mode-motion';

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function setup() {
  const element = document.createElement('div');
  element.style.height = '100px';
  element.style.setProperty('--kasana-motion-normal', '140ms');
  element.style.setProperty('--kasana-motion-ease', 'ease');
  document.body.append(element);
  Object.defineProperty(element, 'offsetHeight', { configurable: true, value: 180 });
  const cancel = vi.fn();
  const animate = vi.fn(() => ({ cancel, finished: new Promise<void>(() => {}) }));
  Object.defineProperty(element, 'animate', { configurable: true, value: animate });
  const reduce = ref(false);
  vi.stubGlobal('matchMedia', () => ({ matches: reduce.value }));
  const scope = effectScope();
  const open = ref(true);
  const body = ref<HTMLElement | null>(element);
  const state = scope.run(() => useTransactionDetailModeMotion({ body, open }))!;
  cleanup.push(
    () => scope.stop(),
    () => element.remove(),
  );
  return { ...state, element, scope, open, reduce, animate, cancel };
}

describe('transaction detail mode height', () => {
  it('releases the hold before measuring, preserves the motion tokens and cancels on disposal', () => {
    const s = setup();
    s.prepareModeHeight();
    expect(s.element.style.height).toBe('100px');
    s.animateModeHeight();
    expect(s.element.style.height).toBe('');
    expect(s.animate).toHaveBeenCalledExactlyOnceWith([{ height: '100px' }, { height: '180px' }], {
      duration: 140,
      easing: 'ease',
    });
    s.scope.stop();
    expect(s.cancel).toHaveBeenCalledTimes(1);
  });

  it('releases a held height without animating when the dialog closes or reduced motion changes', () => {
    const s = setup();
    s.prepareModeHeight();
    s.reduce.value = true;
    s.animateModeHeight();
    expect(s.element.style.height).toBe('');
    expect(s.animate).not.toHaveBeenCalled();
    s.reduce.value = false;
    s.element.style.height = '100px';
    s.prepareModeHeight();
    s.open.value = false;
    s.animateModeHeight();
    expect(s.element.style.height).toBe('');
    expect(s.animate).not.toHaveBeenCalled();
  });

  it('clears a hold on scope disposal even if the next panel never enters', () => {
    const s = setup();
    s.prepareModeHeight();
    s.scope.stop();
    expect(s.element.style.height).toBe('');
    expect(s.animate).not.toHaveBeenCalled();
  });
});

describe('transaction detail enter focus', () => {
  const panelWithControls = () => {
    const surface = document.createElement('section');
    const panel = document.createElement('section');
    const heading = document.createElement('p');
    heading.setAttribute('data-transaction-heading', '');
    heading.tabIndex = -1;
    const button = document.createElement('button');
    panel.append(heading, button);
    surface.append(panel);
    document.body.append(surface);
    cleanup.push(() => surface.remove());
    return { surface, panel, heading, button };
  };

  it('focuses the entering heading when focus has not reached the panel', () => {
    const { surface, panel, heading } = panelWithControls();
    surface.tabIndex = -1;
    surface.focus();
    focusEnteredTransactionPanel(panel);
    expect(document.activeElement).toBe(heading);
  });

  it('does not move focus from a control intentionally focused before the transition ends', () => {
    const { panel, button } = panelWithControls();
    button.focus();
    focusEnteredTransactionPanel(panel);
    expect(document.activeElement).toBe(button);
  });

  it('does not steal focus from an already open portalled picker', () => {
    const { panel } = panelWithControls();
    const picker = document.createElement('div');
    picker.setAttribute('data-lajur-overlay-layer', 'open');
    picker.setAttribute('data-lajur-nested-overlay', '');
    const search = document.createElement('input');
    picker.append(search);
    document.body.append(picker);
    cleanup.push(() => picker.remove());
    search.focus();
    focusEnteredTransactionPanel(panel);
    expect(document.activeElement).toBe(search);
  });
});
