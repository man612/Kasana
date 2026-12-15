<script lang="ts" setup>
import { cn } from '@/lib/utils';
import type { HtmlHTMLAttributes } from 'vue';

const props = defineProps<{
  class?: HtmlHTMLAttributes['class'];
}>();
</script>

<template>
  <div :class="cn('nx-modal-header grid shrink-0 content-center gap-1 p-4 text-left', props.class)">
    <slot />
  </div>
</template>
