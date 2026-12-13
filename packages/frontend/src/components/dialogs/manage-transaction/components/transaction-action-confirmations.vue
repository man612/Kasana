<script setup lang="ts">
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';

defineProps<{
  canDelete: boolean;
  isFormFieldsDisabled: boolean;
  requestedOptionalName: string;
}>();

const deleteOpen = defineModel<boolean>('deleteOpen', { required: true });
const duplicateOpen = defineModel<boolean>('duplicateOpen', { required: true });
const singleAccountOpen = defineModel<boolean>('singleAccountOpen', { required: true });
const optionalRemovalOpen = defineModel<boolean>('optionalRemovalOpen', { required: true });

const emit = defineEmits<{
  'confirm-delete': [];
  'confirm-duplicate': [];
  'confirm-single-account': [];
  'confirm-optional-removal': [];
  'cancel-optional-removal': [];
}>();
</script>

<template>
  <ResponsiveAlertDialog
    v-if="canDelete"
    v-model:open="deleteOpen"
    :confirm-label="$t('dialogs.manageTransaction.form.deleteButton')"
    confirm-variant="destructive"
    :confirm-disabled="isFormFieldsDisabled"
    @confirm="emit('confirm-delete')"
  >
    <template #title>{{ $t('dialogs.manageTransaction.form.deleteConfirmTitle') }}</template>
    <template #description>{{ $t('dialogs.manageTransaction.form.deleteConfirmDescription') }}</template>
  </ResponsiveAlertDialog>
  <ResponsiveAlertDialog
    v-model:open="duplicateOpen"
    :confirm-label="$t('dialogs.manageTransaction.form.duplicateConfirmAction')"
    @confirm="emit('confirm-duplicate')"
  >
    <template #title>{{ $t('dialogs.manageTransaction.form.duplicateConfirmTitle') }}</template>
    <template #description>{{ $t('dialogs.manageTransaction.form.duplicateConfirmDescription') }}</template>
  </ResponsiveAlertDialog>
  <ResponsiveAlertDialog
    v-model:open="singleAccountOpen"
    :confirm-label="$t('dialogs.manageTransaction.form.paymentLegs.disableConfirmAction')"
    confirm-variant="destructive"
    @confirm="emit('confirm-single-account')"
  >
    <template #title>{{ $t('dialogs.manageTransaction.form.paymentLegs.disableConfirmTitle') }}</template>
    <template #description>{{ $t('dialogs.manageTransaction.form.paymentLegs.disableConfirmDescription') }}</template>
  </ResponsiveAlertDialog>
  <ResponsiveAlertDialog
    v-model:open="optionalRemovalOpen"
    :confirm-label="$t('kasana.optionalFields.remove')"
    confirm-variant="destructive"
    @confirm="emit('confirm-optional-removal')"
    @cancel="emit('cancel-optional-removal')"
  >
    <template #title>{{ $t('kasana.optionalFields.confirmTitle', { name: requestedOptionalName }) }}</template>
    <template #description>{{ $t('kasana.optionalFields.confirmDescription') }}</template>
  </ResponsiveAlertDialog>
</template>
