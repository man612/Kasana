import type { TransactionModel } from '@bt/shared/types';
import { computed, nextTick, onScopeDispose, ref, watch, type Ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';
import { buildFormFingerprint } from '../utils/build-form-fingerprint';
import type { TransferDestinationType } from './transfer-form';

/** Owns when the editor draft is considered clean, including a pristine creation type change.
 * Hydration owns external data mapping; submission owns commit. */
export function useTransactionDraftState({
  form,
  transferDestinationType,
  linkedTransaction,
  pendingAttachments,
  hasPrepopulated,
  isFormCreation,
  isReadOnly,
  hasPersisted,
  isLoading,
  detachAppliedTemplate,
}: {
  form: Readonly<Ref<UI_FORM_STRUCT>>;
  transferDestinationType: Readonly<Ref<TransferDestinationType>>;
  linkedTransaction: Readonly<Ref<TransactionModel | null>>;
  pendingAttachments: Readonly<Ref<File[]>>;
  hasPrepopulated: Readonly<Ref<boolean>>;
  isFormCreation: Readonly<Ref<boolean>>;
  isReadOnly: Readonly<Ref<boolean>>;
  hasPersisted: Readonly<Ref<boolean>>;
  isLoading: Readonly<Ref<boolean>>;
  detachAppliedTemplate: () => void;
}) {
  const trackedFormFingerprint = () =>
    buildFormFingerprint({
      form: form.value,
      destinationType: transferDestinationType.value,
      linkedTransaction: linkedTransaction.value,
      pendingAttachments: pendingAttachments.value,
    });
  const initialFormFingerprint = ref('');
  const captureBaseline = () => {
    initialFormFingerprint.value = trackedFormFingerprint();
  };
  let disposed = false;
  onScopeDispose(() => {
    disposed = true;
  });
  // Account/category data can arrive after mount. Wait for the existing form
  // watchers to settle before taking the baseline.
  watch(
    hasPrepopulated,
    async (ready) => {
      if (!ready) return;
      await nextTick();
      if (!disposed) captureBaseline();
    },
    { immediate: true },
  );
  const selectTransactionType = (type: UI_FORM_STRUCT['type'], disabled = false) => {
    if (disabled || type === form.value.type) return;
    const pristineCreation = isFormCreation.value && initialFormFingerprint.value === trackedFormFingerprint();
    detachAppliedTemplate();
    form.value.type = type;
    // Type-derived watchers update other draft fields; capture only after they settle.
    if (pristineCreation) void nextTick(captureBaseline);
  };

  const isEditUnchanged = computed(
    () =>
      !isFormCreation.value &&
      Boolean(initialFormFingerprint.value) &&
      trackedFormFingerprint() === initialFormFingerprint.value,
  );
  const hasUnsavedChanges = () =>
    !isReadOnly.value &&
    !hasPersisted.value &&
    Boolean(initialFormFingerprint.value) &&
    trackedFormFingerprint() !== initialFormFingerprint.value;
  const isSaving = () => isLoading.value && !hasPersisted.value;
  return { selectTransactionType, isEditUnchanged, hasUnsavedChanges, isSaving };
}
