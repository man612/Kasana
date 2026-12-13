import { type Ref, watch } from 'vue';

/** Rebuild an editor's draft on reopening, not on close or while editing. */
export function resetSubscriptionEditorOnOpen<T>({
  open,
  form,
  formError,
  buildFormState,
  beforeReset,
}: {
  open: Ref<boolean>;
  form: Ref<T>;
  formError: Ref<string | null>;
  buildFormState: () => T;
  beforeReset?: () => void;
}) {
  watch(open, (isOpen) => {
    if (!isOpen) return;
    beforeReset?.();
    form.value = buildFormState();
    formError.value = null;
  });
}
