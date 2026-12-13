import { openCreateTransactionDialog } from '@/composable/global-state/create-transaction-dialog';
import { useEventListener } from '@vueuse/core';
import { type Ref, computed, nextTick, ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';
import { canDuplicateTransaction } from '../utils/can-duplicate-transaction';
import { formToDuplicatePrefill } from '../utils/form-to-duplicate-prefill';

interface TransactionEditorCommandsOptions {
  form: Ref<UI_FORM_STRUCT>;
  isFormCreation: Readonly<Ref<boolean>>;
  isMutable: Readonly<Ref<boolean>>;
  hasPrepopulated: Readonly<Ref<boolean>>;
  isFormFieldsDisabled: Readonly<Ref<boolean>>;
  isCreateMoreAvailable: Readonly<Ref<boolean>>;
  getDuplicateCandidate: () => Parameters<typeof canDuplicateTransaction>[0];
  handOffToNextEntry: () => void;
  closeModal: () => void;
  submitCreateMore: () => void;
  onTemplateKeydown: (event: KeyboardEvent) => void;
}

export const useTransactionEditorCommands = ({
  form,
  isFormCreation,
  isMutable,
  hasPrepopulated,
  isFormFieldsDisabled,
  isCreateMoreAvailable,
  getDuplicateCandidate,
  handOffToNextEntry,
  closeModal,
  submitCreateMore,
  onTemplateKeydown,
}: TransactionEditorCommandsOptions) => {
  const isDuplicateVisible = computed(
    () =>
      !isFormCreation.value &&
      isMutable.value &&
      hasPrepopulated.value &&
      canDuplicateTransaction(getDuplicateCandidate()),
  );
  const isDuplicateConfirmOpen = ref(false);

  const duplicate = () => {
    if (isFormFieldsDisabled.value) return;
    const prefill = formToDuplicatePrefill({ form: form.value, now: new Date() });
    handOffToNextEntry();
    closeModal();
    // Let the host start closing this dialog first, so the two don't fight over scroll lock and focus.
    nextTick(() => openCreateTransactionDialog({ prefill }));
  };

  // On document so keys pressed inside portaled pickers count, and the browser's bookmark shortcut never fires here.
  useEventListener(document, 'keydown', (event: KeyboardEvent) => {
    const isDuplicateHotkey =
      event.code === 'KeyD' && (event.metaKey || event.ctrlKey) && !event.shiftKey && !event.altKey;
    if (!isDuplicateHotkey || isFormCreation.value) return;
    event.preventDefault();
    if (isDuplicateVisible.value) isDuplicateConfirmOpen.value = true;
  });

  const onKeydown = (event: KeyboardEvent) => {
    const isCreateMoreHotkey = event.key === 'Enter' && (event.metaKey || event.ctrlKey) && event.shiftKey;
    if (isCreateMoreHotkey && isCreateMoreAvailable.value) {
      event.preventDefault();
      if (!isFormFieldsDisabled.value) submitCreateMore();
      return;
    }
    onTemplateKeydown(event);
  };

  return { isDuplicateVisible, isDuplicateConfirmOpen, duplicate, onKeydown };
};
