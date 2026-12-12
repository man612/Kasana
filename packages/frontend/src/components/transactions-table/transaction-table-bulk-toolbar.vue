<script setup lang="ts">
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/common/dropdown-menu';
import LayoutCollapse from '@/components/common/layout-collapse.vue';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import SelectionTotals from '@/components/transactions-list/selection-totals.vue';
import type { SelectedTotals } from '@/composable/transaction-selection';
import type { TransactionsSummaryResponse } from '@bt/shared/types';
import { GroupIcon, ListPlusIcon, PencilIcon, PlusIcon, Trash2Icon, XIcon } from '@lucide/vue';

defineProps<{
  checkboxesVisible: boolean;
  isMobileMode: boolean;
  selectedCount: number;
  selectedTotals: SelectedTotals;
  matchingSummary?: TransactionsSummaryResponse;
  isBulkLoading: boolean;
  isGroupingBlocked: boolean;
  hasExternalSelected: boolean;
}>();

const emit = defineEmits<{
  'request-edit': [];
  'request-create-group': [];
  'request-add-to-group': [];
  'request-delete': [];
  'clear-selection': [];
}>();
</script>

<template>
  <LayoutCollapse :open="checkboxesVisible" class="shrink-0">
    <!-- `min-h-12` keeps the unselected and selected states the same height, so selecting
         a row does not shift the table. -->
    <div class="@container/bulk-toolbar flex min-h-12 flex-wrap items-center gap-x-3 gap-y-1.5 border-b px-3 py-2">
      <SelectionTotals
        v-if="selectedCount > 0 || matchingSummary"
        :totals="selectedCount > 0 ? selectedTotals : matchingSummary!"
        :selected-count="selectedCount > 0 ? selectedCount : matchingSummary!.count"
        :matching="selectedCount === 0"
      />
      <span v-else class="text-muted-foreground text-sm">
        {{ $t('transactions.table.hint') }}
      </span>

      <!-- Narrow layout: collapse the action buttons to icon-only so they fit
           one row alongside "N selected" + Cancel. The Cancel control is always
           an icon button (X) – the ghost text version reads as a stray label
           rather than a button. -->
      <Transition
        enter-active-class="transition-[opacity,transform,max-height] duration-200 ease-out motion-reduce:transition-none"
        enter-from-class="max-h-0 -translate-y-1 opacity-0"
        enter-to-class="max-h-24 translate-y-0 opacity-100"
        leave-active-class="transition-[opacity,transform,max-height] duration-150 ease-in motion-reduce:transition-none"
        leave-from-class="max-h-24 translate-y-0 opacity-100"
        leave-to-class="max-h-0 -translate-y-1 opacity-0"
      >
        <div v-if="selectedCount > 0" class="flex flex-wrap items-center gap-2">
          <DesktopOnlyTooltip :content="$t('transactions.bulkEdit.editButton')" :disabled="!isMobileMode">
            <Button
              variant="outline"
              :size="isMobileMode ? 'icon-sm' : 'sm'"
              :disabled="isBulkLoading"
              :aria-label="isMobileMode ? $t('transactions.bulkEdit.editButton') : undefined"
              @click="emit('request-edit')"
            >
              <PencilIcon class="size-4" />
              <template v-if="!isMobileMode">
                {{ $t('transactions.bulkEdit.editButton') }}
              </template>
            </Button>
          </DesktopOnlyTooltip>

          <DropdownMenu>
            <!-- Tooltip wraps the trigger (not nested inside) – reka-ui's as-child
               can't merge a click handler through the tooltip's fragment root. -->
            <DesktopOnlyTooltip
              :content="$t('transactions.transactionGroups.bulkActions.groupButton')"
              :disabled="!isMobileMode"
            >
              <span class="inline-flex">
                <DropdownMenuTrigger as-child>
                  <Button
                    variant="outline"
                    :size="isMobileMode ? 'icon-sm' : 'sm'"
                    :disabled="isBulkLoading || isGroupingBlocked"
                    :aria-label="
                      isMobileMode ? $t('transactions.transactionGroups.bulkActions.groupButton') : undefined
                    "
                  >
                    <GroupIcon class="size-4" />
                    <template v-if="!isMobileMode">
                      {{ $t('transactions.transactionGroups.bulkActions.groupButton') }}
                    </template>
                  </Button>
                </DropdownMenuTrigger>
              </span>
            </DesktopOnlyTooltip>
            <DropdownMenuContent align="end" class="min-w-48">
              <DropdownMenuItem :disabled="selectedCount < 2" @select="emit('request-create-group')">
                <PlusIcon class="mr-2 size-4" />
                {{ $t('transactions.transactionGroups.bulkActions.createNewGroup') }}
              </DropdownMenuItem>
              <DropdownMenuItem @select="emit('request-add-to-group')">
                <ListPlusIcon class="mr-2 size-4" />
                {{ $t('transactions.transactionGroups.bulkActions.addToExistingGroup') }}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>

          <!-- Disabled-by-external-selection: ResponsiveTooltip so touch users can
             tap the disabled button and read the reason as a popover (a regular
             hover-only tooltip would never surface on mobile). -->
          <ResponsiveTooltip
            v-if="hasExternalSelected"
            content-class-name="max-w-75"
            :content="$t('transactions.bulkDelete.externalTooltip')"
          >
            <span class="inline-flex">
              <Button
                variant="soft-destructive"
                :size="isMobileMode ? 'icon-sm' : 'sm'"
                disabled
                :aria-label="isMobileMode ? $t('transactions.bulkDelete.button') : undefined"
              >
                <Trash2Icon class="size-4" />
                <template v-if="!isMobileMode">
                  {{ $t('transactions.bulkDelete.button') }}
                </template>
              </Button>
            </span>
          </ResponsiveTooltip>
          <DesktopOnlyTooltip v-else :content="$t('transactions.bulkDelete.button')" :disabled="!isMobileMode">
            <Button
              variant="soft-destructive"
              :size="isMobileMode ? 'icon-sm' : 'sm'"
              :disabled="isBulkLoading"
              :aria-label="isMobileMode ? $t('transactions.bulkDelete.button') : undefined"
              @click="emit('request-delete')"
            >
              <Trash2Icon class="size-4" />
              <template v-if="!isMobileMode">
                {{ $t('transactions.bulkDelete.button') }}
              </template>
            </Button>
          </DesktopOnlyTooltip>

          <DesktopOnlyTooltip :content="$t('transactions.bulkEdit.cancelSelection')">
            <Button
              variant="ghost"
              size="icon-sm"
              :disabled="isBulkLoading"
              :aria-label="$t('transactions.bulkEdit.cancelSelection')"
              @click="emit('clear-selection')"
            >
              <XIcon class="size-4" />
            </Button>
          </DesktopOnlyTooltip>
        </div>
      </Transition>
    </div>
  </LayoutCollapse>
</template>
