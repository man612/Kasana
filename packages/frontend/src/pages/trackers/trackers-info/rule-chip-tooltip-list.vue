<script setup lang="ts">
import TagIcon from '@/components/common/icons/tag-icon.vue';

defineProps<{
  items: { id: string; name: string; color: string; icon?: string | null }[];
}>();
</script>

<template>
  <ul class="flex flex-col gap-1.5">
    <li v-for="item in items" :key="item.id" class="flex items-center gap-2 text-sm">
      <TagIcon v-if="item.icon" :name="item.icon" class="size-3.5 shrink-0" :style="{ color: item.color }" />
      <span v-else class="size-2.5 shrink-0 rounded-full" :style="{ backgroundColor: item.color }" />
      {{ item.name }}
    </li>
  </ul>
</template>
