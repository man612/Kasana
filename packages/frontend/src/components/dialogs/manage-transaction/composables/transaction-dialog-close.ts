export interface TransactionDialogSession {
  hasUnsavedChanges: () => boolean;
  isSaving: () => boolean;
}

/** Both hosts prioritize a pending save over the dirty-form prompt. The host
 * still owns whether proceeding closes the overlay or returns to read mode. */
export function resolveTransactionDismiss({ isSaving, hasUnsavedChanges }: TransactionDialogSession) {
  if (isSaving()) return 'blocked';
  return hasUnsavedChanges() ? 'confirm' : 'proceed';
}
