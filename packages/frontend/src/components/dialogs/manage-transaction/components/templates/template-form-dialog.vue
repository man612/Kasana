<script lang="ts" setup>
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import CategorySelectField from '@/components/fields/category-select-field.vue';
import FieldLabel from '@/components/fields/components/field-label.vue';
import InputField from '@/components/fields/input-field.vue';
import PayeeSelectField from '@/components/fields/payee-select-field.vue';
import PaymentMethodDialog from '@/components/fields/payment-method-dialog.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import TagSelectField from '@/components/fields/tag-select-field.vue';
import TextareaField from '@/components/fields/textarea-field.vue';
import TransactionTypeToggle from '@/components/fields/transaction-type-toggle.vue';
import { Button } from '@/components/lib/ui/button';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { useNotificationCenter } from '@/components/notification-center';
import { usePayeeLookup } from '@/composable/data-queries/payees';
import {
  useCreateTransactionTemplate,
  useDeleteTransactionTemplate,
  useUpdateTransactionTemplate,
} from '@/composable/data-queries/transaction-templates';
import { useFormValidation } from '@/composable/form-validator';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import { isApiErrorWithCode } from '@/js/errors';
import { useCategoriesStore } from '@/stores/categories/categories';
import {
  API_ERROR_CODES,
  type RecordId,
  type TransactionTemplateModel,
  type CreateTransactionTemplateBody,
} from '@bt/shared/types';
import { required, requiredIf } from '@vuelidate/validators';
import { storeToRefs } from 'pinia';
import { computed, nextTick, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import type { TemplateFormMode } from '../../composables/use-transaction-templating';
import type { TemplateFormSources } from '../../utils/template-to-form';
import { TEMPLATE_STALE_REASON_KEYS, getTemplateStaleReason } from './template-staleness';
import { NAME_MAX_LENGTH, editsExistingTemplate, useTemplateFormDraft } from './use-template-form-draft';

const props = defineProps<{
  open: boolean;
  mode: TemplateFormMode;
  template?: TransactionTemplateModel | null;
  initial?: Omit<CreateTransactionTemplateBody, 'name'> | null;
  existingNames: string[];
  sources: TemplateFormSources;
}>();

const emit = defineEmits<{
  'update:open': [value: boolean];
  saved: [payload: { template: TransactionTemplateModel; fromCurrentForm: boolean }];
  deleted: [payload: { id: RecordId }];
}>();

const { t } = useI18n();
const { addSuccessNotification } = useNotificationCenter();
const { formattedCategories } = storeToRefs(useCategoriesStore());
const { nameById: payeeNameById } = usePayeeLookup();
const isMobile = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);

const createMutation = useCreateTransactionTemplate();
const updateMutation = useUpdateTransactionTemplate();
const deleteMutation = useDeleteTransactionTemplate();

const { form, resetDraft, buildPayload, clearBaseline, captureBaseline, hasUnsavedChanges } = useTemplateFormDraft();
const isDiscardConfirmationOpen = ref(false);
const isOpen = computed({
  get: () => props.open,
  set: (value: boolean) => {
    if (!value && isPending.value) return;
    if (!value && hasUnsavedChanges()) {
      isDiscardConfirmationOpen.value = true;
      return;
    }
    emit('update:open', value);
  },
});
const confirmDiscard = () => {
  isDiscardConfirmationOpen.value = false;
  emit('update:open', false);
};

const isEditingExisting = computed(() => editsExistingTemplate(props.mode));
const fromCurrentForm = computed(() => props.mode === 'save-current' || props.mode === 'update');

const title = computed(() => {
  if (props.mode === 'save-current') return t('dialogs.manageTransaction.templates.form.titleSaveCurrent');
  if (props.mode === 'new') return t('dialogs.manageTransaction.templates.form.titleNew');
  return t('dialogs.manageTransaction.templates.form.titleEdit');
});

const nameFieldRef = ref<InstanceType<typeof InputField> | null>(null);
const nameConflictError = ref<string | null>(null);
const isDeleteConfirmOpen = ref(false);

const { isFormValid, getFieldErrorMessage, touchField, resetValidation } = useFormValidation(
  { form },
  { form: { name: { required }, account: { required: requiredIf(() => !form.value.keepAccount) } } },
  {},
  { customValidationMessages: { required: t('dialogs.manageTransaction.form.validation.required') } },
);

const nameErrorMessage = computed(() => nameConflictError.value ?? getFieldErrorMessage('form.name'));

