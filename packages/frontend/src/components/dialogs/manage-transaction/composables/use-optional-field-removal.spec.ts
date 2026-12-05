import { describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import type { MountableField } from './use-field-reveal';
import { useOptionalFieldRemoval } from './use-optional-field-removal';

function setup(overrides: Partial<UI_FORM_STRUCT> = {}) {
  const form = ref<UI_FORM_STRUCT>({
    amount: 100,
    account: null,
    category: null,
    time: new Date(2026, 0, 1),
    paymentType: null,
    type: FORM_TYPES.expense,
    refundedByTxs: null,
    refundsTx: null,
    ...overrides,
  });
  const pendingAttachments = ref<File[]>([]);
  const shownFields = ref<Record<MountableField, boolean>>({
    tags: true,
    attachments: true,
    externalUrl: true,
    externalReference: false,
    location: false,
    originalAmount: false,
  });
  const hideOptionalField = vi.fn(({ field }: { field: MountableField }) => {
    shownFields.value[field] = false;
  });
  const isFormFieldsDisabled = ref(false);
  const removal = useOptionalFieldRemoval({
    form,
    pendingAttachments,
    shownFields,
    hideOptionalField,
    isFormFieldsDisabled,
    t: (key) => key,
  });
  return { form, pendingAttachments, hideOptionalField, isFormFieldsDisabled, ...removal };
}

describe('optional field removal boundary', () => {
  it('hides empty fields immediately and updates the count', () => {
    const s = setup();
    expect(s.visibleExtraFields.value).toBe(3);
    s.requestOptionalRemoval('externalUrl');
    expect(s.hideOptionalField).toHaveBeenCalledExactlyOnceWith({ field: 'externalUrl' });
    expect(s.visibleExtraFields.value).toBe(2);
    expect(s.isOptionalRemovalConfirmOpen.value).toBe(false);
  });
  it('defers removal until confirmation and preserves data on cancellation', () => {
    const s = setup({ tagIds: ['tag-1'] });
    s.requestOptionalRemoval('tags');
    expect(s.isOptionalRemovalConfirmOpen.value).toBe(true);
    expect(s.requestedOptionalName.value).toBe('dialogs.manageTransaction.form.tagsLabel');
    expect(s.form.value.tagIds).toEqual(['tag-1']);
    expect(s.hideOptionalField).not.toHaveBeenCalled();
    s.pendingOptionalRemoval.value = null;
    s.isOptionalRemovalConfirmOpen.value = false;
    expect(s.form.value.tagIds).toEqual(['tag-1']);
    s.requestOptionalRemoval('tags');
    s.confirmOptionalRemoval();
    expect(s.form.value.tagIds).toEqual([]);
    expect(s.pendingOptionalRemoval.value).toBeNull();
    expect(s.isOptionalRemovalConfirmOpen.value).toBe(false);
  });
  it('clears only pending attachment uploads', () => {
    const s = setup();
    s.pendingAttachments.value = [new File(['fixture'], 'receipt.txt')];
    s.requestOptionalRemoval('attachments');
    expect(s.pendingAttachments.value).toHaveLength(1);
    s.confirmOptionalRemoval();
    expect(s.pendingAttachments.value).toEqual([]);
  });
  it('clears both original-amount and currency fields together', () => {
    const s = setup({ originalAmount: 0 });
    s.requestOptionalRemoval('originalAmount');
    expect(s.isOptionalRemovalConfirmOpen.value).toBe(true);
    s.confirmOptionalRemoval();
    expect(s.form.value.originalAmount).toBeNull();
    expect(s.form.value.originalCurrency).toBeNull();
  });
  it('does not change a disabled form', () => {
    const s = setup({ latitude: 0, longitude: 0 });
    s.isFormFieldsDisabled.value = true;
    s.requestOptionalRemoval('location');
    expect(s.hideOptionalField).not.toHaveBeenCalled();
    expect(s.isOptionalRemovalConfirmOpen.value).toBe(false);
    expect(s.form.value.latitude).toBe(0);
  });
});
