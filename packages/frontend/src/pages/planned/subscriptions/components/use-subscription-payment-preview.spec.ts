import { describe, expect, it, vi } from 'vitest';
import { effectScope, ref } from 'vue';

import { useSubscriptionPaymentPreview } from './use-subscription-payment-preview';

function setup() {
  const scope = effectScope();
  const context = ref('/subscriptions/a:user-a');
  const onContextChange = vi.fn();
  const onError = vi.fn();
  const flow = scope.run(() => useSubscriptionPaymentPreview({ context, onContextChange }))!;
  return { scope, context, onContextChange, onError, flow };
}

describe('subscription payment preview ownership', () => {
  it('rejects a duplicate while preserving the current preview', async () => {
    const s = setup();
    const deferred = Promise.withResolvers<string>();
    const request = vi.fn(() => deferred.promise);
    const first = s.flow.load({ request, onError: s.onError });
    await expect(s.flow.load({ request, onError: s.onError })).resolves.toBeNull();
    expect(request).toHaveBeenCalledTimes(1);
    deferred.resolve('first');
    await expect(first).resolves.toMatchObject({ preview: 'first' });
    expect(s.flow.isPreviewLoading.value).toBe(false);
    s.scope.stop();
  });

  it('drops an A → B → A response without clearing the newer preview', async () => {
    const s = setup();
    const stale = Promise.withResolvers<string>();
    const current = Promise.withResolvers<string>();
    const first = s.flow.load({ request: () => stale.promise, onError: s.onError });
    s.context.value = '/subscriptions/b:user-b';
    s.context.value = '/subscriptions/a:user-a';
    const second = s.flow.load({ request: () => current.promise, onError: s.onError });
    stale.resolve('stale');
    await expect(first).resolves.toBeNull();
    expect(s.flow.isPreviewLoading.value).toBe(true);
    expect(s.onContextChange).toHaveBeenCalledTimes(2);
    current.resolve('current');
    await expect(second).resolves.toMatchObject({ preview: 'current' });
    expect(s.flow.isPreviewLoading.value).toBe(false);
    s.scope.stop();
  });

  it('revalidates the result at consumption after a microtask changes scope', async () => {
    const s = setup();
    const ready = await s.flow.load({ request: () => Promise.resolve('loaded'), onError: s.onError });
    expect(ready?.isCurrent()).toBe(true);
    s.context.value = '/subscriptions/b:user-a';
    expect(ready?.isCurrent()).toBe(false);
    s.scope.stop();
  });

  it('preserves current error fallback but ignores a failure after disposal', async () => {
    const s = setup();
    const error = new Error('unavailable');
    await expect(s.flow.load({ request: () => Promise.reject(error), onError: s.onError })).resolves.toMatchObject({
      preview: null,
    });
    expect(s.onError).toHaveBeenCalledExactlyOnceWith(error);
    const late = Promise.withResolvers<string>();
    const stale = s.flow.load({ request: () => late.promise, onError: s.onError });
    s.scope.stop();
    late.reject(new Error('disposed'));
    await expect(stale).resolves.toBeNull();
    expect(s.onError).toHaveBeenCalledTimes(1);
  });
});
