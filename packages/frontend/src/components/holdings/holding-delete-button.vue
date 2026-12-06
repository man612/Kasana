<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/lib/ui/tooltip';
import { Trash2Icon } from '@lucide/vue';
import { useMediaQuery } from '@vueuse/core';

import { useHoldingDeleteTooltip } from './composables/use-holding-delete-tooltip';

const props = defineProps<{ label: string; dialogOpen: boolean }>();
const emit = defineEmits<{ activate: [] }>();
const hasHover = useMediaQuery('(hover: hover)');
const { open, requestOpen, beginConfirmation, onFocus, onBlur, onPointerMove } = useHoldingDeleteTooltip({
  dialogOpen: () => props.dialogOpen,
  hasHover: () => hasHover.value,
});

const activate = (event: MouseEvent) => {
  beginConfirmation({ focused: event.currentTarget === document.activeElement });
  emit('activate');
};
</script>

<template>
  <TooltipProvider :delay-duration="850">
    <Tooltip :open="open" :disabled="!hasHover" @update:open="requestOpen">
      <TooltipTrigger as-child>
        <Button
          variant="ghost-destructive"
          size="icon"
          class="size-8"
          :aria-label="label"
          @focus.capture="onFocus"
          @blur="onBlur"
          @pointermove.capture="onPointerMove"
          @click="activate"
        >
          <Trash2Icon class="size-4" />
        </Button>
      </TooltipTrigger>
      <TooltipContent>{{ label }}</TooltipContent>
    </Tooltip>
  </TooltipProvider>
</template>
