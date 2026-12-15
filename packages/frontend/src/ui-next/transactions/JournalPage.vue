<template>
 <kProvider theme="ios" dark>
  <main class="ui-next nx-journal" data-ui-next-page="transactions" :data-nx-scroll-restoring="restoringScroll || undefined" :data-nx-retainable="journalRouteActive && isMobileShell && activeView==='list' && !selectionVisible && !isFullscreenMode && !isFiltersDialogOpen && !isTableSettingsOpen ? 'true' : undefined">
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


   <div ref="pageContentRef" class="nx-journal-content">
    <header v-if="journalRouteActive && !isFullscreenMode" class="nx-journal-header">
     <div><h1 class="nx-mobile-duplicate-title">{{ $t('navigation.transactions') }}</h1></div>
     <Teleport defer to="#nx-mobile-page-tools" :disabled="!isMobileShell">
     <div class="nx-journal-tools" data-nx-stage="1">
      <div class="nx-journal-view nx-journal-view-desktop" role="group" :aria-label="$t('navigation.transactions')">
       <NxAction :tone="activeView==='list'?'primary':'quiet'" :aria-label="$t('transactions.table.viewToggle.list')" :aria-pressed="activeView==='list'" @click="setActiveView('list')"><ListIcon :size="18"/><span>{{ $t('transactions.table.viewToggle.list') }}</span></NxAction>
       <NxAction :tone="activeView==='table'?'primary':'quiet'" :aria-label="$t('transactions.table.viewToggle.table')" :aria-pressed="activeView==='table'" @click="setActiveView('table')"><Table2Icon :size="18"/><span>{{ $t('transactions.table.viewToggle.table') }}</span></NxAction>
      </div>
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
              :icon-only="isMobileMode"
              @applied="applyFilters"
            >
              <template #list-settings="{ close }">
                <TransactionTimeGroupingOptions
                  :model-value="timeGrouping"
                  v-model:show-time="showTime"
                  v-model:show-checkboxes="selectionVisible"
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
                  <DropdownMenuItem v-if="isMobileMode" @select="mobileSelection=!mobileSelection"><ListIcon class="size-4"/>{{mobileSelection?'Selesai memilih':'Pilih transaksi'}}</DropdownMenuItem>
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
     </Teleport>
    </header>
    <template v-if="!isFullscreenMode&&activeView==='list'">
     <UpcomingSection journal v-if="showUpcomingSection" :active="journalRouteActive" @toggle-hide="toggleHideUpcoming"/>
          <div class="nx-journal-list min-h-0 flex-1 overflow-hidden" data-nx-stage="3" style="view-transition-name: lajur-transactions-content">
            <TransactionsList
              v-if="isFetched"
              pin-bulk-toolbar
              ref="transactionsListRef"
              enable-bulk-edit
              :animate-changes="!isMobileMode"
              :bottom-dock-inset="isMobileMode"
              :row-renderer="isMobileMode ? JournalRow : undefined"
              :time-grouping="isChronological ? timeGrouping : 'none'"
              :show-time="showTime"
              :show-checkboxes="selectionVisible"
              :time-ascending="sorting.order === SORT_DIRECTIONS.asc"
              :time-group-range="timeGroupRange"
              :content-filters-active="contentFiltersActive"
              :transactions="flattenedTransactions"
              :has-next-page="hasNextPage"
              :is-fetching-next-page="isFetchingNextPage"
              :scroll-area-id="SCROLL_AREA_IDS.transactionsPage"
              :selection-scope-key="selectionScopeKey"
              :matching="matching"
              @fetch-next-page="journalRouteActive && fetchNextPage()"
            >
              <template v-if="isMobileMode && matching && !selectionVisible" #list-top>
                <JournalOverview :summary="matching.summary" :filtered="isAnyFiltersApplied"/>
                <div class="clean-journal-filter" role="group" aria-label="Tipe transaksi">
                  <button v-for="option in quickTypes" :key="option.label" type="button" :aria-pressed="filters.transactionType===option.value" @click="setQuickType(option.value)">{{option.label}}</button>
                </div>
              </template>
            </TransactionsList>
          </div>

    </template>
      <Teleport to="body" :disabled="!isFullscreenMode">
        <div
          :class="
            isFullscreenMode
              ? 'bg-background fixed inset-0 z-40 flex flex-col gap-3 p-4'
              : showTableCard
                ? 'contents'
                : 'hidden'
          "
        >
          <template v-if="isFullscreenMode">
            <!-- Desktop focus mode keeps the inline filter row from the regular
                 table view; the exit button slots in alongside the other actions
                 so the layout matches what's familiar. -->
            <Card v-if="!isMobileMode" class="shrink-0">
              <FiltersToolbar
                v-model:filters="filters"
                :is-reset-button-disabled="isResetButtonDisabled"
                @reset-filters="resetFiltersAndView"
              >
                <template #actions>
                  <TableSettings />
                  <DesktopOnlyTooltip :content="$t('transactions.table.fullscreen.exit')">
                    <Button
                      variant="secondary"
                      :size="isTouchPointer ? 'icon' : 'sm'"
                      :aria-label="$t('transactions.table.fullscreen.exit')"
                      @click="exitFullscreen"
                    >
                      <template v-if="isTouchPointer">
                        <Minimize2Icon class="size-4" />
                      </template>
                      <template v-else>
                        <!-- Hint that the focus mode is Esc-dismissable; styled
                             like a physical key cap to read as a keyboard shortcut. -->
                        <kbd
                          class="bg-muted text-muted-foreground border-border inline-flex h-5 items-center rounded border px-1.5 font-mono text-xs"
                        >
                          Esc
                        </kbd>
                        {{ $t('common.ui.close') }}
                      </template>
                    </Button>
                  </DesktopOnlyTooltip>
                </template>
              </FiltersToolbar>
            </Card>

            <div v-else class="flex shrink-0 items-center justify-between gap-2">
              <Button variant="ghost" size="sm" @click="exitFullscreen">
                <Minimize2Icon class="size-4" />
                {{ $t('transactions.table.fullscreen.exit') }}
              </Button>

              <div class="flex items-center gap-2">
                <TableSettings />
                <FiltersDialog v-model:open="isFiltersDialogOpen" :is-any-filters-applied="isAnyFiltersApplied">
                  <FiltersPanel
                    v-model:filters="filters"
                    :is-reset-button-disabled="isResetButtonDisabled"
                    :is-filters-out-of-sync="false"
                    @reset-filters="resetFiltersAndView"
                  />
                </FiltersDialog>
              </div>
            </div>
          </template>

          <!-- Table view mounts the same pinned card as the list branches: with
               `contents` on the wrapper it lands in the page flow, and in focus
               mode it stays above the table inside the overlay. -->
          <UpcomingSection journal v-if="showUpcomingSection && showTableCard" @toggle-hide="toggleHideUpcoming" />

          <!-- On mobile (non-fullscreen) the card is sized to the full available
               viewport height; combined with the toolbar above this makes the
               page itself slightly taller than the viewport, so the user can
               swipe up to push the view toggle / filters bar off-screen and
               gain extra rows of table. -->
          <Card
            v-if="tableVisited || showTableCard"
            v-show="showTableCard"
            :class="['nx-journal-table overflow-hidden border-0 rounded-[18px]', tableCardSizingClass]"
            style="view-transition-name: lajur-transactions-content"
          >
            <TransactionsTable
              ref="tableRef"
              :transactions="flattenedTransactions"
              :visible-columns="visibleColumns"
              :show-time="showTime"
              :show-checkboxes="selectionVisible"
              @resize-column="setColumnWidth"
              :sorting="sorting"
              :has-next-page="hasNextPage"
              :is-fetching-next-page="isFetchingNextPage"
              :is-fetched="isFetched"
              :is-mobile-mode="isMobileMode"
              :selection-scope-key="selectionScopeKey"
              :matching="matching"
              :always-show-locked-cells="alwaysShowLockedCells"
              @update:sorting="onSortingChange"
              @fetch-next-page="journalRouteActive && fetchNextPage()"
              @reset-filters="resetFiltersAndView"
            />
          </Card>
        </div>
      </Teleport>
   </div>
  </main>
 </kProvider>
