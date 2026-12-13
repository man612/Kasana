import { loadTransactionById } from '@/api/transactions';
import { captureException } from '@/lib/sentry';
import type { TransactionModel } from '@bt/shared/types';
import { computed, onScopeDispose, ref, shallowRef, watch, type Ref } from 'vue';

interface TransactionDetailSessionOptions {
  props: Readonly<{
    creation?: boolean;
    transaction?: TransactionModel;
    oppositeTransaction?: TransactionModel;
  }>;
  open: Readonly<Ref<boolean>>;
  close: () => void;
  prepareModeHeight: () => void;
  stopBodyMotion: () => void;
  resetConfirmation: () => void;
  captureOpener: () => void;
  loadEditor: () => Promise<unknown>;
  onCommitted: () => void;
}

/** Owns versioned read/edit hydration and post-commit refresh for the host's selected row. */
export function useTransactionDetailSession({
  props,
  open,
  close,
  prepareModeHeight,
  stopBodyMotion,
  resetConfirmation,
  captureOpener,
  loadEditor,
  onCommitted,
}: TransactionDetailSessionOptions) {
  const editing = ref(false);
  const showEditor = computed(() => props.creation || editing.value);
  const preparingEditor = ref(false);
  const refreshingCommit = ref(false);
  let detailLoad: Promise<void> | undefined;
  const fresh = shallowRef<TransactionModel>();
  const freshOpposite = shallowRef<TransactionModel>();
  const selected = computed(() => fresh.value ?? props.transaction);
  const opposite = computed(() => freshOpposite.value ?? props.oppositeTransaction);
  let committed = false;
  let requestVersion = 0;
  // A route/component teardown may dispose this scope before the open watcher runs.
  onScopeDispose(() => {
    requestVersion += 1;
  });

  const changeMode = ({ edit }: { edit: boolean }) => {
    if (editing.value === edit) return;
    prepareModeHeight();
    editing.value = edit;
  };

  const returnToRead = () => {
    if (props.creation) close();
    else changeMode({ edit: false });
  };

  const refreshDetail = async ({ afterCommit = false }: { afterCommit?: boolean } = {}) => {
    const current = selected.value;
    if (!current) return;
    const version = ++requestVersion;
    try {
      const otherId = opposite.value?.id;
      const [updated, other] = await Promise.all([
        loadTransactionById({ id: current.id }),
        otherId ? loadTransactionById({ id: otherId }).catch(() => undefined) : undefined,
      ]);
      if (version !== requestVersion || !open.value) return;
      if (updated) {
        fresh.value = {
          ...current,
          ...updated,
          hasAttachments: updated.hasAttachments ?? (afterCommit ? undefined : current.hasAttachments),
        };
      }
      if (other) freshOpposite.value = other;
    } catch (error) {
      captureException({ error, context: { source: 'transaction-read-view', transactionId: current.id } });
    }
  };
  const startEditing = async () => {
    if (preparingEditor.value || !selected.value) return;
    const version = requestVersion;
    preparingEditor.value = true;
    try {
      await Promise.all([detailLoad, loadEditor()]);
      if (open.value && requestVersion === version) changeMode({ edit: true });
    } catch (error) {
      captureException({ error, context: { source: 'transaction-editor', transactionId: selected.value?.id } });
    } finally {
      if (requestVersion === version) preparingEditor.value = false;
    }
  };
  const onCommit = () => {
    committed = true;
    onCommitted();
  };
  const finishEditing = async () => {
    if (!open.value) return;
    if (props.creation) {
      close();
      return;
    }
    if (!committed) {
      returnToRead();
      return;
    }
    committed = false;
    refreshingCommit.value = true;
    const refresh = refreshDetail({ afterCommit: true });
    const version = requestVersion;
    await refresh;
    if (requestVersion !== version || !open.value) return;
    refreshingCommit.value = false;
    changeMode({ edit: false });
  };
  watch(
    () => [open.value, props.transaction?.id] as const,
    ([visible], [wasVisible]) => {
      requestVersion += 1;
      resetConfirmation();
      preparingEditor.value = false;
      refreshingCommit.value = false;
      stopBodyMotion();
      if (!visible) return;
      if (!wasVisible) captureOpener();
      committed = false;
      editing.value = false;
      fresh.value = undefined;
      freshOpposite.value = undefined;
      detailLoad = refreshDetail();
    },
  );

  return {
    selected,
    opposite,
    showEditor,
    preparingEditor,
    refreshingCommit,
    returnToRead,
    startEditing,
    onCommit,
    finishEditing,
  };
}
