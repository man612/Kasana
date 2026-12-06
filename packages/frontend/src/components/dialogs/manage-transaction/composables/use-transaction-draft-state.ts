import type { TransactionModel } from '@bt/shared/types';
import { computed, nextTick, onScopeDispose, ref, watch, type Ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';
import { buildFormFingerprint } from '../utils/build-form-fingerprint';
import type { TransferDestinationType } from './transfer-form';

/** Owns only the fingerprint baseline and derived dismissal/save state.
 * The host owns commit, prepopulation and the deliberate pristine type reset. */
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
}) {
  const trackedFormFingerprint = () =>
    buildFormFingerprint({
      form: form.value,
      destinationType: transferDestinationType.value,
      linkedTransaction: linkedTransaction.value,
      pendingAttachments: pendingAttachments.value,
    });
  const initialFormFingerprint = ref('');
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
      if (!disposed) initialFormFingerprint.value = trackedFormFingerprint();
    },
    { immediate: true },
  );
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
  return { trackedFormFingerprint, initialFormFingerprint, isEditUnchanged, hasUnsavedChanges, isSaving };
}
