import { describe, expect, it, vi } from 'vitest';

import { resolveTransactionDismiss } from './transaction-dialog-close';

describe('transaction dialog dismissal decision', () => {
  it('does not even inspect the dirty draft while a save or refresh is pending', () => {
    const hasUnsavedChanges = vi.fn(() => true);
    expect(resolveTransactionDismiss({ isSaving: () => true, hasUnsavedChanges })).toBe('blocked');
    expect(hasUnsavedChanges).not.toHaveBeenCalled();
  });

  it.each([true, false])('reads the current draft after saving ends (dirty=%s)', (dirty) => {
    let saving = true;
    const session = { isSaving: () => saving, hasUnsavedChanges: () => dirty };
    expect(resolveTransactionDismiss(session)).toBe('blocked');
    saving = false;
    expect(resolveTransactionDismiss(session)).toBe(dirty ? 'confirm' : 'proceed');
  });
});