watch(
  () => props.open,
  (open) => {
    clearBaseline();
    isDiscardConfirmationOpen.value = false;
    if (!open) return;

    nameConflictError.value = null;
    resetValidation();

    resetDraft({
      mode: props.mode,
      template: props.template,
      initial: props.initial,
      existingNames: props.existingNames,
      sourceAccounts: props.sources.sourceAccounts,
      categories: formattedCategories.value,
      lookupPayeeName: (id) => payeeNameById.value[id],
    });
    // Compare the normalized payload, not Vue object identity, before discarding edits.
    void nextTick(() => {
      if (props.open) captureBaseline();
    });

    // No autofocus on mobile: a selected input blocks vaul's swipe-to-close and pops the keyboard.
    if (!isMobile.value) {
      nextTick(() => {
        nameFieldRef.value?.focus();
        nameFieldRef.value?.select();
      });
    }
  },
);

watch(
  () => form.value.name,
  () => {
    nameConflictError.value = null;
  },
);

// Dropping the pinned account drops the amount: an amount needs the account's currency.
watch(
  () => form.value.keepAccount,
  (keepAccount) => {
    if (!keepAccount) return;
    form.value.noAmount = true;
    form.value.amount = null;
  },
);

watch(
  () => form.value.noAmount,
  (noAmount) => {
    if (noAmount) form.value.amount = null;
  },
);

const staleReason = computed(() =>
  isEditingExisting.value && props.template
    ? getTemplateStaleReason({ template: props.template, sources: props.sources })
    : null,
);

const isPending = computed(
  () => createMutation.isPending.value || updateMutation.isPending.value || deleteMutation.isPending.value,
);

const canSave = computed(() => {
  const { name, keepAccount, account, noAmount, amount, note } = form.value;
  return (
    !isPending.value &&
    !nameConflictError.value &&
    !!name.trim() &&
    name.trim().length <= NAME_MAX_LENGTH &&
    note.trim().length <= 1000 &&
    (keepAccount ? noAmount : !!account && (noAmount || (amount != null && Number.isFinite(amount) && amount >= 0)))
  );
});

const save = async () => {
  touchField('form.name');
  touchField('form.account');
  if (!canSave.value || !isFormValid('form')) return;

  const payload = buildPayload();

  try {
    const saved =
      isEditingExisting.value && props.template
        ? await updateMutation.mutateAsync({ id: props.template.id, payload })
        : await createMutation.mutateAsync({ payload });

    addSuccessNotification(
      fromCurrentForm.value
        ? t('dialogs.manageTransaction.templates.toasts.savedFromForm', { name: saved.name })
        : t('dialogs.manageTransaction.templates.toasts.saved'),
    );
    emit('saved', { template: saved, fromCurrentForm: fromCurrentForm.value });
    emit('update:open', false);
  } catch (error) {
    if (isApiErrorWithCode(error, API_ERROR_CODES.conflict)) {
      nameConflictError.value =
        error.data.message ?? t('dialogs.manageTransaction.templates.form.duplicateName', { name: payload.name });
    }
  }
};

const confirmDelete = async () => {
  if (!props.template) return;
  const { id } = props.template;

  try {
    await deleteMutation.mutateAsync({ id });
  } catch {
    isDeleteConfirmOpen.value = false;
    return;
  }

  addSuccessNotification(t('dialogs.manageTransaction.templates.toasts.deleted'));
  emit('deleted', { id });
  isDeleteConfirmOpen.value = false;
  emit('update:open', false);
};
</script>

