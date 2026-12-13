<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Collapsible, CollapsibleContent, CollapsibleTrigger } from '@/components/lib/ui/collapsible';
import { cn } from '@/lib/utils';
import type { BudgetPlanPeriodView } from '@bt/shared/types';
import { ChevronDownIcon, InfoIcon, PlusIcon } from '@lucide/vue';
import { computed } from 'vue';

const props = defineProps<{
  entries: BudgetPlanPeriodView['unbudgeted'];
  categoriesMap: Record<string, { color?: string | null; name: string } | undefined>;
  formatBaseCurrency: (amount: number) => string;
  isNarrow: boolean;
}>();

const emit = defineEmits<{ addLine: [options: { categoryIds?: string[] }] }>();

// This footer reports absolute activity. It does not mutate or assign a budget line.
const unbudgetedTotal = computed(() => props.entries.reduce((sum, entry) => sum + Math.abs(entry.activity), 0));
</script>

<template>
  <Collapsible v-slot="{ open }" class="border-border border-t">
    <div class="flex min-w-0 flex-wrap items-center gap-1 px-2 py-1">
      <Button v-if="!isNarrow" variant="secondary" size="sm" @click="emit('addLine', {})">
        <PlusIcon class="size-4" />
        {{ $t('budgetPlans.grid.addLine') }}
      </Button>
      <CollapsibleTrigger v-if="entries.length" as-child>
        <Button variant="ghost" size="sm" class="min-w-0 font-normal">
          <InfoIcon class="text-muted-foreground size-4 shrink-0" />
          <span class="truncate">
            {{
              $t('budgetPlans.unbudgeted.summary', {
                amount: formatBaseCurrency(unbudgetedTotal),
                count: entries.length,
              })
            }}
          </span>
          <ChevronDownIcon
            :class="cn('text-muted-foreground size-4 shrink-0 transition-transform', open && 'rotate-180')"
          />
        </Button>
      </CollapsibleTrigger>
    </div>
    <CollapsibleContent>
      <div
        v-for="entry in entries"
        :key="entry.categoryId"
        class="border-border flex items-center gap-3 border-t py-1 pr-2 pl-6 text-sm"
      >
        <span
          class="size-2 shrink-0 rounded-full"
          :style="{
            background: categoriesMap[entry.categoryId]?.color ?? undefined,
          }"
        />
        <span class="min-w-0 flex-1 truncate">{{ categoriesMap[entry.categoryId]?.name }}</span>
        <span class="text-muted-foreground tabular-nums">
          {{ formatBaseCurrency(Math.abs(entry.activity)) }}
        </span>
        <Button variant="ghost" size="sm" class="ml-4" @click="emit('addLine', { categoryIds: [entry.categoryId] })">
          {{ $t('budgetPlans.grid.addLine') }}
        </Button>
      </div>
    </CollapsibleContent>
  </Collapsible>
</template>
