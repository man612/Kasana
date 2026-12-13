import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope, nextTick, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import type { TransferDestinationType } from './transfer-form';
import { useTransactionDraftState } from './use-transaction-draft-state';

const scopes: ReturnType<typeof effectScope>[] = [];
afterEach(() => scopes.splice(0).forEach((scope) => scope.stop()));

function setup() {
  const scope = effectScope();
  scopes.push(scope);
  const form = ref<UI_FORM_STRUCT>({
    amount: 12000,
    account: null,
    category: null,
    time: new Date('2026-12-04T12:00:00Z'),
    paymentType: null,
    type: FORM_TYPES.expense,
    refundedByTxs: null,
    refundsTx: null,
  });
  const inputs = {
    form,
    transferDestinationType: ref<TransferDestinationType>('account'),
    linkedTransaction: ref(null),
    pendingAttachments: ref<File[]>([]),
    hasPrepopulated: ref(false),
    isFormCreation: ref(false),
    isReadOnly: ref(false),
    hasPersisted: ref(false),
    isLoading: ref(false),
    detachAppliedTemplate: vi.fn(),
  };
  const state = scope.run(() => useTransactionDraftState(inputs))!;
  return { scope, ...inputs, ...state };
}

async function ready(s: ReturnType<typeof setup>) {
  s.hasPrepopulated.value = true;
  await nextTick();
  await nextTick();
}

describe('transaction draft lifecycle', () => {
  it('waits for prepopulation, captures a settled baseline, and detects zero and attachment changes', async () => {
    const s = setup();
    s.form.value.amount = 12500;
    expect(s.isEditUnchanged.value).toBe(false);
    expect(s.hasUnsavedChanges()).toBe(false);
    await ready(s);
    expect(s.isEditUnchanged.value).toBe(true);
    s.form.value.amount = 0;
    expect(s.hasUnsavedChanges()).toBe(true);
    expect(s.isEditUnchanged.value).toBe(false);
    s.form.value.amount = 12500;
    s.pendingAttachments.value = [new File(['synthetic'], 'receipt.txt')];
    expect(s.hasUnsavedChanges()).toBe(true);
    s.pendingAttachments.value = [];
    expect(s.hasUnsavedChanges()).toBe(false);
  });

  it('preserves failed drafts but suppresses dirty and saving state after a commit', async () => {
    const s = setup();
    await ready(s);
    s.form.value.note = 'Keep this draft';
    s.isLoading.value = true;
    expect(s.isSaving()).toBe(true);
    s.isLoading.value = false;
    expect(s.isSaving()).toBe(false);
    expect(s.hasUnsavedChanges()).toBe(true);
    s.isReadOnly.value = true;
    expect(s.hasUnsavedChanges()).toBe(false);
    s.isReadOnly.value = false;
    s.isLoading.value = true;
    s.hasPersisted.value = true;
    expect(s.isSaving()).toBe(false);
    expect(s.hasUnsavedChanges()).toBe(false);
  });

  it('owns the existing pristine creation baseline reset without clearing real edits', async () => {
    const s = setup();
    s.isFormCreation.value = true;
    await ready(s);
    expect(s.isEditUnchanged.value).toBe(false);
    s.selectTransactionType(FORM_TYPES.expense);
    s.selectTransactionType(FORM_TYPES.income, true);
    expect(s.detachAppliedTemplate).not.toHaveBeenCalled();
    expect(s.form.value.type).toBe(FORM_TYPES.expense);

    s.detachAppliedTemplate.mockImplementation(() => expect(s.form.value.type).toBe(FORM_TYPES.expense));
    s.selectTransactionType(FORM_TYPES.income);
    await nextTick();
    expect(s.detachAppliedTemplate).toHaveBeenCalledOnce();
    expect(s.form.value.type).toBe(FORM_TYPES.income);
    expect(s.hasUnsavedChanges()).toBe(false);

    s.form.value.amount = 0;
    s.detachAppliedTemplate.mockImplementation(() => expect(s.form.value.type).toBe(FORM_TYPES.income));
    s.selectTransactionType(FORM_TYPES.expense);
    await nextTick();
    expect(s.form.value.amount).toBe(0);
    expect(s.hasUnsavedChanges()).toBe(true);
  });

  it('does not capture a baseline after the entry scope has been disposed', async () => {
    const s = setup();
    s.hasPrepopulated.value = true;
    await nextTick();
    s.scope.stop();
    await nextTick();
    expect(s.isEditUnchanged.value).toBe(false);
    s.form.value.amount = 0;
    expect(s.hasUnsavedChanges()).toBe(false);
  });
});
