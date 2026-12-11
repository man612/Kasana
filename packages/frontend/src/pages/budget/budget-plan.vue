<script setup lang="ts">
import { config } from '@/common/config';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/common/dropdown-menu';
import PageWrapper from '@/components/common/page-wrapper.vue';
import { Button } from '@/components/lib/ui/button';
import { Callout } from '@/components/lib/ui/callout';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { Drawer, DrawerContent, DrawerTitle } from '@/components/lib/ui/drawer';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { useFormatCurrency } from '@/composable';
import { cn } from '@/lib/utils';
import { useCategoriesStore } from '@/stores/categories/categories';
import {
  BookOpenIcon,
  ChevronDownIcon,
  ChevronRightIcon,
  LayoutListIcon,
  ListChecksIcon,
  PanelRightIcon,
  PanelRightOpenIcon,
  PieChartIcon,
  PlusIcon,
  Settings2Icon,
  SlidersHorizontalIcon,
} from '@lucide/vue';
import { createReusableTemplate, useElementSize } from '@vueuse/core';
import { upperFirst } from 'lodash-es';
import { storeToRefs } from 'pinia';
import { computed, ref } from 'vue';
import { useI18n } from 'vue-i18n';

import BudgetLinesGrid from './components/budget-lines-grid.vue';
import BudgetPlanSkeleton from './components/budget-plan-skeleton.vue';
import BudgetSidePanelSkeleton from './components/budget-side-panel-skeleton.vue';
import BudgetOverviewStats from './components/budget-overview-stats.vue';
import BudgetSummaryStrip from './components/budget-summary-strip.vue';
import BudgetSidePanel from './components/budget-side-panel.vue';
import BudgetTrialNotice from './components/budget-trial-notice.vue';
import AssignPopover from './components/assign-popover.vue';
import LineDialog from './components/line-dialog.vue';
import ManageLayoutDialog from './components/manage-layout-dialog.vue';
import PeriodPicker from './components/period-picker.vue';
import LineActionsMenu from './components/line-actions-menu.vue';
import PlanSettingsSheet from './components/plan-settings-sheet.vue';
import UnbudgetedActivityFooter from './components/unbudgeted-activity-footer.vue';
import { useBudgetPlanData } from './composables/use-budget-plan-data';
import { useBudgetLineDialog } from './composables/use-budget-line-dialog';
import { ROW_BAR_MODES, type RowBarMode, useGridDisplayOptions } from './composables/use-grid-display-options';
import { useBudgetSelectionKeyboard } from './composables/use-budget-selection-keyboard';
import { useBudgetSelectionPanel } from './composables/use-budget-selection-panel';
import { useFrameLayout } from './composables/use-panel-layout';
import { amountToneClass, headerStats } from './helpers';

const { t } = useI18n();
const { formatBaseCurrency } = useFormatCurrency();
const { categoriesMap } = storeToRefs(useCategoriesStore());

const isSettingsOpen = ref(false);
const isLayoutOpen = ref(false);
const frameRef = ref<HTMLElement | null>(null);
// The desktop stats strip wraps at some widths, so everything sticking below it reads its measured height.
const stripRef = ref<HTMLElement | null>(null);
const { height: stripHeight } = useElementSize(stripRef, undefined, { box: 'border-box' });
// The floating panel is absolutely positioned inside the clipping frame, so the frame must be at least as tall.
const floatingPanelRef = ref<HTMLElement | null>(null);
const { height: floatingPanelHeight } = useElementSize(floatingPanelRef, undefined, { box: 'border-box' });
const { rowBars } = useGridDisplayOptions();
const { panelWidth, panelOpen, startResize, isNarrow, isPanelAttached, isPanelFloating, isPanelTab } = useFrameLayout({
  frameRef,
});

// Sits right under the sticky page title row, which is h-11.
const FRAME_STICKY_CLASS = 'sticky top-[calc(var(--header-height)+2.75rem)]';

const [DefineOptionsMenu, OptionsMenu] = createReusableTemplate();
const [DefineSettingsButton, SettingsButton] = createReusableTemplate();
const [DefineMobileToolbar, MobileToolbar] = createReusableTemplate();
const [DefineProgressLabel, ProgressLabel] = createReusableTemplate();

const ROW_BAR_OPTIONS = ROW_BAR_MODES.map((value) => ({
  value,
  labelKey: `budgetPlans.options.rowBar${upperFirst(value)}`,
}));

