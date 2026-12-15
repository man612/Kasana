import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope, nextTick } from 'vue';

import { usePrimaryTouch } from './use-primary-touch';

describe('shared primary touch media query', () => {
  afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals(); });

  it('shares one reactive media listener and releases it after the last consumer', async () => {
    const media = new EventTarget() as EventTarget & { matches: boolean; media: string };
    media.matches = false;
    media.media = '(pointer: coarse)';
    const add = vi.spyOn(media, 'addEventListener');
    const remove = vi.spyOn(media, 'removeEventListener');
    const match = vi.fn(() => media as unknown as MediaQueryList);
    vi.stubGlobal('matchMedia', match);
    const a = effectScope();
    const b = effectScope();
    try {
      const first = a.run(usePrimaryTouch)!;
      const second = b.run(usePrimaryTouch)!;
      await nextTick();
      expect(first.value).toBe(false);
      expect(second).toBe(first);
      expect(match).toHaveBeenCalledTimes(1);
      expect(add.mock.calls.filter(([event]) => event === 'change')).toHaveLength(1);
      media.matches = true;
      media.dispatchEvent(Object.assign(new Event('change'), { matches: media.matches, media: media.media }));
      await nextTick();
      expect(first.value).toBe(true);
      expect(second.value).toBe(true);
      a.stop();
      expect(remove.mock.calls.filter(([event]) => event === 'change')).toHaveLength(0);
      media.matches = false;
      media.dispatchEvent(Object.assign(new Event('change'), { matches: media.matches, media: media.media }));
      await nextTick();
      expect(second.value).toBe(false);
      b.stop();
      expect(remove.mock.calls.filter(([event]) => event === 'change')).toHaveLength(1);
      const fresh = effectScope();
      try {
        expect(fresh.run(usePrimaryTouch)!.value).toBe(false);
        await nextTick();
        expect(match).toHaveBeenCalledTimes(2);
      } finally {
        fresh.stop();
      }
    } finally {
      a.stop();
      b.stop();
    }
  });
});