<template>
  <ResponsiveDialog v-model:open="isOpen" dialog-content-class="max-w-125">
    <template #title>{{ title }}</template>

    <div class="flex flex-col gap-3.5">
      <InputField
        ref="nameFieldRef"
        v-model="form.name"
        :maxlength="NAME_MAX_LENGTH"
        :label="$t('dialogs.manageTransaction.templates.form.nameLabel')"
        :placeholder="$t('dialogs.manageTransaction.templates.form.namePlaceholder')"
        :error-message="nameErrorMessage"
        @blur="touchField('form.name')"
      />

      <FieldLabel only-template :label="$t('dialogs.manageTransaction.templates.form.typeLabel')">
        <TransactionTypeToggle v-model="form.transactionType" />
      </FieldLabel>

      <div>
        <AccountSelectField
          v-model="form.account"
          :accounts="sources.sourceAccounts"
          :label="$t('dialogs.manageTransaction.form.accountLabel')"
          :placeholder="$t('dialogs.manageTransaction.form.selectAccountPlaceholder')"
          :error-message="getFieldErrorMessage('form.account')"
          :disabled="form.keepAccount"
        />
        <p v-if="staleReason === 'accountUnavailable'" class="text-warning-text mt-1 px-1 text-xs">
          {{ $t(TEMPLATE_STALE_REASON_KEYS.accountUnavailable) }}
        </p>
        <label class="mt-2 flex min-h-11 items-center gap-2 text-sm">
          <Checkbox v-model="form.keepAccount" />
          {{ $t('dialogs.manageTransaction.templates.form.keepAccount') }}
        </label>
      </div>

      <div>
        <FormattedAmountField
          v-model="form.amount"
          :currency-code="form.account?.currencyCode ?? 'IDR'"
          :label="$t('dialogs.manageTransaction.form.amountLabel')"
          :disabled="form.noAmount || form.keepAccount"
        >
          <template #iconTrailing>{{ form.account?.currencyCode }}</template>
        </FormattedAmountField>
        <label class="mt-2 flex min-h-11 items-center gap-2 text-sm">
          <Checkbox v-model="form.noAmount" :disabled="form.keepAccount" />
          {{ $t('dialogs.manageTransaction.templates.form.noAmount') }}
        </label>
      </div>

      <div>
        <CategorySelectField
          v-model="form.category"
          :label="$t('dialogs.manageTransaction.form.categoryLabel')"
          :placeholder="$t('dialogs.manageTransaction.form.selectCategoryPlaceholder')"
          :values="formattedCategories"
          label-key="name"
        />
        <p v-if="staleReason === 'categoryDeleted'" class="text-warning-text mt-1 px-1 text-xs">
          {{ $t(TEMPLATE_STALE_REASON_KEYS.categoryDeleted) }}
        </p>
      </div>

      <PayeeSelectField
        v-model="form.payeeId"
        :label="$t('dialogs.manageTransaction.form.payeeLabel')"
        :account-id="form.account?.id ?? null"
      />

      <TagSelectField v-model="form.tagIds" :label="$t('dialogs.manageTransaction.form.tagsLabel')" />

      <PaymentMethodDialog v-model="form.paymentType" :label="$t('dialogs.manageTransaction.form.paymentTypeLabel')" />

      <TextareaField
        v-model="form.note"
        :maxlength="1000"
        :label="$t('dialogs.manageTransaction.form.noteLabel')"
        :placeholder="$t('dialogs.manageTransaction.form.notePlaceholder')"
      />
    </div>

    <template #footer>
      <div class="flex w-full min-w-0 items-center gap-2 px-2">
        <Button
          v-if="isEditingExisting"
          variant="soft-destructive"
          :disabled="isPending"
          @click="isDeleteConfirmOpen = true"
        >
          {{ $t('dialogs.manageTransaction.templates.form.delete') }}
        </Button>
        <Button variant="outline" class="ml-auto min-w-24" :disabled="isPending" @click="isOpen = false">
          {{ $t('common.actions.cancel') }}
        </Button>
        <Button
          class="min-w-24 transition-[background-color,opacity]"
          :disabled="!canSave"
          :loading="isPending"
          @click="save"
        >
          {{ $t('dialogs.manageTransaction.templates.form.save') }}
        </Button>
      </div>
    </template>
  </ResponsiveDialog>

  <ResponsiveAlertDialog
    v-model:open="isDiscardConfirmationOpen"
    :confirm-label="$t('dialogs.manageTransaction.form.discardAction')"
    confirm-variant="destructive"
    @confirm="confirmDiscard"
  >
    <template #title>{{ $t('dialogs.manageTransaction.form.discardTitle') }}</template>
    <template #description>{{ $t('dialogs.manageTransaction.form.discardDetails') }}</template>
  </ResponsiveAlertDialog>

  <ResponsiveAlertDialog
    v-model:open="isDeleteConfirmOpen"
    :confirm-label="$t('dialogs.manageTransaction.templates.form.delete')"
    confirm-variant="destructive"
    :confirm-disabled="isPending"
    @confirm="confirmDelete"
  >
    <template #title>
      {{ $t('dialogs.manageTransaction.templates.form.deleteConfirmTitle', { name: template?.name ?? '' }) }}
    </template>
    <template #description>
      {{ $t('dialogs.manageTransaction.templates.form.deleteConfirmDescription') }}
    </template>
  </ResponsiveAlertDialog>
</template>