const {
  planId,
  plan,
  periods,
  selectedPeriodId,
  previousPeriod,
  view,
  isViewPlaceholder,
  hasLoadError,
  retryLoad,
  selectPeriod,
  progress,
  goalUnit,
  archivedLines,
  liveGroupIds,
  historyLineIds,
  pastActiveFrom,
} = useBudgetPlanData();

const {
  isPanelSheetOpen,
  selectMode,
  togglePanel,
  orderedLineIds,
  selection,
  selectedLines,
  openPanelIfHidden,
  toggleLine,
  openOverviewSheet,
  exitSelectMode,
  selectedLine,
  selectionAvailable,
  panelTabAvailable,
} = useBudgetSelectionPanel({ view, isNarrow, panelOpen });

const gridRef = ref<InstanceType<typeof BudgetLinesGrid> | null>(null);

const {
  selectGridLine,
  openSelectedBreakdown,
  restoreDrawerKeyboardFocus,
  enterSelectMode,
  cancelSelectMode,
  pickDrawerLineAction,
} = useBudgetSelectionKeyboard({
  frameRef,
  isNarrow,
  isPanelSheetOpen,
  selectMode,
  selectedLine,
  toggleLine,
  exitSelectMode,
  clearSelection: selection.clear,
  onLineAction: (args) => gridRef.value?.pickMenuAction(args),
});

const overviewStats = computed(() => (view.value ? headerStats({ view: view.value }) : undefined));

const { isLineDialogOpen, lineToEdit, lineGroupId, lineCategoryIds, openLineDialog } = useBudgetLineDialog({
  lines: () => plan.value?.lines,
});
</script>

