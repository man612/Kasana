<script lang="ts" setup>
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import {
  resolveTransactionDismiss,
  type TransactionDialogSession,
} from '@/components/dialogs/manage-transaction/composables/transaction-dialog-close';
import { ensureChunkLoaded } from '@/i18n';
import type { AccountModel, TransactionModel } from '@bt/shared/types';
import { createReusableTemplate } from '@vueuse/core';
import { useRoute } from 'vue-router';
import { defineAsyncComponent, ref, shallowRef, watch } from 'vue';
import * as Dialog from '@/components/lib/ui/dialog';
import * as Drawer from '@/components/lib/ui/drawer';

import TransactionReadView from './transaction-read-view.vue';
import { useTransactionDetailSession } from './use-transaction-detail-session';
import { focusEnteredTransactionPanel, useTransactionDetailModeMotion } from './use-transaction-detail-mode-motion';

const loadLoanPaymentForm = async () => {
  const [component] = await Promise.all([
    import('@/pages/loans/components/loan-payment-dialog/loan-payment-form.vue'),
    ensureChunkLoaded('pages/loans'),
  ]);
  return component;
};
const LoanPaymentForm = defineAsyncComponent(loadLoanPaymentForm);

const [DefineBody, UseBody] = createReusableTemplate();
const open = defineModel<boolean>('open', { required: true });
const emit = defineEmits<{ committed: [] }>();

const props = defineProps<{
  /**
   * Narrow-layout flag supplied by the view: the list derives it from the
   * viewport, the table from its container width — so it stays a prop here
   * instead of being computed inside.
   */
  mobile: boolean;
  /** Compact (max-w-lg) desktop dialog instead of the full-width editor. */
  isCompact?: boolean;
  creation?: boolean;
  session: TransactionDialogSession | null;
  transaction?: TransactionModel;
  oppositeTransaction?: TransactionModel;
  loanAccount?: AccountModel;
}>();
const confirmOpen = ref(false);
const hasChanges = () => (loanSession.value ?? props.session)?.hasUnsavedChanges() === true;
const isSaving = () => refreshingCommit.value || (loanSession.value ?? props.session)?.isSaving() === true;
const route = useRoute();
const body = ref<HTMLElement | null>(null);
const { stopBodyMotion, prepareModeHeight, animateModeHeight } = useTransactionDetailModeMotion({ body, open });
const loanSession = shallowRef<TransactionDialogSession | null>(null);
const opener = shallowRef<HTMLElement | null>(null);
const {
  selected,
  opposite,
  showEditor,
  preparingEditor,
  refreshingCommit,
  returnToRead,
  startEditing,
  onCommit,
  finishEditing,
} = useTransactionDetailSession({
  props,
  open,
  close,
  prepareModeHeight,
  stopBodyMotion,
  resetConfirmation: () => (confirmOpen.value = false),
  captureOpener: () => {
    opener.value = document.activeElement instanceof HTMLElement ? document.activeElement : null;
  },
  loadEditor: () =>
    props.loanAccount ? loadLoanPaymentForm() : import('@/components/dialogs/manage-transaction/dialog-content.vue'),
  onCommitted: () => emit('committed'),
});

function close() {
  open.value = false;
}

const requestOpen = (value: boolean) => {
  if (value) {
    open.value = true;
    return;
  }
  if (!open.value) return;
  const decision = resolveTransactionDismiss({
    isSaving,
    hasUnsavedChanges: () => showEditor.value && hasChanges(),
  });
  if (decision === 'blocked') return;
  if (!showEditor.value) close();
  else if (decision === 'confirm') confirmOpen.value = true;
  else returnToRead();
};
const requestDismiss = (event: Event) => {
  if (!showEditor.value && !isSaving()) return;
  event.preventDefault();
  requestOpen(false);
};
watch(() => route.fullPath, close);
const setLeaving = (element: Element) => {
  if (element instanceof HTMLElement) element.inert = true;
};
const setEntering = (element: Element) => {
  if (element instanceof HTMLElement) element.inert = false;
};
const restoreFocus = (event: Event) => {
  const previous = opener.value;
  if (!previous?.isConnected || open.value) return;
  event.preventDefault();
  previous.focus({ preventScroll: true });
};
</script>

