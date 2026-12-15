<template>
  <Icon v-if="name" :icon="localIcon ?? `fluent:${name}`" :class="props.class" />
</template>

<script setup lang="ts">
import { Icon } from '@iconify/vue';
import localFluent from '@/data/fluent-lab-local.json';
import { computed } from 'vue';
const localIcon = computed(() => props.name ? (localFluent.icons as Record<string,{body:string;width:number;height:number}>)[props.name] : undefined);

const props = defineProps<{
  name: string | null | undefined;
  class?: string;
}>();
</script>
