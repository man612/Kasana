<script setup lang="ts">
import { cn } from '@/lib/utils';
import { CheckIcon, MoonIcon } from '@lucide/vue';

import type { goalCaption, goalStatusDisplay } from '../helpers/goal-presentation';

defineProps<{
  display: ReturnType<typeof goalStatusDisplay> & { caption: ReturnType<typeof goalCaption> };
  text: string;
}>();
</script>

<template>
  <span :class="cn('flex shrink-0 items-center gap-1 text-xs leading-4 tabular-nums', display.textClass)">
    <CheckIcon v-if="display.caption.icon === 'check'" class="size-3" />
    <MoonIcon v-else-if="display.caption.icon === 'moon'" class="size-3" />
    {{ text }}
  </span>
</template>