</template>
<script lang="ts" setup>
import { kProvider } from 'konsta/vue';
import NxAction from '../foundation/NxAction.vue';
import JournalRow from './JournalRow.vue';
import JournalOverview from './JournalOverview.vue';
import '../foundation/theme.css';
import { Button } from '@/components/lib/ui/button';
import { Switch } from '@/components/lib/ui/switch';
import { Card } from '@/components/lib/ui/card';

import { SCROLL_AREA_IDS } from '@/components/lib/ui/scroll-area/types';
import { ROUTES_NAMES } from '@/routes/constants';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { isAnyGroupDissolvingFilterActive } from '@/components/records-filters/filter-registry';

import FiltersDialog from '@/components/records-filters/filters-dialog.vue';
import FiltersPanel from '@/components/records-filters/index.vue';
import { useActiveView } from '@/components/records-filters/saved-views';
import { parseStoredFilters, useTransactionsWithFilters } from '@/components/records-filters/transactions-with-filters';
import { useFiltersFromQuery } from '@/components/records-filters/use-filters-from-query';
import { useTransactionTimeGrouping } from '@/components/transactions-list/use-transaction-time-grouping';
import TransactionTimeGroupingOptions from '@/pages/records/components/transaction-time-grouping-options.vue';
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD, TRANSACTION_TYPES } from '@bt/shared/types';
import TransactionsList from '@/components/transactions-list/transactions-list.vue';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/common/dropdown-menu';
import {
  EllipsisIcon,
  ListIcon,
  Maximize2Icon,
  Minimize2Icon,
  SettingsIcon,
  Table2Icon,
  Trash2Icon,
} from '@lucide/vue';
import { createReusableTemplate, useDebounceFn, useElementSize, useEventListener, useMediaQuery } from '@vueuse/core';
import { computed, nextTick, onActivated, onDeactivated, onMounted, ref, useTemplateRef, watch } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';

