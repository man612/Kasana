<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { XIcon } from '@lucide/vue';
import { DialogTitle } from 'reka-ui';

defineProps<{
  isMobileView: boolean;
  isFormCreation: boolean;
  isReadOnly: boolean;
  canDelete: boolean;
  areTemplatesVisible: boolean;
}>();

const emit = defineEmits<{ 'request-close': [] }>();
</script>

<template>
  <div class="mb-2 flex items-center justify-between px-6 py-2.5">
    <div class="flex min-w-0 items-center">
      <DialogTitle class="shrink-0" tabindex="-1" data-transaction-heading>
        <span class="text-xl">
          {{
            isReadOnly
              ? $t('dialogs.manageTransaction.detailsTitle')
              : isFormCreation
                ? $t('dialogs.manageTransaction.addTitle')
                : $t('dialogs.manageTransaction.editTitle')
          }}
        </span>
      </DialogTitle>

      <div
        v-if="isFormCreation && !isReadOnly"
        class="grid min-w-0 transition-[grid-template-columns,opacity,translate] duration-200 ease-out motion-reduce:transition-none"
        data-testid="transaction-templates-control"
        :class="areTemplatesVisible ? 'grid-cols-[1fr]' : '-translate-x-1 grid-cols-[0fr] opacity-0'"
        :inert="!areTemplatesVisible"
        :aria-hidden="!areTemplatesVisible || undefined"
      >
        <div class="min-w-0 overflow-hidden">
          <div class="pl-2">
            <slot name="templates" />
          </div>
        </div>
      </div>
    </div>

    <!-- Read-only mobile forms can open without a footer. -->
    <Button
      v-if="isMobileView && isReadOnly && !canDelete"
      type="button"
      variant="ghost"
      size="icon"
      class="shrink-0"
      :aria-label="$t('dialogs.manageTransaction.form.closeButton')"
      @click="emit('request-close')"
    >
      <XIcon class="size-5" />
    </Button>
    <Button v-else-if="!isMobileView" type="button" variant="ghost" @click="emit('request-close')">
      {{ $t('dialogs.manageTransaction.form.closeButton') }}
    </Button>
  </div>
</template>
