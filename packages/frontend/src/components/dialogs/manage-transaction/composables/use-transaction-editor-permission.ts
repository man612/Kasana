import { loadTransactionById } from '@/api/transactions';
import { captureException } from '@/lib/sentry';
import type { AccountModel, TransactionModel } from '@bt/shared/types';
import { computed, type Ref, ref, watch } from 'vue';

interface TransactionEditorPermissionOptions {
  transaction: Readonly<Ref<TransactionModel | undefined>>;
  accountsRecord: Readonly<Ref<Record<string, AccountModel>>>;
  canMutateCurrentTx: Readonly<Ref<boolean>>;
}

/** Coordinates the existing local write claim and the fallback detail read in the editor's scope. */
export function useTransactionEditorPermission({
  transaction,
  accountsRecord,
  canMutateCurrentTx,
}: TransactionEditorPermissionOptions) {
  // Lazy server-side write-access check, used only when the parent account isn't in the
  // caller's local `accountsRecord` — typically when the row is visible via a tracker
  // share but the account itself isn't shared with the caller. `useAccountAccess` can't
  // decide that case (it has nothing to read), and the bulk list path intentionally
  // skips `canEdit` to keep common reads cheap. Returns `null` until resolved.
  const isAccountLocallyKnown = computed(() => {
    if (!transaction.value) return true;
    return !!accountsRecord.value[transaction.value.accountId];
  });
  const lazyCanEdit = ref<boolean | null>(null);
  watch(
    transaction,
    async (tx) => {
      lazyCanEdit.value = null;
      if (!tx) return;
      if (isAccountLocallyKnown.value) return;
      try {
        const detail = await loadTransactionById({ id: tx.id });
        // Pessimistic default: only unlock the form when the server explicitly says
        // `canEdit: true`. A null detail (caller had no read claim) or a missing field
        // both fall through to read-only — submitting under uncertainty would 403.
        lazyCanEdit.value = detail?.canEdit === true;
      } catch (error) {
        // Form degrades to read-only on failure — the visible state change tells the
        // user the form is locked. Sentry capture surfaces transient failures (auth
        // expiry, server crash, network drop) so ops can distinguish them from a real
        // permission denial. A toast would be noisy on flaky networks.
        lazyCanEdit.value = false;
        captureException({ error, context: { source: 'lazyCanEditProbe', transactionId: tx.id } });
      }
    },
    { immediate: true },
  );

  // Read-only when the row is editable in principle (some claim) but the lazy check has
  // either resolved to "no write" or is still in flight. While loading, we prefer the
  // pessimistic "details" view so the user doesn't see an edit button flicker, then
  // disappear. For account-locally-known txs we trust the synchronous local check.
  const isReadOnly = computed(() => {
    if (!transaction.value) return false;
    if (isAccountLocallyKnown.value) return false;
    if (lazyCanEdit.value === null) return true;
    return !lazyCanEdit.value;
  });
  const isMutable = computed(() => canMutateCurrentTx.value && !isReadOnly.value);

  return { isReadOnly, isMutable };
}
