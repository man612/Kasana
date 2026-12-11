<template>
  <PageWrapper>
    <DefineTableSettings v-slot="{ anchor }">
      <ColumnConfigPopover
        v-model:open="isTableSettingsOpen"
        trigger-variant="secondary"
        :anchor="anchor"
        :configurable-columns="configurableColumns"
        @toggle="toggleColumn"
        @reorder="reorderColumns"
        @reset="resetToDefaults"
      >
        <template #settings>
          <div class="flex items-center justify-between gap-2 rounded-md px-2 py-2">
            <span class="flex flex-col">
              <span class="text-sm font-medium">{{
                $t('transactions.table.columnConfig.alwaysShowLockedCells.label')
              }}</span>
              <span class="text-muted-foreground text-xs">
                {{ $t('transactions.table.columnConfig.alwaysShowLockedCells.description') }}
              </span>
            </span>
            <Switch
              :model-value="alwaysShowLockedCells"
              @update:model-value="(value) => setAlwaysShowLockedCells(!!value)"
            />
          </div>
        </template>
      </ColumnConfigPopover>
    </DefineTableSettings>

    <DefineListResults>
      <RecordsListSurface
        :is-fetched="isFetched"
        :time-grouping="isChronological ? timeGrouping : 'none'"
        :show-time="showTime"
        :show-checkboxes="showCheckboxes"
        :time-ascending="sorting.order === SORT_DIRECTIONS.asc"
        :time-group-range="timeGroupRange"
        :content-filters-active="contentFiltersActive"
        :transactions="transactionsPages?.pages.flat() ?? []"
        :has-next-page="hasNextPage"
        :is-fetching-next-page="isFetchingNextPage"
        :selection-scope-key="selectionScopeKey"
        :matching="matching"
        :register-list="registerList"
        @fetch-next-page="fetchNextPage"
      />
    </DefineListResults>

    <DefineTrashLink>
      <Button
        variant="secondary"
        :data-trash-empty="isTrashEmpty ? 'true' : undefined"
        :class="isTrashEmpty && 'opacity-55'"
        @click="openTrash"
      >
        <Trash2Icon class="size-4" />
        {{ $t('navigation.trash') }}
      </Button>
    </DefineTrashLink>

    <div
      ref="pageContentRef"
      :class="[
        'flex h-[calc(100dvh-var(--header-height)-var(--bottom-navbar-height,0px)-32px)] min-h-0 flex-col gap-4 overflow-hidden',
        // Keep the filter and selection controls above the independently scrolling
        // list/table viewport, accounting for the measured mobile bottom bar.
      ]"
    >
      <!-- Mobile compact layout: filters behind a dialog button, user toggles
           between the compact list and the full table. -->
      <template v-if="showMobileLayout">
        <div class="flex shrink-0 flex-wrap items-center justify-between gap-x-2 gap-y-1">
          <NavigationSectionTitle
            section="transactions"
            :label="$t('navigation.transactions')"
            class="text-base font-semibold tracking-tight"
          />
          <div class="ml-auto flex min-w-0 items-center gap-1">
            <!-- Scrolling is handled by ResponsiveDialog's internal scroll wrapper –
                 an extra scroll container here would clip the panel instead -->
            <FiltersDialog v-model:open="isFiltersDialogOpen" icon-only :is-any-filters-applied="isAnyFiltersApplied">
              <!-- Filters auto-apply (debounced), so the panel's Apply button is
                   permanently suppressed via is-filters-out-of-sync=false -->
              <FiltersPanel
                v-model:filters="filters"
                :is-reset-button-disabled="isResetButtonDisabled"
                :is-filters-out-of-sync="false"
                @reset-filters="resetFiltersAndView"
              />
            </FiltersDialog>

            <SavedViewsMenu
              v-model:filters="filters"
              v-model:sorting="sorting"
              secondary-trigger
              @applied="applyFilters"
            >
              <template #list-settings="{ close }">
                <TransactionTimeGroupingOptions
                  :model-value="timeGrouping"
                  v-model:show-time="showTime"
                  v-model:show-checkboxes="showCheckboxes"
                  :hide-grouping="activeView === 'table'"
                  :unavailable="!isChronological"
                  @update:model-value="setTimeGrouping"
                  @selected="close"
                />
              </template>
            </SavedViewsMenu>

            <span ref="moreMenuAnchor" class="inline-flex shrink-0">
              <DropdownMenu>
                <DropdownMenuTrigger as-child>
                  <span class="inline-flex">
                    <DesktopOnlyTooltip :content="$t('common.actions.more')">
                      <Button variant="secondary" size="icon" :aria-label="$t('common.actions.more')">
                        <EllipsisIcon class="size-4" />
                      </Button>
                    </DesktopOnlyTooltip>
                  </span>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end" @close-auto-focus="onMoreMenuCloseAutoFocus">
                  <DropdownMenuRadioGroup
                    :model-value="activeView"
                    @update:model-value="(view) => setActiveView(view as TransactionsView)"
                  >
                    <DropdownMenuRadioItem value="list">
                      <ListIcon class="size-4" />
                      {{ $t('transactions.table.viewToggle.list') }}
                    </DropdownMenuRadioItem>
                    <DropdownMenuRadioItem value="table">
                      <Table2Icon class="size-4" />
                      {{ $t('transactions.table.viewToggle.table') }}
                    </DropdownMenuRadioItem>
                  </DropdownMenuRadioGroup>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem v-if="activeView === 'table'" @select="isTableSettingsRequested = true">
                    <SettingsIcon class="size-4" />
                    {{ $t('transactions.table.columnConfig.title') }}
                  </DropdownMenuItem>
                  <DropdownMenuItem @select="enterFullscreen">
                    <Maximize2Icon class="size-4" />
                    {{ $t('transactions.table.fullscreen.enter') }}
                  </DropdownMenuItem>
                  <DropdownMenuItem
                    :data-trash-empty="isTrashEmpty ? 'true' : undefined"
                    :class="isTrashEmpty && 'opacity-55'"
                    @select="openTrash"
                  >
                    <Trash2Icon class="size-4" />
                    {{ $t('navigation.trash') }}
                  </DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>
              <TableSettings v-if="activeView === 'table' && moreMenuAnchor" :anchor="moreMenuAnchor" />
            </span>
          </div>
        </div>

        <template v-if="activeView === 'list'">
          <!-- Pinned upcoming section: subscriptions due plus pending plans. Hidden
               when any filter is active or the user has opted it out. -->
          <UpcomingSection v-if="showUpcomingSection" @toggle-hide="toggleHideUpcoming" />

          <ListResults />
        </template>
      </template>

      <!-- Desktop list view: sticky filters sidebar on the left + the casual
           list of transactions on the right. The view toggle sits at the top
           of the sidebar so it stays in the page's top-left corner. -->
      <div v-if="showDesktopListLayout" class="flex min-h-0 flex-1 gap-4">
        <Card class="flex w-87.5 shrink-0 flex-col gap-3 overflow-hidden p-4">
          <div class="flex flex-wrap items-center gap-2">
            <DesktopViewSelector sidebar :view="desktopView" @select="setActiveView" />

            <SavedViewsMenu v-model:filters="filters" v-model:sorting="sorting" block @applied="applyFilters">
              <template #list-settings="{ close }">
                <TransactionTimeGroupingOptions
                  :model-value="timeGrouping"
                  v-model:show-time="showTime"
                  v-model:show-checkboxes="showCheckboxes"
                  :unavailable="!isChronological"
                  @update:model-value="setTimeGrouping"
                  @selected="close"
                />
              </template>
            </SavedViewsMenu>
            <TrashLink />
          </div>

          <ScrollArea class="-mx-4 min-h-0 flex-1">
            <div class="px-4">
              <!-- Filters auto-apply (debounced); panel's Apply button is
                   permanently suppressed via is-filters-out-of-sync=false. -->
              <FiltersPanel
                v-model:filters="filters"
                :is-reset-button-disabled="isResetButtonDisabled"
                :is-filters-out-of-sync="false"
                surface="card"
                @reset-filters="resetFiltersAndView"
              />
            </div>
          </ScrollArea>
        </Card>

        <div class="flex min-h-0 min-w-0 flex-1 flex-col gap-3">
          <!-- Pinned upcoming section: subscriptions due plus pending plans. Hidden
               when any filter is active or the user has opted it out. -->
          <UpcomingSection v-if="showUpcomingSection" @toggle-hide="toggleHideUpcoming" />

          <ListResults />
        </div>
      </div>

      <Card v-if="showDesktopToolbar" class="shrink-0">
        <FiltersToolbar
          v-model:filters="filters"
          :is-reset-button-disabled="isResetButtonDisabled"
          @reset-filters="resetFiltersAndView"
        >
          <template #prefix>
            <div class="mr-2 mb-2 inline-block align-top">
              <DesktopViewSelector :view="desktopView" @select="setActiveView" />
            </div>
            <div class="mr-2 mb-2 inline-block align-top">
              <SavedViewsMenu v-model:filters="filters" v-model:sorting="sorting" @applied="applyFilters">
                <template #list-settings>
                  <TransactionTimeGroupingOptions
                    :model-value="timeGrouping"
                    v-model:show-time="showTime"
                    v-model:show-checkboxes="showCheckboxes"
                    hide-grouping
                  />
                </template>
              </SavedViewsMenu>
            </div>
          </template>

          <template #actions>
            <TableSettings />
            <TrashLink />
            <DesktopOnlyTooltip :content="$t('transactions.table.fullscreen.enter')">
              <Button
                variant="secondary"
                size="icon"
                :aria-label="$t('transactions.table.fullscreen.enter')"
                @click="enterFullscreen"
              >
                <Maximize2Icon class="size-4" />
              </Button>
            </DesktopOnlyTooltip>
          </template>
        </FiltersToolbar>
      </Card>

      <RecordsTableSurface
        ref="tableRef"
        :is-fullscreen="isFullscreenMode"
        :show-table="showTableCard"
        :transactions="transactionsPages?.pages.flat() ?? []"
        :visible-columns="visibleColumns"
        :show-time="showTime"
        :show-checkboxes="showCheckboxes"
        :sorting="sorting"
        :has-next-page="hasNextPage"
        :is-fetching-next-page="isFetchingNextPage"
        :is-fetched="isFetched"
        :is-mobile-mode="isMobileMode"
        :selection-scope-key="selectionScopeKey"
        :matching="matching"
        :always-show-locked-cells="alwaysShowLockedCells"
        @resize-column="setColumnWidth"
        @sorting-change="onSortingChange"
        @fetch-next-page="fetchNextPage"
        @reset-filters="resetFiltersAndView"
      >
        <template #focus-tools>
          <RecordsFocusToolbar
            v-model:filters="filters"
            v-model:filters-dialog-open="isFiltersDialogOpen"
            :is-mobile-mode="isMobileMode"
            :is-touch-pointer="isTouchPointer"
            :is-reset-button-disabled="isResetButtonDisabled"
            :is-any-filters-applied="isAnyFiltersApplied"
            @reset-filters="resetFiltersAndView"
            @exit="exitFullscreen"
          >
            <template #table-settings><TableSettings /></template>
          </RecordsFocusToolbar>
        </template>

        <template #upcoming>
          <UpcomingSection v-if="showUpcomingSection && showTableCard" @toggle-hide="toggleHideUpcoming" />
        </template>
      </RecordsTableSurface>
    </div>
  </PageWrapper>
