<script lang="ts">
import type { TransactionAttachmentModel } from '@bt/shared/types';

export type AttachmentListItem = {
  key: string;
  filename: string;
  size: number;
  mimeType: string;
  stored?: TransactionAttachmentModel;
  file?: File;
};
</script>

<script lang="ts" setup>
import { formatBytes } from '@/common/utils/format-bytes';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { FileTextIcon, ImageIcon, LoaderCircleIcon, Trash2Icon } from '@lucide/vue';

defineProps<{
  items: AttachmentListItem[];
  uploadingFiles: { key: number; name: string }[];
  canManage: boolean;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  preview: [attachment: TransactionAttachmentModel, event: MouseEvent];
  remove: [item: AttachmentListItem];
}>();
</script>

<template>
  <TransitionGroup tag="div" name="lajur-flow-row" class="grid [&>.lajur-flow-row:first-child_.attachment-row]:pt-4">
    <div v-for="item in items" :key="item.key" class="lajur-flow-row">
      <div>
        <div class="attachment-row flex items-center gap-3 py-1.5">
          <div class="bg-muted text-muted-foreground flex size-10 shrink-0 items-center justify-center rounded-md">
            <component :is="item.mimeType === 'application/pdf' ? FileTextIcon : ImageIcon" class="size-4" />
          </div>

          <div class="grid min-w-0 flex-1">
            <Button
              v-if="item.stored"
              type="button"
              variant="link"
              class="h-auto justify-start p-0 text-sm font-medium"
              @click="emit('preview', item.stored, $event)"
            >
              <span class="truncate">{{ item.filename }}</span>
            </Button>
            <span v-else class="truncate text-sm font-medium">{{ item.filename }}</span>
            <span class="text-muted-foreground text-xs">{{ formatBytes({ bytes: item.size }) }}</span>
          </div>

          <DesktopOnlyTooltip v-if="canManage" :content="$t('common.actions.delete')">
            <Button
              type="button"
              variant="ghost-destructive"
              size="icon"
              :disabled="disabled"
              :aria-label="$t('common.actions.delete')"
              @click="emit('remove', item)"
            >
              <Trash2Icon class="size-4" />
            </Button>
          </DesktopOnlyTooltip>
        </div>
      </div>
    </div>

    <div v-for="file in uploadingFiles" :key="`upload-${file.key}`" class="lajur-flow-row">
      <div>
        <div class="attachment-row text-muted-foreground flex items-center gap-3 py-1.5">
          <div class="border-input flex size-10 shrink-0 items-center justify-center rounded-md border border-dashed">
            <LoaderCircleIcon class="text-primary-text size-4 animate-spin" />
          </div>
          <span class="min-w-0 flex-1 truncate text-sm">{{ file.name }}</span>
        </div>
      </div>
    </div>
  </TransitionGroup>
</template>
