<script setup lang="ts">
import { config } from '@/common/config';
import { Button } from '@/components/lib/ui/button';
import { cn } from '@/lib/utils';
import type { BudgetPlanPeriod } from '@bt/shared/types';
import { BookOpenIcon } from '@lucide/vue';
import { createReusableTemplate } from '@vueuse/core';

import type { periodProgress } from '../helpers/reporting';
import PeriodPicker from './period-picker.vue';

defineProps<{
  isNarrow: boolean;
  planName?: string | null;
  periods: BudgetPlanPeriod[];
  selectedPeriodId?: string;
  progress?: ReturnType<typeof periodProgress>;
}>();
const emit = defineEmits<{ select: [periodId: string] }>();

const [DefineProgressLabel, ProgressLabel] = createReusableTemplate();
</script>

<template>
  <DefineProgressLabel>
    <span v-if="progress" class="text-muted-foreground min-w-0 truncate text-sm">
      {{ $t('budgetPlans.period.dayOf', progress) }} ·
      {{ $t('budgetPlans.panel.daysLeft', { n: progress.daysLeft }) }}
    </span>
  </DefineProgressLabel>

  <div
    :class="
      cn(
        'bg-background sticky top-(--header-height) z-20 -mx-4 flex h-11 min-w-0 items-center px-4 md:-mx-6 md:px-6',
        isNarrow ? 'gap-x-1.5' : 'gap-x-3',
      )
    "
  >
    <h1 :class="cn('min-w-0 truncate font-semibold tracking-tight', isNarrow ? 'text-xl' : 'text-2xl')">
      {{ planName ?? $t('budgetPlans.title') }}
    </h1>
    <span aria-hidden="true" class="text-muted-foreground/50 text-2xl font-light select-none">/</span>
    <PeriodPicker
      class="shrink-0"
      :compact="isNarrow"
      :periods="periods"
      :selected-id="selectedPeriodId"
      @select="emit('select', $event)"
    />
    <ProgressLabel v-if="!isNarrow" />
    <Button as-child variant="ghost" :size="isNarrow ? 'icon-sm' : 'sm'" class="text-muted-foreground ml-auto shrink-0">
      <a
        :href="`${config.docsUrl}/budgeting/start-budgeting/`"
        target="_blank"
        rel="noopener noreferrer"
        :aria-label="$t('budgetPlans.docs.howItWorks')"
      >
        <BookOpenIcon class="size-4" />
        <span v-if="!isNarrow">{{ $t('budgetPlans.docs.howItWorks') }}</span>
      </a>
    </Button>
  </div>
  <div v-if="isNarrow && progress"><ProgressLabel /></div>
</template>