</template>

<script lang="ts" setup>
import PageWrapper from '@/components/common/page-wrapper.vue';
import { Button } from '@/components/lib/ui/button';
import { Switch } from '@/components/lib/ui/switch';
import { Card } from '@/components/lib/ui/card';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { ROUTES_NAMES } from '@/routes/constants';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import NavigationSectionTitle from '@/components/sidebar/navigation-section-title.vue';
import FiltersDialog from '@/components/records-filters/filters-dialog.vue';
import FiltersPanel from '@/components/records-filters/index.vue';
import { useTransactionsWithFilters } from '@/components/records-filters/transactions-with-filters';
import { useTransactionTimeGrouping } from '@/components/transactions-list/use-transaction-time-grouping';
import TransactionTimeGroupingOptions from './components/transaction-time-grouping-options.vue';
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD } from '@bt/shared/types';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/common/dropdown-menu';
import { EllipsisIcon, ListIcon, Maximize2Icon, SettingsIcon, Table2Icon, Trash2Icon } from '@lucide/vue';
import { createReusableTemplate } from '@vueuse/core';
import { computed, ref, useTemplateRef } from 'vue';
import { useRouter } from 'vue-router';

import type { TransactionsView } from '@/api/user-settings';

import DesktopViewSelector from './components/desktop-view-selector.vue';
import FiltersToolbar from './components/filters-toolbar.vue';
import SavedViewsMenu from './components/saved-views-menu.vue';
import RecordsFocusToolbar from './components/records-focus-toolbar.vue';
import RecordsListSurface from './components/records-list-surface.vue';
import RecordsTableSurface from './components/records-table-surface.vue';
import ColumnConfigPopover from '@/components/common/column-config-popover.vue';
import { DEFAULT_SORTING, type TableSorting } from '@/components/transactions-table/columns';
import { useTableColumns } from '@/components/transactions-table/use-table-columns';
import { useRecordsFilterSession } from './components/use-records-filter-session';
import { useRecordsLayout } from './components/use-records-layout';
import UpcomingSection from './components/upcoming-section.vue';
import { useUserSettings } from '@/composable/data-queries/user-settings';
import { useTransactionsTrash } from '@/pages/transactions-trash/use-transactions-trash';
import { useNotificationCenter } from '@/components/notification-center';
import { useI18n } from 'vue-i18n';