import type { TransactionsView } from '@/api/user-settings';

import { trackNewlyActiveFilters } from '@/pages/records/components/filter-analytics';
import FiltersToolbar from '@/pages/records/components/filters-toolbar.vue';
import SavedViewsMenu from '@/pages/records/components/saved-views-menu.vue';
import ColumnConfigPopover from '@/components/common/column-config-popover.vue';
import { DEFAULT_SORTING, type TableSorting } from '@/components/transactions-table/columns';
import TransactionsTable from '@/components/transactions-table/transactions-table.vue';
import { useTableColumns } from '@/components/transactions-table/use-table-columns';
import { useTransactionsView } from '@/pages/records/components/use-transactions-view';
import UpcomingSection from '@/pages/records/components/upcoming-section.vue';
import { useUserSettings } from '@/composable/data-queries/user-settings';
import { useTransactionsTrash } from '@/pages/transactions-trash/use-transactions-trash';
import { useNotificationCenter } from '@/components/notification-center';
import { useI18n } from 'vue-i18n';

const route = useRoute();
const router = useRouter();
const journalRouteActive=computed(()=>route.name===ROUTES_NAMES.transactions);
const { parseFiltersFromQuery } = useFiltersFromQuery();
const STORED_FILTERS_KEY = 'records:filters';
// Resolve the exact initial query before creating any query observers.
// Do not fetch the default list and summary only to immediately replace them.
const queryFilters = parseFiltersFromQuery({ query: route.query });
const stored = queryFilters ? null : parseStoredFilters({ raw: sessionStorage.getItem(STORED_FILTERS_KEY) });
const sorting = ref<TableSorting>({ ...(stored?.sorting ?? DEFAULT_SORTING) });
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
  isFiltersOutOfSync,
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
} = useTransactionsWithFilters({ sorting, withSummary: true, queryEnabled: journalRouteActive, initialFilters: queryFilters ?? stored?.filters ?? {} });
// Stable identity: unrelated header and selection updates must not rebuild the list.
const flattenedTransactions = computed(() => transactionsPages.value?.pages.flat() ?? []);

const { visibleColumns, configurableColumns, toggleColumn, reorderColumns, setColumnWidth, resetToDefaults } =
  useTableColumns();

// Mobile mode keys off the content container, not the viewport – the sidebar
// eats ~300px, so viewport breakpoints would flip at the wrong widths.
const MOBILE_MODE_MAX_WIDTH_PX = 672;
const pageContentRef = ref<HTMLElement | null>(null);
const { width: pageContentWidth } = useElementSize(pageContentRef);
// Width is 0 until the first measurement – stay in desktop mode for that frame

