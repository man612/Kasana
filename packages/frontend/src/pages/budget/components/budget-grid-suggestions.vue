<script setup lang="ts">
import { addSuggestedBudgetLines } from '@/api/budget-plans';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import AiUsageBadge from '@/components/common/ai-usage/ai-usage-badge.vue';
import DocsLink from '@/components/common/docs-link.vue';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import { Button } from '@/components/lib/ui/button';
import { useNotificationCenter } from '@/components/notification-center';
import { useInvalidatingMutation } from '@/composable/data-queries/use-invalidating-mutation';
import { useAiAllowance } from '@/composable/use-ai-allowance';
import type { BudgetSuggestionAnswers } from '@bt/shared/types';
import { ListPlusIcon, SparklesIcon } from '@lucide/vue';
import { computed, ref } from 'vue';
import { useI18n } from 'vue-i18n';

import SuggestionWizard from './suggestion-wizard.vue';

const props = defineProps<{
  planId: string;
  accountIds: string[];
  showEmpty: boolean;
  isCurrent: boolean;
}>();

const { t } = useI18n();
const { addInfoNotification, addSuccessNotification } = useNotificationCenter();

const { isPending: isAddingSuggested, mutate: addSuggested } = useInvalidatingMutation({
  mutationFn: addSuggestedBudgetLines,
  invalidateKeys: [VUE_QUERY_CACHE_KEYS.budgetPlans],
  invalidateOnSettleKeys: [VUE_QUERY_CACHE_KEYS.aiFeaturesStatus],
  errorKey: 'budgetPlans.line.error',
});

const isSuggestOpen = ref(false);
const { isReached } = useAiAllowance();
const isAiReached = computed(() => isReached());

const addSuggestedLines = ({ answers }: { answers?: BudgetSuggestionAnswers }) => {
  if (isAddingSuggested.value) return;
  addSuggested(
    { planId: props.planId, answers },
    {
      onSuccess: ({ created, answersIgnored }) => {
        isSuggestOpen.value = false;
        if (answersIgnored) addInfoNotification(t('budgetPlans.suggest.answersIgnored'));
        if (created) addSuccessNotification(t('budgetPlans.grid.suggestedAdded', created));
        else addInfoNotification(t('budgetPlans.grid.noSuggestions'));
      },
    },
  );
};
</script>

<template>
  <div
    v-if="showEmpty"
    class="border-border m-4 flex flex-col items-center gap-3 rounded-lg border border-dashed p-8 text-center"
  >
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
        <Button
          variant="soft-primary"
          :disabled="isAddingSuggested"
          @click="isAiReached ? addSuggestedLines({}) : (isSuggestOpen = true)"
        >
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

  <ResponsiveDialog v-model:open="isSuggestOpen">
    <template #title>{{ $t('budgetPlans.suggest.title') }}</template>
    <SuggestionWizard
      v-if="isSuggestOpen"
      :account-ids="accountIds"
      :submit-label="$t('budgetPlans.grid.addSuggested')"
      :is-submitting="isAddingSuggested"
      @back="isSuggestOpen = false"
      @submit="(answers) => addSuggestedLines({ answers })"
    />
  </ResponsiveDialog>
</template>