const sorting = ref<TableSorting>({ ...DEFAULT_SORTING });
const {
  mode: timeGrouping,
  setMode: setTimeGrouping,
  showTime,
  showCheckboxes,
} = useTransactionTimeGrouping({
  defaultMode: 'day',
});
const isChronological = computed(() => sorting.value.sortBy === TRANSACTION_SORT_FIELD.time);

const {
  isResetButtonDisabled,
  isAnyFiltersApplied,
  resetFilters,
  applyFilters,
  filters,
  appliedFilters,
  transactionsPages,
  fetchNextPage,
  hasNextPage,
  isFetchingNextPage,
  isFetched,
  transactionsListRef,
  matching,
} = useTransactionsWithFilters({ sorting, withSummary: true });

const { visibleColumns, configurableColumns, toggleColumn, reorderColumns, setColumnWidth, resetToDefaults } =
  useTableColumns();

const {
  pageContentRef,
  isMobileMode,
  desktopView,
  alwaysShowLockedCells,
  setAlwaysShowLockedCells,
  activeView,
  setActiveView,
  showMobileLayout,
  showDesktopListLayout,
  showDesktopToolbar,
  isFullscreenMode,
  isTouchPointer,
  enterFullscreen,
  exitFullscreen,
  showTableCard,
} = useRecordsLayout();

