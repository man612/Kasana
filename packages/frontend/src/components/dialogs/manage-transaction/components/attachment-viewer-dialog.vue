<script lang="ts" setup>
import { loadAttachmentFile } from '@/api/attachments';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import { Button } from '@/components/lib/ui/button';
import type { TransactionAttachmentModel } from '@bt/shared/types';
import { DownloadIcon, ExternalLinkIcon, LoaderCircleIcon } from '@lucide/vue';
import { computed, onBeforeUnmount, ref, watch } from 'vue';

import { createAttachmentPreviewLifecycle, type AttachmentPreviewState } from './attachment-preview-lifecycle';

const props = defineProps<{
  attachment: TransactionAttachmentModel | null;
}>();

const isOpen = defineModel<boolean>('open', { default: false });
const emit = defineEmits<{ 'close-auto-focus': [event: Event] }>();

const state = ref<AttachmentPreviewState>({ blobUrl: null, isLoading: false, isError: false });
const blobUrl = computed(() => state.value.blobUrl);
const isLoading = computed(() => state.value.isLoading);
const isError = computed(() => state.value.isError);

const isPdf = computed(() => props.attachment?.mimeType === 'application/pdf');

const preview = createAttachmentPreviewLifecycle((next) => (state.value = next));
let disposed = false;

watch(
  () => (isOpen.value ? props.attachment : null),
  (attachment) => {
    if (!attachment) {
      preview.clear();
      return;
    }
    void preview.load(() => loadAttachmentFile({ id: attachment.id, mimeType: attachment.mimeType }));
  },
  // Invalidate on the source change, not on the next scheduled render.
  { immediate: true, flush: 'sync' },
);

// The controlled model may not reflect a dialog close until the parent renders.
const updateOpen = (open: boolean) => {
  if (!open) preview.clear();
  isOpen.value = open;
};

const onCloseAutoFocus = (event: Event) => {
  if (!disposed && !isOpen.value) emit('close-auto-focus', event);
};

onBeforeUnmount(() => {
  disposed = true;
  preview.dispose();
});
</script>

<template>
  <ResponsiveDialog
    :open="isOpen"
    no-internal-scroll
    dialog-content-class="h-[min(85dvh,50rem)] sm:max-w-3xl"
    drawer-content-class="h-[calc(100dvh-1.25rem)] max-h-[calc(100dvh-1.25rem)]"
    @update:open="updateOpen"
    @close-auto-focus="onCloseAutoFocus"
  >
    <template #title>{{ attachment?.filename }}</template>

    <div class="flex min-h-0 flex-1 flex-col gap-3">
      <div class="bg-muted/40 flex min-h-0 flex-1 items-center justify-center overflow-hidden rounded-lg">
        <LoaderCircleIcon v-if="isLoading" class="text-muted-foreground size-6 animate-spin" />

        <p v-else-if="isError || !blobUrl" class="text-muted-foreground p-6 text-center text-sm">
          {{ $t('dialogs.manageTransaction.form.attachments.viewer.loadFailed') }}
        </p>

        <iframe
          v-else-if="isPdf"
          :src="`${blobUrl}#navpanes=0&pagemode=none`"
          :title="attachment?.filename"
          class="h-full w-full border-0"
          allowfullscreen
        />

        <img v-else :src="blobUrl" :alt="attachment?.filename" class="max-h-full max-w-full object-contain" />
      </div>

      <div v-if="blobUrl" class="flex flex-wrap gap-2">
        <Button as-child variant="outline" size="sm">
          <a :href="blobUrl" target="_blank" rel="noopener noreferrer">
            <ExternalLinkIcon class="size-4" />
            {{ $t('dialogs.manageTransaction.form.attachments.viewer.openInNewTab') }}
          </a>
        </Button>

        <Button as-child variant="outline" size="sm">
          <a :href="blobUrl" :download="attachment?.filename">
            <DownloadIcon class="size-4" />
            {{ $t('dialogs.manageTransaction.form.attachments.viewer.download') }}
          </a>
        </Button>
      </div>
    </div>
  </ResponsiveDialog>
</template>
