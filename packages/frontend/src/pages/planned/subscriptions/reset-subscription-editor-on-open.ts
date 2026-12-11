import { type Ref, watch } from 'vue';

/** Rebuild an editor's draft on reopening, not on close or while editing. */
export function resetSubscriptionEditorOnOpen<T>({
  open,
  form,
  formError,
  buildFormState,
}: {
  open: Ref<boolean>;
  form: Ref<T>;
  formError: Ref<string | null>;
  buildFormState: () => T;
}) {
  watch(open, (isOpen) => {
    if (!isOpen) return;
    form.value = buildFormState();
    formError.value = null;
  });
}