const [DefineTableSettings, TableSettings] = createReusableTemplate<{ anchor?: HTMLElement | null }>();
const [DefineTrashLink, TrashLink] = createReusableTemplate();
const [DefineListResults, ListResults] = createReusableTemplate();

const { data: userSettings, patch: patchSettings } = useUserSettings();
const { data: trashEntries, isFetched: isTrashFetched, isError: isTrashError } = useTransactionsTrash();
const isTrashEmpty = computed(() => isTrashFetched.value && !isTrashError.value && trashEntries.value?.length === 0);
const { addWarningNotification } = useNotificationCenter();
const { t } = useI18n();
const openTrash = () => {
  if (isTrashEmpty.value) {
    addWarningNotification(t('transactions.trashPage.emptyTitle'));
    return;
  }
  void router.push({ name: ROUTES_NAMES.transactionsTrash });
};

/**
 * The pinned Upcoming section is shown in every layout, only when no filter is
 * active, and only when the user has not opted it out via the hide-upcoming
 * toggle.
 */
const showUpcomingSection = computed(
  () => !isAnyFiltersApplied.value && !userSettings.value?.ui?.transactionsList?.hideUpcoming,
);

function toggleHideUpcoming() {
  const current = userSettings.value?.ui?.transactionsList?.hideUpcoming ?? false;
  patchSettings({ ui: { transactionsList: { hideUpcoming: !current } } });
}

const isFiltersDialogOpen = ref(false);

// Only one layout renders TableSettings at a time, so they share this state.
const isTableSettingsOpen = ref(false);
const isTableSettingsRequested = ref(false);
const moreMenuAnchor = useTemplateRef<HTMLElement>('moreMenuAnchor');
// Opening the popover while the menu still holds focus would make it dismiss itself on
// focus-outside, so it opens once the menu has closed and its focus return is suppressed.
const onMoreMenuCloseAutoFocus = (event: Event) => {
  if (!isTableSettingsRequested.value) return;
  event.preventDefault();
  isTableSettingsRequested.value = false;
  isTableSettingsOpen.value = true;
};

const tableRef = ref<InstanceType<typeof RecordsTableSurface> | null>(null);
const registerList = (list: typeof transactionsListRef.value) => {
  transactionsListRef.value = list;
};

const onSortingChange = (value: TableSorting) => {
  sorting.value = value;
  tableRef.value?.scrollToTop();
};

const router = useRouter();

const { timeGroupRange, contentFiltersActive, selectionScopeKey, resetFiltersAndView } = useRecordsFilterSession({
  filters,
  appliedFilters,
  sorting,
  applyFilters,
  resetFilters,
});
</script>
