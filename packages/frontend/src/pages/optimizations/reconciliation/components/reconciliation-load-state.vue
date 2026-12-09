<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Card } from '@/components/lib/ui/card';
import { TriangleAlertIcon } from '@lucide/vue';

defineProps<{ isError: boolean; errorMessage: string; skeletonHeight: 'h-12' | 'h-24' }>();
const emit = defineEmits<{ retry: [] }>();
const SKELETON_ROW_COUNT = 4;
</script>

<template>
  <Card v-if="isError" class="flex flex-1 flex-col items-center justify-center gap-3 p-6 text-center">
    <TriangleAlertIcon class="text-destructive-text size-8" />
    <p class="text-destructive-text text-sm">{{ errorMessage }}</p>
    <Button variant="outline" size="sm" @click="emit('retry')">{{ $t('common.actions.retry') }}</Button>
  </Card>

  <Card v-else class="flex flex-col gap-2 p-3">
    <div
      v-for="index in SKELETON_ROW_COUNT"
      :key="index"
      :class="['bg-muted animate-pulse rounded-md', skeletonHeight]"
    />
  </Card>
</template>