<template>
  <DefineBody>
    <div
      ref="body"
      class="relative grid min-h-0 min-w-0 grid-cols-[minmax(0,1fr)] grid-rows-[minmax(0,1fr)] overflow-hidden"
    >
      <Transition
        mode="out-in"
        :name="showEditor ? 'lajur-detail-edit' : 'lajur-detail-read'"
        @before-leave="setLeaving"
        @before-enter="setEntering"
        @enter="animateModeHeight"
        @after-enter="focusEnteredTransactionPanel"
      >
        <TransactionReadView
          v-if="selected && !showEditor"
          key="read"
          :transaction="selected"
          :opposite-transaction="opposite"
          :editable="selected.canEdit !== false"
          :preparing-editor="preparingEditor"
          :loan-account="loanAccount"
          @edit="startEditing"
          @close="close"
        />
        <div
          v-else-if="showEditor"
          key="edit"
          class="grid min-h-0 min-w-0 grid-cols-[minmax(0,1fr)] grid-rows-[minmax(0,1fr)] overflow-hidden"
          :inert="refreshingCommit"
          :aria-busy="refreshingCommit"
        >
          <LoanPaymentForm
            v-if="loanAccount"
            ref="loanSession"
            back-to-detail
            :loan-account="loanAccount"
            :transaction="selected"
            :opposite-transaction="opposite"
            @committed="onCommit"
            @request-close="requestOpen(false)"
            @close-modal="finishEditing"
          />
          <slot
            v-else
            :request-close="() => requestOpen(false)"
            :transaction="selected"
            :opposite-transaction="opposite"
            :committed="onCommit"
            :finish="finishEditing"
            :deleted="close"
          />
        </div>
      </Transition>
    </div>
  </DefineBody>
  <Drawer.Drawer v-if="mobile" :dismissible="!showEditor" :open="open" @update:open="requestOpen">
    <Drawer.DrawerContent
      adaptive-height
      intrinsic-height-motion
      custom-indicator
      class="max-w-full min-w-0 overflow-hidden"
      @pointer-down-outside="requestDismiss"
      @escape-key-down="requestDismiss"
      @close-auto-focus="restoreFocus"
    >
      <Drawer.DrawerTitle v-if="!showEditor" class="sr-only">{{
        $t('transactions.list.detailsTitle')
      }}</Drawer.DrawerTitle>
      <Drawer.DrawerDescription class="sr-only">{{
        $t('transactions.list.detailsDescription')
      }}</Drawer.DrawerDescription>
      <UseBody />
    </Drawer.DrawerContent>
  </Drawer.Drawer>

  <Dialog.Dialog v-else :open="open" @update:open="requestOpen">
    <Dialog.DialogContent
      custom-close
      intrinsic-height-motion
      @pointer-down-outside="requestDismiss"
      @escape-key-down="requestDismiss"
      @close-auto-focus="restoreFocus"
      :class="[
        'max-h-[90dvh] w-full min-w-0 overflow-hidden p-0 motion-safe:transition-[max-width] motion-safe:duration-(--kasana-motion-normal)',
        !showEditor || isCompact ? 'max-w-lg' : 'max-w-225',
      ]"
    >
      <Dialog.DialogTitle v-if="!showEditor" class="sr-only">{{
        $t('transactions.list.detailsTitle')
      }}</Dialog.DialogTitle>
      <Dialog.DialogDescription class="sr-only">{{
        $t('transactions.list.detailsDescription')
      }}</Dialog.DialogDescription>
      <UseBody />
    </Dialog.DialogContent>
  </Dialog.Dialog>
  <ResponsiveAlertDialog
    v-model:open="confirmOpen"
    :confirm-label="$t('dialogs.manageTransaction.form.discardAction')"
    confirm-variant="destructive"
    @confirm="returnToRead"
  >
    <template #title>{{ $t('dialogs.manageTransaction.form.discardTitle') }}</template>
    <template #description>{{ $t('dialogs.manageTransaction.form.discardDetails') }}</template>
  </ResponsiveAlertDialog>
</template>