<template>
  <PageWrapper>
    <div class="@container/budget-plan grid gap-2">
      <DefineOptionsMenu>
        <DropdownMenu>
          <DropdownMenuTrigger as-child>
            <Button
              variant="outline"
              :size="isNarrow ? 'sm' : 'default'"
              :class="isNarrow && '@max-lg/budget-plan:w-9 @max-lg/budget-plan:px-0'"
              :disabled="!plan || !view"
              :aria-label="$t('budgetPlans.options.title')"
            >
              <SlidersHorizontalIcon class="size-4" />
              <span class="hidden @lg/budget-plan:inline">{{ $t('budgetPlans.options.title') }}</span>
              <ChevronDownIcon class="text-muted-foreground hidden size-4 @lg/budget-plan:inline" />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end" class="min-w-48">
            <DropdownMenuLabel class="text-muted-foreground px-2 py-1.5 text-xs font-medium">
              {{ $t('budgetPlans.options.rowBars') }}
            </DropdownMenuLabel>
            <DropdownMenuRadioGroup
              :model-value="rowBars"
              @update:model-value="(value) => (rowBars = value as RowBarMode)"
            >
              <DropdownMenuRadioItem v-for="option in ROW_BAR_OPTIONS" :key="option.value" :value="option.value">
                {{ $t(option.labelKey) }}
              </DropdownMenuRadioItem>
            </DropdownMenuRadioGroup>
            <DropdownMenuSeparator />
            <DropdownMenuItem @select="isLayoutOpen = true">
              <LayoutListIcon class="size-4" />
              {{ $t('budgetPlans.options.manageLayout') }}
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      </DefineOptionsMenu>

      <DefineMobileToolbar>
        <div :class="cn('bg-card z-10', !selectMode && FRAME_STICKY_CLASS)">
          <div class="border-border bg-muted/40 flex items-center gap-1.5 border-b px-2 py-1.5">
            <Button size="sm" :disabled="!view" @click="openLineDialog({})">
              <PlusIcon class="size-4" />
              {{ $t('budgetPlans.grid.addLine') }}
            </Button>
            <DesktopOnlyTooltip :content="$t('budgetPlans.panel.overview')">
              <Button
                variant="outline"
                size="icon-sm"
                class="size-9"
                :disabled="!view"
                :aria-label="$t('budgetPlans.panel.overview')"
                @click="openOverviewSheet"
              >
                <PieChartIcon class="size-4" />
              </Button>
            </DesktopOnlyTooltip>
            <span class="flex-1" />
            <DesktopOnlyTooltip v-if="!selectMode" :content="$t('budgetPlans.grid.selectMode')">
              <Button
                variant="outline"
                size="icon-sm"
                class="size-9"
                :disabled="!view"
                :aria-label="$t('budgetPlans.grid.selectMode')"
                data-budget-select-mode-entry
                @click="enterSelectMode"
              >
                <ListChecksIcon class="size-4" />
              </Button>
            </DesktopOnlyTooltip>
            <OptionsMenu />
            <SettingsButton />
          </div>
        </div>
      </DefineMobileToolbar>

      <DefineSettingsButton>
        <DesktopOnlyTooltip :content="$t('budgetPlans.settings.title')">
          <Button
            variant="outline"
            :size="isNarrow ? 'icon-sm' : 'icon'"
            :class="isNarrow && 'size-9'"
            :disabled="!plan"
            :aria-label="$t('budgetPlans.settings.title')"
            @click="isSettingsOpen = true"
          >
            <Settings2Icon class="size-4" />
          </Button>
        </DesktopOnlyTooltip>
      </DefineSettingsButton>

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
          {{ plan?.plan.name ?? $t('budgetPlans.title') }}
        </h1>
        <span aria-hidden="true" class="text-muted-foreground/50 text-2xl font-light select-none">/</span>
        <PeriodPicker
          class="shrink-0"
          :compact="isNarrow"
          :periods="periods ?? []"
          :selected-id="selectedPeriodId"
          @select="(periodId) => selectPeriod({ periodId })"
        />
        <ProgressLabel v-if="!isNarrow" />
        <Button
          as-child
          variant="ghost"
          :size="isNarrow ? 'icon-sm' : 'sm'"
          class="text-muted-foreground ml-auto shrink-0"
        >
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

      <BudgetTrialNotice />

      <section
        ref="frameRef"
        :class="
          cn(
            'border-border bg-card grid min-w-0 overflow-clip rounded-lg border max-md:-mx-4 max-md:rounded-none max-md:border-x-0',
            isPanelAttached && 'grid-cols-[minmax(0,1fr)_var(--panel-width)]',
            isPanelTab && 'grid-cols-[minmax(0,1fr)_2.75rem]',
            isPanelFloating && 'min-h-[calc(var(--strip-h)+var(--floating-panel-h)+1.25rem+2px)]',
          )
        "
        :style="{
          '--panel-width': `${panelWidth}px`,
          '--strip-h': `${stripHeight}px`,
          '--floating-panel-h': `${floatingPanelHeight}px`,
        }"
      >
        <div class="relative min-w-0">
          <div
            v-if="isNarrow && selectMode"
            :class="
              cn(
                'border-border bg-card z-10 flex items-center justify-between gap-2 border-b px-2 py-1.5',
                FRAME_STICKY_CLASS,
              )
            "
          >
            <Button variant="ghost" size="sm" data-budget-select-mode-cancel @click="cancelSelectMode">
              {{ $t('common.actions.cancel') }}
            </Button>
            <span class="text-sm font-semibold">{{ $t('budgetPlans.grid.selectedCount', selection.count.value) }}</span>
            <Button
              variant="ghost"
              size="sm"
              class="text-primary-text"
              @click="selection.toggleMany({ lineIds: orderedLineIds })"
            >
              {{ $t('budgetPlans.grid.selectAll') }}
            </Button>
          </div>

          <div
            v-else-if="!isNarrow"
            ref="stripRef"
            :class="
              cn('border-border bg-card z-10 flex min-w-0 items-center gap-4 border-b px-4 py-2', FRAME_STICKY_CLASS)
            "
          >
            <BudgetSummaryStrip
              v-if="view?.pool"
              :plan-id="planId"
              :view="view"
              :previous-period="previousPeriod"
              :zero-sum="plan?.plan.zeroSum ?? false"
            />
            <BudgetOverviewStats
              v-if="overviewStats"
              :overview-stats="overviewStats"
              :has-pool="Boolean(view?.pool)"
              :format-base-currency="formatBaseCurrency"
              placement="strip"
            />

            <div class="ml-auto flex shrink-0 items-center gap-2">
              <OptionsMenu />
              <SettingsButton />
              <DesktopOnlyTooltip :content="$t('budgetPlans.panel.summary')">
                <Button
                  variant="outline"
                  size="icon"
                  :class="cn(panelOpen && 'text-primary-text')"
                  :disabled="!view"
                  :aria-label="$t('budgetPlans.panel.summary')"
                  :aria-pressed="panelOpen"
                  @click="togglePanel"
                >
                  <PanelRightIcon class="size-4" />
                </Button>
              </DesktopOnlyTooltip>
            </div>
          </div>

          <MobileToolbar v-if="isNarrow && (hasLoadError || !view)" />

          <Callout v-if="hasLoadError" variant="destructive" class="m-4">
            <p>{{ $t('budgetPlans.loadError') }}</p>
            <Button variant="outline" size="sm" class="mt-3" @click="retryLoad">
              {{ $t('common.actions.retry') }}
            </Button>
          </Callout>

          <BudgetPlanSkeleton v-else-if="!view" :narrow="isNarrow" />

          <div
            v-else
            :inert="isViewPlaceholder"
            :class="cn('min-w-0 transition-opacity', isViewPlaceholder && 'opacity-60')"
          >
            <BudgetSummaryStrip
              v-if="view.pool && isNarrow"
              class="border-border border-b px-4 py-2.5"
              :plan-id="planId"
              :view="view"
              :previous-period="previousPeriod"
              :zero-sum="plan?.plan.zeroSum ?? false"
            />

            <MobileToolbar v-if="isNarrow" />

            <div v-if="isPanelFloating" class="sticky top-[calc(var(--header-height)+2.75rem+var(--strip-h))] z-20 h-0">
              <aside
                ref="floatingPanelRef"
                class="border-border bg-card absolute top-2.5 right-2.5 flex max-h-[calc(100dvh-var(--header-height)-3.75rem-var(--strip-h))] w-(--panel-width) max-w-[calc(100%-1.25rem)] overflow-hidden rounded-lg border shadow-2xl"
              >
                <div
                  class="border-border bg-muted/40 hover:bg-primary/20 flex w-6 shrink-0 cursor-col-resize touch-none flex-col items-center justify-center border-r transition-colors"
                  role="separator"
                  aria-orientation="vertical"
                  :aria-label="$t('budgetPlans.panel.resize')"
                  @pointerdown="startResize"
                >
                  <DesktopOnlyTooltip :content="$t('budgetPlans.panel.collapse')">
                    <Button
                      variant="ghost"
                      size="icon-sm"
                      class="h-6 w-5"
                      :aria-label="$t('budgetPlans.panel.collapse')"
                      @pointerdown.stop
                      @click="panelOpen = false"
                    >
                      <ChevronRightIcon class="size-4" />
                    </Button>
                  </DesktopOnlyTooltip>
                </div>
                <ScrollArea
                  class="min-w-0 flex-1"
                  viewport-class="max-h-[calc(100dvh-var(--header-height)-3.75rem-var(--strip-h))] p-4"
                >
                  <BudgetSidePanel
                    v-if="plan"
                    :plan-id="planId"
                    :cadence="plan.plan.cadence"
                    :unit="goalUnit"
                    :view="view"
                    :lines="selectedLines"
                    @close="selection.clear()"
                    @select-line="(lineId) => toggleLine({ lineId })"
                  />
                </ScrollArea>
              </aside>
            </div>

            <BudgetLinesGrid
              ref="gridRef"
              :plan-id="planId"
              :account-ids="plan?.accountIds ?? []"
              :view="view"
              :plan-carry-policy="plan?.plan.carryPolicy"
              :archived-lines="archivedLines"
              :history-line-ids="historyLineIds"
              :selected-ids="selection.selectedIds.value"
              :selection-available="selectionAvailable"
              :state-of="selection.stateOf"
              :live-group-ids="liveGroupIds"
              :unit="goalUnit"
              :row-bars="rowBars"
              :narrow="isNarrow"
              :select-mode="isNarrow && selectMode"
              @edit="(line) => openLineDialog({ line })"
              @add-line="(groupId) => openLineDialog({ groupId })"
              @select="selectGridLine"
              @toggle="(payload) => (selection.toggle(payload), !selectMode && openPanelIfHidden())"
              @toggle-many="(lineIds) => (selection.toggleMany({ lineIds }), !selectMode && openPanelIfHidden())"
              @clear-selection="selection.clear()"
              @open-panel="openSelectedBreakdown"
            />

            <UnbudgetedActivityFooter
              :entries="view.unbudgeted"
              :categories-map="categoriesMap"
              :format-base-currency="formatBaseCurrency"
              :is-narrow="isNarrow"
              @add-line="openLineDialog"
            />
          </div>
        </div>

        <aside
          v-if="!hasLoadError && isPanelAttached"
          :inert="isViewPlaceholder"
          :class="cn('border-border relative border-l transition-opacity', isViewPlaceholder && 'opacity-60')"
        >
          <div
            role="separator"
            aria-orientation="vertical"
            :aria-label="$t('budgetPlans.panel.resize')"
            class="hover:bg-primary/40 active:bg-primary/60 absolute inset-y-0 -left-1 z-10 w-2 cursor-col-resize touch-none transition-colors"
            @pointerdown="startResize"
          />
          <div :class="FRAME_STICKY_CLASS">
            <ScrollArea viewport-class="max-h-[calc(100dvh-var(--header-height)-3.75rem)] p-4">
              <BudgetSidePanel
                v-if="view && plan"
                :plan-id="planId"
                :cadence="plan.plan.cadence"
                :unit="goalUnit"
                :view="view"
                :lines="selectedLines"
                @close="selection.clear()"
                @select-line="(lineId) => toggleLine({ lineId })"
              />
              <BudgetSidePanelSkeleton v-else />
            </ScrollArea>
          </div>
        </aside>

        <Button
          v-else-if="!hasLoadError && isPanelTab"
          variant="ghost"
          class="border-border bg-muted/40 h-auto items-start rounded-none border-l px-0 py-3"
          :aria-label="$t('budgetPlans.panel.open')"
          @click="panelOpen = true"
        >
          <span class="sticky top-[calc(var(--header-height)+3.25rem)] flex flex-col items-center gap-3">
            <PanelRightOpenIcon class="text-muted-foreground size-4" />
            <span
              v-if="selection.count.value"
              class="bg-primary text-primary-foreground rounded-full px-1.5 text-[11px] font-semibold tabular-nums"
            >
              {{ selection.count.value }}
            </span>
            <span
              :class="
                cn(
                  'rotate-180 text-xs font-semibold tabular-nums [writing-mode:vertical-rl]',
                  amountToneClass({ amount: panelTabAvailable }),
                )
              "
            >
              {{ formatBaseCurrency(panelTabAvailable) }} ·
              {{ $t('budgetPlans.grid.available') }}
            </span>
          </span>
        </Button>
      </section>

      <Drawer v-model:open="isPanelSheetOpen">
        <DrawerContent class="h-[88dvh]" @close-auto-focus="restoreDrawerKeyboardFocus">
          <DrawerTitle class="sr-only">{{ $t('budgetPlans.panel.summary') }}</DrawerTitle>
          <div class="min-h-0 flex-1 overflow-y-auto px-4 pb-4">
            <template v-if="view && plan">
              <BudgetSidePanel
                drawer
                :plan-id="planId"
                :cadence="plan.plan.cadence"
                :unit="goalUnit"
                :view="view"
                :lines="selectedLines"
                @select-line="(lineId) => toggleLine({ lineId })"
              >
                <template v-if="!selectedLines.length && overviewStats" #summary>
                  <BudgetOverviewStats
                    :overview-stats="overviewStats"
                    :format-base-currency="formatBaseCurrency"
                    placement="drawer"
                  />
                </template>
                <template v-if="selectedLine" #actions>
                  <AssignPopover :plan-id="planId" :period-id="view.period.id" :line="selectedLine">
                    <Button size="sm">{{ $t('budgetPlans.pool.assign') }}</Button>
                  </AssignPopover>
                  <LineActionsMenu
                    v-if="!archivedLines.some((line) => line.id === selectedLine?.lineId)"
                    @pick="(action) => pickDrawerLineAction({ action })"
                  />
                </template>
              </BudgetSidePanel>
            </template>
          </div>
        </DrawerContent>
      </Drawer>

      <LineDialog
        v-model:open="isLineDialogOpen"
        :plan-id="planId"
        :line="lineToEdit"
        :lines="plan?.lines ?? []"
        :period-lines="pastActiveFrom ? view?.lines : undefined"
        :active-from="pastActiveFrom"
        :groups="view?.groups ?? []"
        :group-id="lineGroupId"
        :initial-category-ids="lineCategoryIds"
      />

      <ManageLayoutDialog
        v-if="plan && view"
        v-model:open="isLayoutOpen"
        :plan-id="planId"
        :lines="plan.lines"
        :groups="view.groups"
      />

      <PlanSettingsSheet v-if="plan" v-model:open="isSettingsOpen" :plan="plan" />
    </div>
  </PageWrapper>
</template>
