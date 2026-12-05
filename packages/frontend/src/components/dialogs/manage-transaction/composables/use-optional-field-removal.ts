import { computed, ref, type Ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';
import type { MountableField } from './use-field-reveal';

export function useOptionalFieldRemoval({
  form,
  pendingAttachments,
  shownFields,
  hideOptionalField,
  isFormFieldsDisabled,
  t,
}: {
  form: Ref<UI_FORM_STRUCT>;
  pendingAttachments: Ref<File[]>;
  shownFields: Readonly<Ref<Record<MountableField, boolean>>>;
  hideOptionalField: (params: { field: MountableField }) => void;
  isFormFieldsDisabled: Readonly<Ref<boolean>>;
  t: (key: string) => string;
}) {
  // Reversible optional-column visibility with confirmation before discarding
  // unsaved input. Saved attachments are never deleted by hiding a column.
  const pendingOptionalRemoval = ref<MountableField | null>(null);
  const isOptionalRemovalConfirmOpen = ref(false);
  const optionalFieldNames: Record<MountableField, string> = {
    tags: 'dialogs.manageTransaction.form.tagsLabel',
    attachments: 'dialogs.manageTransaction.form.attachments.label',
    externalUrl: 'dialogs.manageTransaction.form.externalUrlLabel',
    externalReference: 'dialogs.manageTransaction.form.externalReferenceLabel',
    location: 'dialogs.manageTransaction.form.location.label',
    originalAmount: 'dialogs.manageTransaction.form.originalAmountLabel',
  };
  const visibleExtraFields = computed(
    () => (Object.keys(optionalFieldNames) as MountableField[]).filter((field) => shownFields.value[field]).length,
  );
  const requestedOptionalName = computed(() =>
    pendingOptionalRemoval.value ? t(optionalFieldNames[pendingOptionalRemoval.value]) : '',
  );
  const isOptionalFilled = (field: MountableField): boolean => {
    switch (field) {
      case 'tags':
        return !!form.value.tagIds?.length;
      case 'attachments':
        return pendingAttachments.value.length > 0;
      case 'externalUrl':
        return !!form.value.externalUrl?.trim();
      case 'externalReference':
        return !!form.value.externalReference?.trim();
      case 'location':
        return form.value.latitude != null || form.value.longitude != null;
      case 'originalAmount':
        return form.value.originalAmount != null || !!form.value.originalCurrency;
    }
  };
  const performOptionalRemoval = (field: MountableField) => {
    hideOptionalField({ field });
    switch (field) {
      case 'tags':
        form.value.tagIds = [];
        break;
      case 'attachments':
        // Only new uploads are cleared; previously saved attachments stay intact.
        pendingAttachments.value = [];
        break;
      case 'externalUrl':
        form.value.externalUrl = undefined;
        break;
      case 'externalReference':
        form.value.externalReference = undefined;
        break;
      case 'location':
        form.value.latitude = undefined;
        form.value.longitude = undefined;
        break;
      case 'originalAmount':
        form.value.originalAmount = null;
        form.value.originalCurrency = null;
        break;
    }
  };
  const requestOptionalRemoval = (field: MountableField) => {
    if (isFormFieldsDisabled.value) return;
    if (isOptionalFilled(field)) {
      pendingOptionalRemoval.value = field;
      isOptionalRemovalConfirmOpen.value = true;
      return;
    }
    performOptionalRemoval(field);
  };
  const confirmOptionalRemoval = () => {
    const field = pendingOptionalRemoval.value;
    if (field) performOptionalRemoval(field);
    pendingOptionalRemoval.value = null;
    isOptionalRemovalConfirmOpen.value = false;
  };

  return {
    optionalFieldNames,
    pendingOptionalRemoval,
    isOptionalRemovalConfirmOpen,
    visibleExtraFields,
    requestedOptionalName,
    requestOptionalRemoval,
    confirmOptionalRemoval,
  };
}
