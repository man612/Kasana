<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Drawer, DrawerContent, DrawerTitle } from '@/components/lib/ui/drawer';
import type { BudgetPlanCadence, BudgetPlanPeriodView, BudgetPlanPeriodViewLine } from '@bt/shared/types';

import type { headerStats } from '../helpers';
import type { GoalPeriodUnit } from '../helpers/goal-presentation';
import AssignPopover from './assign-popover.vue';
import BudgetOverviewStats from './budget-overview-stats.vue';
import BudgetSidePanel from './budget-side-panel.vue';
import LineActionsMenu from './line-actions-menu.vue';

defineProps<{
  content: { view: BudgetPlanPeriodView; cadence: BudgetPlanCadence } | null;
  planId: string;
  unit: GoalPeriodUnit;
  lines: BudgetPlanPeriodViewLine[];
  overviewStats?: ReturnType<typeof headerStats>;
  formatBaseCurrency: (amount: number) => string;
  selectedLine?: BudgetPlanPeriodViewLine;
  canPickLineAction: boolean;
}>();
const open = defineModel<boolean>('open', { required: true });
const emit = defineEmits<{
  'close-auto-focus': [event: Event];
  'select-line': [lineId: string];
  'pick-line-action': [action: 'edit' | 'archive' | 'delete'];
}>();
</script>

<template>
  <Drawer v-model:open="open">
    <DrawerContent class="h-[88dvh]" @close-auto-focus="emit('close-auto-focus', $event)">
      <DrawerTitle class="sr-only">{{ $t('budgetPlans.panel.summary') }}</DrawerTitle>
      <div class="min-h-0 flex-1 overflow-y-auto px-4 pb-4">
        <template v-if="content">
          <BudgetSidePanel
            drawer
            :plan-id="planId"
            :cadence="content.cadence"
            :unit="unit"
            :view="content.view"
            :lines="lines"
            @select-line="emit('select-line', $event)"
          >
            <template v-if="!lines.length && overviewStats" #summary>
              <BudgetOverviewStats
                :overview-stats="overviewStats"
                :format-base-currency="formatBaseCurrency"
                placement="drawer"
              />
            </template>
            <template v-if="selectedLine" #actions>
              <AssignPopover :plan-id="planId" :period-id="content.view.period.id" :line="selectedLine">
                <Button size="sm">{{ $t('budgetPlans.pool.assign') }}</Button>
              </AssignPopover>
              <LineActionsMenu v-if="canPickLineAction" @pick="emit('pick-line-action', $event)" />
            </template>
          </BudgetSidePanel>
        </template>
      </div>
    </DrawerContent>
  </Drawer>
</template>
