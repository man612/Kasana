<script lang="ts" setup>
import { type OnboardingTask, useOnboardingStore } from '@/stores/onboarding';
import { storeToRefs } from 'pinia';

import QuickStartCategory from './quick-start-category.vue';

const emit = defineEmits<{ taskClick: [task: OnboardingTask] }>();
const onboardingStore = useOnboardingStore();
const { categories } = storeToRefs(onboardingStore);
</script>

<template>
  <div class="space-y-0.5 px-3 py-2">
    <QuickStartCategory
      v-for="category in categories"
      :key="category.id"
      :category="category"
      :is-expanded="onboardingStore.isCategoryExpanded(category.id)"
      :completed-count="onboardingStore.getCategoryProgress(category.id).completed"
      :is-task-completed="onboardingStore.isTaskCompleted"
      @toggle="onboardingStore.toggleCategory(category.id)"
      @task-click="emit('taskClick', $event)"
    />
  </div>
</template>