const isMobileMode = computed(() => pageContentWidth.value > 0 ? pageContentWidth.value < MOBILE_MODE_MAX_WIDTH_PX : isMobileShell.value);
const mobileSelection=ref(false);
const isMobileShell=useMediaQuery('(max-width:767px)');
const selectionVisible=computed({get:()=>isMobileMode.value?mobileSelection.value:showCheckboxes.value,set:(value:boolean)=>{if(isMobileMode.value)mobileSelection.value=value;else showCheckboxes.value=value;}});

const { mobileView, setMobileView, desktopView, setDesktopView, alwaysShowLockedCells, setAlwaysShowLockedCells } =
  useTransactionsView();

const [DefineTableSettings, TableSettings] = createReusableTemplate<{ anchor?: HTMLElement | null }>();
const [DefineTrashLink, TrashLink] = createReusableTemplate();

const { data: userSettings, patch: patchSettings } = useUserSettings();
const { data: trashEntries, isFetched: isTrashFetched, isError: isTrashError } = useTransactionsTrash({ enabled: journalRouteActive });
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

// User's preferred view for the current screen-size class. Drives both the
// active layout and which setting the toggle writes back to.
const activeView = computed<TransactionsView>(() => (isMobileMode.value ? mobileView.value : desktopView.value));
// Interpolate the named content-card bounds when switching layout;
// non-supporting browsers and reduced-motion users get an immediate update.
const animateLayoutChange = (update: () => void) => {
  const start = (
    document as Document & {
      startViewTransition?: (callback: () => Promise<void>) => unknown;
    }
  ).startViewTransition;
  if (isMobileMode.value || !start || window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    update();
    return;
  }
  start.call(document, async () => {
    update();
    await nextTick();
  });
};
const setActiveView = (view: TransactionsView) => {
  if (activeView.value === view) return;
  animateLayoutChange(() => {
    if (isMobileMode.value) setMobileView(view);
    else setDesktopView(view);
  });
};

// Mobile compact layout = view toggle + filters dialog + list/table card.


// Desktop list view restores the classic two-pane layout: a sticky sidebar of
// the full FiltersPanel on the left, the transactions list on the right.


// Desktop's inline filter row with the full table. The computed shields the
// v-if'd block from vue-tsc narrowing `desktopView` to `'table'`, which would
// make the toggle's `desktopView === 'list'` check unreachable.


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

// Focus mode: a fixed-inset overlay that shows only the filters button and the
// table, hiding the surrounding page chrome (app header, sidebar/toolbar, view
// toggle) so the user can focus on reading rows.
const isFullscreenMode = ref(false);
// `pointer: coarse` flags touch input – used to hide the "Esc" hint on tablets
// where pressing Esc isn't an option.
const isTouchPointer = useMediaQuery('(pointer: coarse)');
const enterFullscreen = () =>
  animateLayoutChange(() => {
    isFullscreenMode.value = true;
  });
const exitFullscreen = () =>
  animateLayoutChange(() => {
    isFullscreenMode.value = false;
  });
// An open reka layer (dialog, popover, select) takes Escape first. This listener is registered before any layer's
// window listener, so the layer is still open here. Tooltip layers use other data-state values and don't block.
useEventListener('keydown', (event: KeyboardEvent) => {
  if (
    event.key === 'Escape' && journalRouteActive.value &&
    isFullscreenMode.value &&
    !document.querySelector('[data-dismissable-layer][data-state="open"]')
  ) {
    exitFullscreen();
  }
});

// List view is unavailable in focus mode (which always shows the table); the
// wrapping div otherwise stays as `contents` so the table card sits in the
// page's flex flow.
const showTableCard = computed(() => isFullscreenMode.value || activeView.value === 'table');
// Mount on first real use, retain afterwards for existing table state/focus behavior.
const tableVisited=ref(false);
watch(showTableCard,visible=>{if(visible)tableVisited.value=true},{immediate:true});

// Virtualized table height is allocated by the bounded flex parent.
const tableCardSizingClass = computed(() => 'min-h-0 flex-1');

// Filters apply automatically – no Apply button. One debounce window covers
// both typed inputs (coalesces keystrokes) and discrete controls (near-instant).
const FILTER_AUTO_APPLY_DEBOUNCE_MS = 400;
const applyFiltersDebounced = useDebounceFn(() => { if (journalRouteActive.value && isFiltersOutOfSync.value) applyFilters(); }, FILTER_AUTO_APPLY_DEBOUNCE_MS);
watch(filters, (next, previous) => {
  trackNewlyActiveFilters({ previous, current: next });
  applyFiltersDebounced();
});

