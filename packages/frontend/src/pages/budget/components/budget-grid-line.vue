<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { cn } from '@/lib/utils';
import type { BudgetPlanCarryPolicy, BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { TargetIcon } from '@lucide/vue';
import { computed } from 'vue';

import type { RowBarMode } from '../composables/use-grid-display-options';
import { GRID_ROW_CLASS, availablePillClass } from '../helpers';
import { type GoalPeriodUnit, type GoalTextPart, goalCaption, goalStatusDisplay } from '../helpers/goal-presentation';
import AssignPopover from './assign-popover.vue';
import BudgetGridGoalCaption from './budget-grid-goal-caption.vue';
import { GRID_CHECKBOX_CLASS, MOBILE_ASSIGNED_CLASS, MOBILE_AVAILABLE_CLASS } from './budget-grid-line-layout';
import BudgetGridLineName from './budget-grid-line-name.vue';
import BudgetLineBars from './budget-line-bars.vue';
import BudgetLineSpentText from './budget-line-spent-text.vue';
import GoalPeekPopover from './goal-peek-popover.vue';
import LineActionsMenu from './line-actions-menu.vue';

const props = defineProps<{
  line: BudgetPlanPeriodViewLine;
  planId: string;
  periodId: string;
  planCarryPolicy?: BudgetPlanCarryPolicy;
  hasPool: boolean;
  archived: boolean;
  selected: boolean;
  narrow: boolean;
  selectMode: boolean;
  unit: GoalPeriodUnit;
  rowBars: RowBarMode;
  formatBaseCurrency: (amount: number) => string;
  formatShortBaseCurrency: (args: { amount: number }) => string;
  goalText: (args: { part: GoalTextPart }) => string;
}>();

const emit = defineEmits<{
  select: [lineId: string, event: MouseEvent];
  toggle: [{ lineId: string; range: boolean }];
  editGoal: [line: BudgetPlanPeriodViewLine];
  lineAction: [{ line: BudgetPlanPeriodViewLine; action: 'edit' | 'archive' | 'delete' }];
}>();

const goalDisplay = computed(() => {
  const goal = props.line.goal;
  if (!goal) return undefined;
  return { ...goalStatusDisplay({ goal }), caption: goalCaption({ goal, unit: props.unit }) };
});

const availableClass = computed(() =>
  availablePillClass({ amount: props.line.available, underfunded: goalDisplay.value?.kind === 'underfunded' }),
);

// Mobile selection mode toggles without opening the drawer. Otherwise forward currentTarget
// synchronously so the page restores focus to the original keyboard opener.
const activateLine = (event: MouseEvent) => {
  if (props.narrow && props.selectMode) emit('toggle', { lineId: props.line.lineId, range: false });
  else emit('select', props.line.lineId, event);
};
</script>

<template>
  <div
    v-if="!narrow"
    :class="
      cn(
        GRID_ROW_CLASS,
        'group/line border-border hover:bg-accent/40 border-t py-1 select-none',
        selected && 'bg-accent hover:bg-accent',
      )
    "
  >
    <Checkbox
      :model-value="selected"
      :class="GRID_CHECKBOX_CLASS"
      :aria-label="$t('budgetPlans.grid.selectLine', { name: line.name })"
      @click="(event: MouseEvent) => emit('toggle', { lineId: line.lineId, range: event.shiftKey })"
    />
    <div class="flex min-w-0 items-center gap-2">
      <span class="flex size-5 shrink-0 items-center justify-center">
        <GoalPeekPopover
          v-if="line.goal"
          :plan-id="planId"
          :period-id="periodId"
          :unit="unit"
          :line="{ ...line, goal: line.goal }"
          @edit="emit('editGoal', line)"
        />
        <DesktopOnlyTooltip v-else :content="$t('budgetPlans.goals.create')">
          <Button
            variant="ghost"
            size="icon-sm"
            class="border-muted-foreground/50 text-muted-foreground size-6 rounded-full border border-dashed opacity-0 group-focus-within/line:opacity-100 group-hover/line:opacity-100 focus-visible:opacity-100 pointer-coarse:opacity-100"
            :aria-label="$t('budgetPlans.goals.create')"
            @click="emit('editGoal', line)"
          >
            <TargetIcon class="size-3" />
          </Button>
        </DesktopOnlyTooltip>
      </span>
      <Button
        variant="ghost"
        :aria-pressed="selected"
        class="-mx-2 h-auto min-w-0 flex-1 flex-col items-stretch gap-0 px-2 py-0 text-left font-normal"
        @click="activateLine"
      >
        <span class="flex min-w-0 items-center justify-between gap-2">
          <span class="min-w-0">
            <BudgetGridLineName
              :line="line"
              :has-pool="hasPool"
              :plan-carry-policy="planCarryPolicy"
              :archived="archived"
            />
          </span>
          <BudgetGridGoalCaption
            v-if="goalDisplay"
            :display="goalDisplay"
            :text="goalText({ part: goalDisplay.caption.part })"
          />
          <BudgetLineSpentText v-else :line="line" class="min-w-0 truncate text-xs leading-4" />
        </span>
        <BudgetLineBars :line="line" :goal="goalDisplay" :mode="rowBars" />
      </Button>
    </div>

    <AssignPopover :plan-id="planId" :period-id="periodId" :line="line">
      <Button
        variant="outline"
        size="sm"
        :aria-label="
          $t('budgetPlans.grid.assignAmountFor', { name: line.name, amount: formatBaseCurrency(line.assigned) })
        "
        :class="
          cn(
            'bg-input-background hover:bg-input-background hover:border-ring w-full cursor-text justify-end px-2.5 font-normal tabular-nums',
            line.assigned === 0 ? 'text-muted-foreground hover:text-muted-foreground' : 'hover:text-foreground',
          )
        "
      >
        {{ formatShortBaseCurrency({ amount: line.assigned }) }}
      </Button>
    </AssignPopover>

    <span class="text-muted-foreground text-right text-sm tabular-nums">{{
      formatShortBaseCurrency({ amount: line.activity })
    }}</span>
    <span class="text-right">
      <span :class="availableClass">{{ formatShortBaseCurrency({ amount: line.available }) }}</span>
    </span>
    <span v-if="archived" />
    <LineActionsMenu v-else @pick="(action) => emit('lineAction', { line, action })" />
  </div>

  <div
    v-else
    :class="cn('group/line border-border flex items-center gap-3 border-t px-4 py-2', selected && 'bg-accent')"
  >
    <Checkbox
      v-if="selectMode"
      :model-value="selected"
      :class="GRID_CHECKBOX_CLASS"
      :aria-label="$t('budgetPlans.grid.selectLine', { name: line.name })"
      @click="emit('toggle', { lineId: line.lineId, range: false })"
    />
    <Button
      variant="ghost"
      :aria-pressed="selected"
      class="-mx-2 h-auto min-w-0 flex-1 flex-col items-stretch gap-0 px-2 py-0 text-left font-normal"
      @click="activateLine"
    >
      <span class="flex min-w-0 items-center gap-3">
        <span class="min-w-0 flex-1">
          <BudgetGridLineName
            :line="line"
            :has-pool="hasPool"
            :plan-carry-policy="planCarryPolicy"
            :archived="archived"
          />
        </span>
        <span :class="cn(MOBILE_ASSIGNED_CLASS, 'text-muted-foreground text-sm')">
          {{ formatShortBaseCurrency({ amount: line.assigned }) }}
        </span>
        <span :class="MOBILE_AVAILABLE_CLASS">
          <span :class="availableClass">{{ formatShortBaseCurrency({ amount: line.available }) }}</span>
        </span>
      </span>
      <BudgetLineBars :line="line" :goal="goalDisplay" :mode="rowBars" />
      <span class="text-muted-foreground mt-1 flex min-w-0 items-center justify-between gap-2 text-xs leading-4">
        <BudgetLineSpentText :line="line" class="truncate" />
        <BudgetGridGoalCaption
          v-if="goalDisplay"
          :display="goalDisplay"
          :text="goalText({ part: goalDisplay.caption.part })"
        />
      </span>
    </Button>
  </div>
</template>
