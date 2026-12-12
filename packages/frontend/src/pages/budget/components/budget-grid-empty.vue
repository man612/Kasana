<script setup lang="ts">
import AiUsageBadge from '@/components/common/ai-usage/ai-usage-badge.vue';
import DocsLink from '@/components/common/docs-link.vue';
import { Button } from '@/components/lib/ui/button';
import { ListPlusIcon, SparklesIcon } from '@lucide/vue';

defineProps<{
  isCurrent: boolean;
  isAddingSuggested: boolean;
  isAiReached: boolean;
}>();

const emit = defineEmits<{ suggest: [] }>();
</script>

<template>
  <div class="border-border m-4 flex flex-col items-center gap-3 rounded-lg border border-dashed p-8 text-center">
    <div class="bg-muted text-muted-foreground flex size-12 items-center justify-center rounded-full">
      <ListPlusIcon class="size-6" />
    </div>
    <h2 class="text-lg font-semibold">
      {{ $t('budgetPlans.grid.noLines') }}
    </h2>
    <p class="text-muted-foreground max-w-sm text-sm">
      {{ $t('budgetPlans.grid.noLinesDescription') }}
    </p>
    <template v-if="isCurrent">
      <div class="flex flex-wrap items-center justify-center gap-2">
        <Button variant="soft-primary" :disabled="isAddingSuggested" @click="emit('suggest')">
          <SparklesIcon class="size-4" />
          {{ $t('budgetPlans.grid.addSuggested') }}
        </Button>
        <AiUsageBadge />
      </div>
      <p v-if="isAiReached" class="text-muted-foreground max-w-sm text-xs">
        {{ $t('budgetPlans.create.askQuestionsNeedsAi') }}
      </p>
    </template>
    <DocsLink path="/budgeting/start-budgeting/" class="text-sm">{{ $t('budgetPlans.docs.howItWorks') }}</DocsLink>
    <slot name="archived" />
  </div>
</template>