const timeGroupRange = computed(() => {
  const { start, end } = appliedFilters.value;
  return start || end ? { from: start, to: end } : undefined;
});
// Date filters keep groups in the results. Content filters show only their matching transactions.
const contentFiltersActive = computed(() => isAnyGroupDissolvingFilterActive(appliedFilters.value));

const selectionScopeKey = computed(() => JSON.stringify({ filters: appliedFilters.value, sorting: sorting.value }));

const tableRef = ref<InstanceType<typeof TransactionsTable> | null>(null);

const onSortingChange = (value: TableSorting) => {
  sorting.value = value;
  tableRef.value?.scrollToTop();
};


// Reset and deep links leave the saved view: its "Update" action must never overwrite the view
// with filters the user did not build on top of it.
const activeSavedView = useActiveView();
const quickTypes = [{label:'Semua tipe',value:null},{label:'Keluar',value:TRANSACTION_TYPES.expense},{label:'Masuk',value:TRANSACTION_TYPES.income}];
function setQuickType(value:TRANSACTION_TYPES|null){
 if(filters.value.transactionType===value)return;
 activeSavedView.value=null;
 filters.value={...filters.value,transactionType:value};
 applyFilters();
}
const resetFiltersAndView = () => {
  resetFilters();
  activeSavedView.value = null;
};

// Initialize filters from query parameters (e.g. deep links from the dashboard),
// otherwise from the previous visit in this tab.
onMounted(() => {
  if (queryFilters) {
    sessionStorage.setItem(STORED_FILTERS_KEY, JSON.stringify({ filters: appliedFilters.value, sorting: sorting.value }));
    activeSavedView.value = null;
    // Clear query params from URL (replace to preserve back navigation to dashboard)
    router.replace({ query: {} });
  }
});

const restoringScroll = ref(false);
let retainedScrollOffset = 0;
let scrollRestoreRevision = 0;
// Capture while connected; a detached scroll viewport can report zero.
onBeforeRouteLeave(() => {
  retainedScrollOffset = transactionsListRef.value?.getScrollOffset?.() ?? 0;
  scrollRestoreRevision += 1;
});

const applyIncomingJournalQuery = () => {
  if (!journalRouteActive.value) return;
  const incoming = parseFiltersFromQuery({ query: route.query });
  if (!incoming) return false;
  restoringScroll.value = false;
  retainedScrollOffset = 0;
  scrollRestoreRevision += 1;
  resetFilters();
  const merged = { ...filters.value, ...incoming };
  filters.value = merged;
  appliedFilters.value = merged;
  sorting.value = { ...DEFAULT_SORTING };
  activeSavedView.value = null;
  sessionStorage.setItem(STORED_FILTERS_KEY, JSON.stringify({ filters: appliedFilters.value, sorting: sorting.value }));
  void router.replace({ query: {} });
  void nextTick(() => {
    if (journalRouteActive.value) transactionsListRef.value?.scrollToIndex(0);
  });
  return true;
};

let activatedOnce = false;
onActivated(() => {
  if (!activatedOnce) {
    activatedOnce = true;
    return;
  }
  if (applyIncomingJournalQuery()) return;
  const revision = ++scrollRestoreRevision;
  // The virtualizer owns this explicit restore. Temporarily suppress the
  // browser's independent anchor correction, then restore normal anchoring.
  restoringScroll.value = true;
  void nextTick(() => {
    if (!journalRouteActive.value || revision !== scrollRestoreRevision) return;
    transactionsListRef.value?.scrollToOffset?.(retainedScrollOffset);
    requestAnimationFrame(() => requestAnimationFrame(() => {
      if (revision === scrollRestoreRevision) restoringScroll.value = false;
    }));
  });
});

