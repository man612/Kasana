<script setup lang="ts">
import { cn } from '@/lib/utils';
import type { HTMLAttributes } from 'vue';

const props = defineProps<{
  class?: HTMLAttributes['class'];
}>();
</script>

<template>
  <div :class="cn('nx-modal-header flex shrink-0 flex-col justify-center gap-y-1 pr-12 text-left', props.class)">
    <slot />
  </div>
</template>
