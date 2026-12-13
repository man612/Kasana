import { afterEach, describe, expect, it, vi } from 'vitest';

import { useSubscriptionSummaryEditors } from './use-subscription-summary-editors';

const visibleButton = () => {
  const button = document.createElement('button');
  Object.defineProperty(button, 'getClientRects', { configurable: true, value: () => [new DOMRect(0, 0, 25, 25)] });
  document.body.append(button);
  return button;
};

afterEach(() => {
  document.body.replaceChildren();
  vi.restoreAllMocks();
});

describe('subscription summary editors', () => {
  it('restores the original native opener only after its close and does not scroll', () => {
    const editors = useSubscriptionSummaryEditors();
    const opener = visibleButton();
    const focus = vi.spyOn(opener, 'focus');
    const event = new Event('closeAutoFocus', { cancelable: true });
    editors.openSummaryEditor('basics', opener);

    editors.restoreSummaryEditorFocus('basics', event);
    expect(focus).not.toHaveBeenCalled();
    expect(event.defaultPrevented).toBe(false);

    editors.isBasicsEditorOpen.value = false;
    editors.restoreSummaryEditorFocus('basics', event);
    expect(event.defaultPrevented).toBe(true);
    expect(focus).toHaveBeenCalledExactlyOnceWith({ preventScroll: true });
    expect(document.activeElement).toBe(opener);
    editors.restoreSummaryEditorFocus('basics', new Event('closeAutoFocus'));
    expect(focus).toHaveBeenCalledTimes(1);
  });

  it.each(['inert', 'disabled', 'disconnected', 'hidden', 'another editor', 'route reset'] as const)(
    'does not steal focus after %s',
    (caseName) => {
      const editors = useSubscriptionSummaryEditors();
      const opener = visibleButton();
      const focus = vi.spyOn(opener, 'focus');
      const event = new Event('closeAutoFocus', { cancelable: true });
      editors.openSummaryEditor('schedule', opener);
      editors.isScheduleEditorOpen.value = false;

      switch (caseName) {
        case 'inert': {
          const host = document.createElement('div');
          host.setAttribute('inert', '');
          document.body.append(host);
          host.append(opener);
          break;
        }
        case 'disabled':
          opener.disabled = true;
          break;
        case 'disconnected':
          opener.remove();
          break;
        case 'hidden':
          Object.defineProperty(opener, 'getClientRects', { value: () => [] });
          break;
        case 'another editor':
          editors.openSummaryEditor('organize', visibleButton());
          break;
        case 'route reset':
          editors.resetSummaryEditors();
          expect(editors.isScheduleEditorOpen.value).toBe(false);
          expect(editors.isOrganizeEditorOpen.value).toBe(false);
          break;
      }
      editors.restoreSummaryEditorFocus('schedule', event);
      expect(event.defaultPrevented).toBe(false);
      expect(focus).not.toHaveBeenCalled();
    },
  );
});