// A same-route deep link does not remount or reactivate a retained Journal.
// Consume it once, without treating the query-clearing replace as a reset.
watch(
  () => [route.name, route.query] as const,
  ([name], [previousName]) => {
    if (name === ROUTES_NAMES.transactions && previousName === ROUTES_NAMES.transactions) {
      applyIncomingJournalQuery();
    }
  },
);
onDeactivated(()=>{
 restoringScroll.value = false;
 isFiltersDialogOpen.value=false;isTableSettingsOpen.value=false;mobileSelection.value=false;
 // Discard unapplied transient input on exit, just as an unmounted page did.
 if(isFiltersOutOfSync.value)filters.value={...appliedFilters.value};
});
watch(
  [appliedFilters, sorting],
  () =>
    sessionStorage.setItem(
      STORED_FILTERS_KEY,
      JSON.stringify({ filters: appliedFilters.value, sorting: sorting.value }),
    ),
  { deep: true },
);
</script>

<style scoped>
.nx-journal[data-nx-scroll-restoring=true] :deep(.nx-journal-list [data-reka-scroll-area-viewport]){overflow-anchor:none}
.nx-journal{padding:20px clamp(12px,2.5vw,32px) 10px;max-width:1440px;margin-inline:auto;min-width:0;}
.nx-journal-content{display:flex;flex-direction:column;gap:14px;min-height:0;height:calc(100dvh - var(--header-height) - var(--bottom-navbar-height,0px) - 30px);overflow:hidden;}
.nx-journal-header{display:flex;align-items:flex-end;justify-content:space-between;gap:12px;flex-wrap:wrap;flex:none;}
.nx-journal-kicker{font-size:12px;color:var(--nx-muted);font-weight:500;letter-spacing:.09em;text-transform:uppercase;margin:0 0 4px;}
h1{font-size:clamp(28px,4vw,36px);font-weight:600;letter-spacing:-.055em;line-height:1.2;margin:0;}
.nx-journal-tools{display:flex;align-items:center;gap:6px;flex-wrap:wrap;}
.nx-journal-view{display:flex;background:var(--muted);padding:3px;border-radius:15px;gap:3px;}
.nx-journal-view :deep(.nx-action){min-height:38px;padding:7px 10px;font-size:12px;border-radius:12px;}
.nx-journal-list{background:var(--card);border-radius:18px;}
.nx-journal-list :deep([data-transaction-row]){padding-block:11px;padding-inline:12px;border-radius:12px;}
.nx-journal-list :deep([data-transaction-row] .text-amount){font-weight:600;font-size:15px;letter-spacing:-.02em;}
@media(max-width:767px){.nx-journal{padding-top:4px;}.nx-journal h1{font-size:20px;}.nx-journal-content{height:calc(100dvh - var(--nx-safe-top,0px) - var(--header-height) - var(--bottom-navbar-height,0px) - 22px);}.nx-journal-header{align-items:start;gap:8px;}.nx-journal-tools{width:100%;}.nx-journal-view{margin-right:auto;}.nx-journal-content{gap:10px;height:calc(100dvh - var(--header-height) - var(--bottom-navbar-height,0px) - 22px);}}
@media(max-width:767px){.nx-journal-list{background:transparent;border-radius:0}.nx-journal-list :deep([data-transaction-row]){padding-block:8px;padding-inline:11px}}
@media(max-width:480px){.nx-journal-view :deep(.nx-action){padding-inline:8px;}.nx-journal-view :deep(.nx-action span){display:none;}}

@media(max-width:767px){
.nx-journal-list :deep([data-nx-journal-edge]){background:var(--card)}
.nx-journal-list :deep([data-nx-journal-edge=start]){border-radius:19px 19px 0 0}
.nx-journal-list :deep([data-nx-journal-edge=end]){border-radius:0 0 19px 19px}
.nx-journal-list :deep([data-nx-journal-edge=single]){border-radius:19px}
.nx-journal-list :deep(.nx-time-heading){margin-top:6px;background:transparent;font-weight:500}
}

.clean-journal-filter{display:flex;align-items:center;gap:6px;padding:2px 0 6px;min-width:0}
.clean-journal-filter button{background:var(--muted);border:0;color:var(--foreground);min-height:44px;border-radius:999px;padding:8px 13px;font:500 11px/1.2 var(--font-sans);white-space:nowrap}
.clean-journal-filter button[aria-pressed=true]{background:var(--foreground);color:var(--background)}
.clean-journal-filter button:focus-visible{outline:2px solid var(--ring);outline-offset:2px}
@media(prefers-reduced-motion:no-preference){.clean-journal-filter button{transition:background-color 160ms,color 160ms,scale 120ms}.clean-journal-filter button:active{scale:.96}}
</style>
