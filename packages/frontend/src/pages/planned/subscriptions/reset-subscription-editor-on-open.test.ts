import { describe, expect, it, vi } from 'vitest';
import { effectScope, nextTick, ref } from 'vue';

import { resetSubscriptionEditorOnOpen } from './reset-subscription-editor-on-open';

describe('subscription editor reset lifecycle', () => {
  it('preserves initial, edited and closed drafts and only rebuilds on reopen', async () => {
    const scope = effectScope();
    const open = ref(true);
    const form = ref({ tags: ['initial'], date: new Date(2026, 11, 30) });
    const formError = ref<string | null>('previous failure');
    const source = { tags: ['new'], date: new Date(2026, 11, 31) };
    const buildFormState = vi.fn(() => ({ tags: [...source.tags], date: new Date(source.date.getTime()) }));
    scope.run(() => resetSubscriptionEditorOnOpen({ open, form, formError, buildFormState }));
    try {
      expect(buildFormState).not.toHaveBeenCalled();
      form.value.tags.push('edit');
      open.value = false;
      await nextTick();
      expect(form.value.tags).toEqual(['initial', 'edit']);
      expect(formError.value).toBe('previous failure');
      open.value = true;
      await nextTick();
      expect(buildFormState).toHaveBeenCalledTimes(1);
      expect(form.value.tags).toEqual(['new']);
      expect(form.value.date.getDate()).toBe(31);
      expect(formError.value).toBeNull();
      form.value.tags.push('edit again');
      expect(source.tags).toEqual(['new']);
    } finally {
      scope.stop();
    }
    open.value = false;
    await nextTick();
    open.value = true;
    await nextTick();
    expect(buildFormState).toHaveBeenCalledTimes(1);
  });
});
