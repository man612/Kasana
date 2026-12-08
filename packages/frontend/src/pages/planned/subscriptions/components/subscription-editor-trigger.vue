<script setup lang="ts">
import Button from '@/components/lib/ui/button/Button.vue';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/lib/ui/tooltip';
import { EditIcon } from '@lucide/vue';
import { useMediaQuery } from '@vueuse/core';

defineProps<{ label: string }>();
const emit = defineEmits<{ activate: [trigger: HTMLButtonElement] }>();
// Keep the native trigger mounted even if hover capability changes.
const hasHover = useMediaQuery('(hover: hover)');

const activate = (event: MouseEvent) => {
  if (event.currentTarget instanceof HTMLButtonElement) emit('activate', event.currentTarget);
};
</script>

<template>
  <TooltipProvider :delay-duration="850">
    <Tooltip :disabled="!hasHover">
      <TooltipTrigger as-child>
        <Button
          type="button"
          variant="ghost"
          size="icon-sm"
          :aria-label="label"
          aria-haspopup="dialog"
          @click="activate"
        >
          <EditIcon class="size-4" aria-hidden="true" />
        </Button>
      </TooltipTrigger>
      <TooltipContent v-if="hasHover">{{ label }}</TooltipContent>
    </Tooltip>
  </TooltipProvider>
</template>
