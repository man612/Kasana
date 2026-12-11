<script setup lang="ts">
import { ArrowDownIcon, ArrowUpIcon } from '@lucide/vue';

withDefaults(
  defineProps<{
    label: string;
    direction?: 'asc' | 'desc';
    align?: 'left' | 'right';
  }>(),
  { align: 'right' },
);
const emit = defineEmits<{ sort: [] }>();
</script>

<template>
  <th scope="col" :aria-sort="direction === 'asc' ? 'ascending' : direction === 'desc' ? 'descending' : undefined">
    <!-- The narrow table retains its column label but does not offer invisible sort controls. -->
    <span class="block max-w-32 truncate @3xl:hidden">{{ label }}</span>
    <button
      type="button"
      class="hover:text-foreground focus-visible:outline-ring hidden items-center gap-1 rounded-sm transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 @3xl:flex"
      :class="align === 'right' && 'w-full justify-end'"
      @click="emit('sort')"
    >
      <span class="block max-w-32 truncate">{{ label }}</span>
      <ArrowUpIcon v-if="direction === 'asc'" aria-hidden="true" class="size-3" />
      <ArrowDownIcon v-else-if="direction === 'desc'" aria-hidden="true" class="size-3" />
    </button>
  </th>
</template>
