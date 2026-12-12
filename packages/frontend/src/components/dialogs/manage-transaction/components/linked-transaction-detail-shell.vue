<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { DialogClose, DialogTitle } from 'reka-ui';

defineProps<{ titleKey: string }>();
const emit = defineEmits<{ 'close-modal': [] }>();
</script>

<template>
  <div class="rounded-t-xl">
    <div class="bg-app-transfer-color h-3 rounded-t-lg" />
    <div class="mb-4 flex items-center justify-between px-6 py-3">
      <DialogTitle>
        <span class="text-2xl">
          {{ $t(titleKey) }}
        </span>
      </DialogTitle>

      <DialogClose>
        <Button variant="ghost" @click="emit('close-modal')">
          {{ $t('dialogs.manageTransaction.form.closeButton') }}
        </Button>
      </DialogClose>
    </div>

    <div class="px-6 pb-6">
      <slot />
    </div>
  </div>
</template>
