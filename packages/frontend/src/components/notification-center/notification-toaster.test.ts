import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick } from 'vue';
import { toast } from 'vue-sonner';

import NotificationToaster from './notification-toaster.vue';
import { registerToast, unregisterToast } from './toast-timers';

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key: string) => key }) }));

// Keep the real wrapper, stack motion, DOM observers, and timer registry. This
// fixture supplies only the list, focus target, and dismiss hook Sonner owns.
vi.mock('vue-sonner', () => ({
  toast: { dismiss: vi.fn() },
  Toaster: defineComponent({
    props: { expand: Boolean, containerAriaLabel: String },
    setup: (props) => () =>
      h(
        'ol',
        {
          'data-sonner-toaster': '',
          'data-expanded': String(props.expand),
          'aria-label': props.containerAriaLabel,
        },
        [h('li', { 'data-sonner-toast': '' }, [h('button', { type: 'button' }, 'Dismiss')])],
      ),
  }),
}));

const mountToaster = () => mount(NotificationToaster, { attachTo: document.body });

function dispatchPointer({
  target,
  type,
  pointerType = 'mouse',
  pointerId = 1,
  x = 50,
  y = 50,
}: {
  target: Element;
  type: string;
  pointerType?: 'mouse' | 'touch';
  pointerId?: number;
  x?: number;
  y?: number;
}) {
  const event = new MouseEvent(type, { bubbles: true, clientX: x, clientY: y });
  Object.defineProperties(event, { pointerType: { value: pointerType }, pointerId: { value: pointerId } });
  target.dispatchEvent(event);
}

describe('NotificationToaster stack interaction', () => {
  const toastId = 'synthetic-toast';
  const durationMs = 400;
  let hidden: boolean;
  let wrapper: ReturnType<typeof mountToaster> | null;
  let list: HTMLElement;
  let card: HTMLElement;
  let dismiss: HTMLButtonElement;
  let outside: HTMLButtonElement;

  beforeEach(() => {
    vi.useFakeTimers();
    hidden = false;
    vi.spyOn(document, 'hidden', 'get').mockImplementation(() => hidden);

    wrapper = mountToaster();
    const root = wrapper.get('ol[data-sonner-toaster]');
    list = root.element as HTMLElement;
    card = root.get('li[data-sonner-toast]').element as HTMLElement;
    dismiss = root.get('button').element as HTMLButtonElement;
    card.getBoundingClientRect = () => new DOMRect(10, 10, 80, 80);

    outside = document.createElement('button');
    document.body.append(outside);
    registerToast({ id: toastId, durationMs });
  });

  afterEach(() => {
    wrapper?.unmount();
    outside.remove();
    unregisterToast({ id: toastId });
    vi.clearAllMocks();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('keeps pointer grace and nested keyboard focus held until the last reader leaves', async () => {
    expect(list.getAttribute('aria-label')).toBe('notifications.containerAriaLabel');
    vi.advanceTimersByTime(250);
    dispatchPointer({ target: card, type: 'pointerover' });
    await nextTick();
    expect(list.dataset.expanded).toBe('true');

    // Capture during swipe can emit pointerout with a null relatedTarget. The
    // grace area still contains x=100 even though the toast ends at x=90.
    dispatchPointer({ target: card, type: 'pointerout', x: 100 });
    dismiss.focus();
    dispatchPointer({ target: outside, type: 'pointermove', x: 200 });
    vi.advanceTimersByTime(durationMs * 2);
    await nextTick();
    expect(list.dataset.expanded).toBe('true');
    expect(toast.dismiss).not.toHaveBeenCalled();

    outside.focus();
    await vi.advanceTimersByTimeAsync(0);
    await nextTick();
    expect(list.dataset.expanded).toBe('false');
    vi.advanceTimersByTime(durationMs - 1);
    expect(toast.dismiss).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(toast.dismiss).toHaveBeenCalledExactlyOnceWith(toastId);
  });

  it('ignores touch hover and a stray pointer release, then restarts only when visible', async () => {
    dispatchPointer({ target: card, type: 'pointerover', pointerType: 'touch' });
    await nextTick();
    expect(list.dataset.expanded).toBe('false');

    dispatchPointer({ target: card, type: 'pointerdown', pointerType: 'touch', pointerId: 7 });
    dispatchPointer({ target: card, type: 'pointerup', pointerType: 'touch', pointerId: 8 });
    vi.advanceTimersByTime(durationMs * 2);
    expect(toast.dismiss).not.toHaveBeenCalled();

    hidden = true;
    document.dispatchEvent(new Event('visibilitychange'));
    dispatchPointer({ target: card, type: 'pointercancel', pointerType: 'touch', pointerId: 7 });
    vi.advanceTimersByTime(durationMs * 2);
    expect(toast.dismiss).not.toHaveBeenCalled();

    hidden = false;
    document.dispatchEvent(new Event('visibilitychange'));
    vi.advanceTimersByTime(durationMs - 1);
    expect(toast.dismiss).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(toast.dismiss).toHaveBeenCalledExactlyOnceWith(toastId);
  });

  it('collapses an emptied stack and does not retain a hold or listener after unmount', async () => {
    dispatchPointer({ target: card, type: 'pointerover' });
    await nextTick();
    expect(list.dataset.expanded).toBe('true');
    card.remove();
    await nextTick();
    await nextTick();
    expect(list.dataset.expanded).toBe('false');

    list.append(card);
    dismiss.focus();
    outside.focus();
    wrapper?.unmount();
    wrapper = null;

    // A remaining delegated pointer listener would still recognize this
    // connected list and take back the global hold.
    const orphan = document.createElement('ol');
    orphan.setAttribute('data-sonner-toaster', '');
    orphan.append(card);
    document.body.append(orphan);
    try {
      dispatchPointer({ target: card, type: 'pointerover' });
      vi.advanceTimersByTime(durationMs - 1);
      expect(toast.dismiss).not.toHaveBeenCalled();
      vi.advanceTimersByTime(1);
      expect(toast.dismiss).toHaveBeenCalledExactlyOnceWith(toastId);
    } finally {
      orphan.remove();
    }
  });
});
