<script lang="ts" setup>
import type { DashboardWidgetConfig } from '@/api/user-settings';
import CategoryCircle from '@/components/common/category-circle.vue';
import { buttonVariants, Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { useNotificationCenter } from '@/components/notification-center';
import { useIncludePlannedConfig, useWidgetConfigFlag } from '@/components/widgets/use-include-planned-config';
import { ROUTES_NAMES } from '@/routes/constants';
import { useCategoriesStore } from '@/stores/categories/categories';
import { format } from 'date-fns';
import { GripVerticalIcon, PencilIcon, SettingsIcon, Trash2Icon, SaveIcon } from '@lucide/vue';
import { storeToRefs } from 'pinia';
import type { Ref } from 'vue';
import { computed, inject, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRouter } from 'vue-router';
import { VueDraggable } from 'vue-draggable-plus';

import WidgetWrapper from '../components/widget-wrapper.vue';
import CategoryPickerDialog from './category-picker-dialog.vue';
import CategorySpendingBody from './category-spending-body.vue';
import CategorySpendingSettingsPanels from './category-spending-settings-panels.vue';
import { type CategorySort, readCategorySort, sortCategoryRows } from './sort-category-rows';
import { useCategorySpendingData } from './use-category-spending-data';

const { t } = useI18n();
const { addErrorNotification } = useNotificationCenter();

const props = defineProps<{
  selectedPeriod: { from: Date; to: Date };
}>();

const router = useRouter();
const { categories, categoriesMap } = storeToRefs(useCategoriesStore());

const widgetConfigRef = inject<Ref<DashboardWidgetConfig> | null>('dashboard-widget-config', null);
const saveWidgetConfig =
  inject<(params: { widgetId: string; config: Record<string, unknown> }) => Promise<void>>(
    'dashboard-save-widget-config',
  );

const selectedCategoryIds = computed<string[]>(() => {
  const ids = widgetConfigRef?.value?.config?.selectedCategoryIds;
  return Array.isArray(ids) ? (ids as string[]) : [];
});

const MAX_CATEGORIES = 30;

const visibleSlots = computed(() => ((widgetConfigRef?.value?.rowSpan ?? 1) >= 2 ? 16 : 7));

const { includePlanned } = useIncludePlannedConfig();

const { isOn: showTrend, setFlag: setShowTrend } = useWidgetConfigFlag({
  key: 'showTrend',
  saveErrorKey: 'errors.api.unexpectedError',
});

const { spendingByCategory, trendByCategory, isTrendFetching, isFetching, hasData, isError, refetch } =
  useCategorySpendingData({
    selectedPeriod: () => props.selectedPeriod,
    categoryIds: selectedCategoryIds,
    includePlanned,
    showTrend,
  });

const categoryRows = computed(() =>
  selectedCategoryIds.value.map((catId) => {
    const data = spendingByCategory.value[catId];
    const category = categoriesMap.value[catId];

    return {
      id: catId,
      name: category?.name ?? data?.name ?? t('common.labels.unknown'),
      color: category?.color ?? data?.color ?? '#000000',
      netAmount: data?.netAmount ?? 0,
    };
  }),
);

const sortBy = computed(() => readCategorySort({ config: widgetConfigRef?.value?.config }));
const displayRows = computed(() =>
  sortCategoryRows({ rows: categoryRows.value, sortBy: sortBy.value, getAmount: (row) => row.netAmount }),
);

// Mutable copy for drag-and-drop reordering
const draggableRows = ref<typeof categoryRows.value>([]);

const syncDraggableRows = () => {
  draggableRows.value = [...displayRows.value];
};

const isCustomizing = ref(false);
const hasReordered = ref(false);

// Sync adds/removes to draggable list without overriding drag order
watch(categoryRows, (rows) => {
  if (!isCustomizing.value) return;

  const currentIds = new Set<string>(draggableRows.value.map((r) => r.id));
  const newIds = new Set<string>(rows.map((r) => r.id));

  // Add newly appeared rows at the end
  for (const row of rows) {
    if (!currentIds.has(row.id)) {
      draggableRows.value.push(row);
    }
  }

  // Remove rows that no longer exist
  draggableRows.value = draggableRows.value.filter((r) => newIds.has(r.id));
});

const canAddCategory = computed(() => categoryRows.value.length < MAX_CATEGORIES);
// Past the visible slots a trailing "Add" row keeps adding discoverable; an exactly full widget stays clean.
const ghostSlotCount = computed(() => {
  const count = categoryRows.value.length;
  if (count < visibleSlots.value) return visibleSlots.value - count;
  return count > visibleSlots.value && canAddCategory.value ? 1 : 0;
});
const isInitialLoading = computed(() => isFetching.value && !hasData.value && selectedCategoryIds.value.length > 0);

const pickerOpen = ref(false);
// Category ID being replaced, or null for "add new"
const replacingCategoryId = ref<string | null>(null);

const disabledCategoryIds = computed(() => {
  if (replacingCategoryId.value !== null) {
    // When replacing, disable all except the one being replaced
    return selectedCategoryIds.value.filter((id) => id !== replacingCategoryId.value);
  }
  return selectedCategoryIds.value;
});

const openPickerForAdd = () => {
  replacingCategoryId.value = null;
  pickerOpen.value = true;
};

const isSettingsOpen = ref(false);
const settingsView = ref<'main' | 'sort'>('main');

watch(isSettingsOpen, (open) => {
  if (open) settingsView.value = 'main';
});

const addCategoryFromSettings = () => {
  isSettingsOpen.value = false;
  openPickerForAdd();
};

const openPickerForReplace = ({ categoryId }: { categoryId: string }) => {
  replacingCategoryId.value = categoryId;
  pickerOpen.value = true;
};

const saveConfig = async ({ config }: { config: Record<string, unknown> }) => {
  if (!saveWidgetConfig || !widgetConfigRef?.value) return;

  try {
    await saveWidgetConfig({ widgetId: widgetConfigRef.value.widgetId, config });
  } catch (error) {
    // eslint-disable-next-line no-console
    console.error(error);
    addErrorNotification(t('errors.api.unexpectedError'));
  }
};

const persistCategories = ({ categoryIds }: { categoryIds: string[] }) =>
  saveConfig({ config: { selectedCategoryIds: categoryIds } });

const setSortBy = ({ value }: { value: CategorySort }) => {
  saveConfig({ config: { sortBy: value } });
  settingsView.value = 'main';
};

const handleCategorySelected = ({ categoryId }: { categoryId: string }) => {
  const ids = [...selectedCategoryIds.value];

  if (replacingCategoryId.value !== null) {
    const idx = ids.indexOf(replacingCategoryId.value);
    if (idx >= 0) ids[idx] = categoryId;
  } else {
    ids.push(categoryId);
  }

  persistCategories({ categoryIds: ids });
};

const removeCategory = ({ categoryId }: { categoryId: string }) => {
  const ids = selectedCategoryIds.value.filter((id) => id !== categoryId);
  persistCategories({ categoryIds: ids });

  // Update draggable list immediately
  draggableRows.value = draggableRows.value.filter((r) => r.id !== categoryId);

  if (ids.length === 0) {
    isCustomizing.value = false;
  }
};

const enterCustomize = () => {
  syncDraggableRows();
  hasReordered.value = false;
  isCustomizing.value = true;
};

const onDragEnd = ({ oldIndex, newIndex }: { oldIndex?: number; newIndex?: number }) => {
  if (oldIndex !== newIndex) hasReordered.value = true;
};

const exitCustomize = () => {
  // A drag is the user defining their own order, so it replaces any amount sort.
  if (hasReordered.value) {
    saveConfig({
      config: { selectedCategoryIds: draggableRows.value.map((row) => row.id), sortBy: 'custom' },
    });
  }

  isCustomizing.value = false;
};

const getDescendantIds = ({ categoryId }: { categoryId: string }): string[] => {
  const childrenMap = new Map<string, string[]>();
  for (const cat of categories.value) {
    if (cat.parentId !== null) {
      const children = childrenMap.get(cat.parentId) ?? [];
      children.push(cat.id);
      childrenMap.set(cat.parentId, children);
    }
  }

  const result: string[] = [];
  const queue = [categoryId];
  while (queue.length > 0) {
    const current = queue.shift()!;
    result.push(current);
    queue.push(...(childrenMap.get(current) ?? []));
  }
  return result;
};

const navigateToTransactions = ({ categoryId }: { categoryId: string }) => {
  if (isCustomizing.value) return;

  const allIds = getDescendantIds({ categoryId });

  router.push({
    name: ROUTES_NAMES.transactions,
    query: {
      categoryIds: allIds.map(String),
      start: format(props.selectedPeriod.from, 'yyyy-MM-dd'),
      end: format(props.selectedPeriod.to, 'yyyy-MM-dd'),
    },
  });
};
</script>

<template>
  <WidgetWrapper class="max-md:max-h-96" :is-fetching="isFetching" data-testid="widget-category-spending-tracker">
    <template #title>{{ t('dashboard.widgets.categoryTracker.title') }}</template>
    <template #action>
      <button
        v-if="categoryRows.length > 0"
        data-testid="cst-customize-toggle"
        :class="
          buttonVariants({
            variant: isCustomizing ? 'default' : 'ghost',
            size: 'icon-sm',
            class: isCustomizing ? '' : 'text-muted-foreground',
          })
        "
        @click="isCustomizing ? exitCustomize() : enterCustomize()"
      >
        <template v-if="isCustomizing">
          <SaveIcon class="size-4" />
        </template>
        <template v-else>
          <PencilIcon class="size-3.5" />
        </template>
      </button>

      <Popover v-if="widgetConfigRef" v-model:open="isSettingsOpen">
        <PopoverTrigger as-child>
          <Button size="icon-sm" variant="ghost" data-testid="cst-settings-btn">
            <SettingsIcon class="text-muted-foreground size-4" />
          </Button>
        </PopoverTrigger>
        <PopoverContent dim-backdrop class="w-72 overflow-hidden p-0" align="end">
          <CategorySpendingSettingsPanels
            v-model:view="settingsView"
            :can-add-category="canAddCategory"
            :is-customizing="isCustomizing"
            :show-trend="showTrend"
            :sort-by="sortBy"
            @add-category="addCategoryFromSettings"
            @select-sort="(value) => setSortBy({ value })"
            @set-show-trend="(value) => setShowTrend({ value })"
          />
        </PopoverContent>
      </Popover>
    </template>

    <CategorySpendingBody
      :rows="displayRows"
      :trend-by-category="trendByCategory"
      :show-trend="showTrend"
      :is-trend-fetching="isTrendFetching"
      :is-initial-loading="isInitialLoading"
      :error-message="selectedCategoryIds.length > 0 && isError && !hasData ? t('errors.api.unexpectedError') : null"
      :visible-slots="visibleSlots"
      :add-slots="ghostSlotCount"
      @activate="(categoryId) => navigateToTransactions({ categoryId })"
      @add="openPickerForAdd"
      @retry="refetch"
    >
      <template v-if="isCustomizing" #customize>
        <VueDraggable
          v-model="draggableRows"
          handle=".drag-handle"
          :animation="200"
          class="flex flex-col gap-2"
          @end="onDragEnd"
        >
          <div
            v-for="item in draggableRows"
            :key="item.id"
            class="hover:bg-muted/50 flex h-9 cursor-pointer items-center gap-1 rounded-md py-0.5 pr-3 pl-1 transition-colors"
            @click="openPickerForReplace({ categoryId: item.id })"
          >
            <div
              :class="
                buttonVariants({
                  size: 'icon-sm',
                  variant: 'ghost',
                  class: 'drag-handle cursor-grab active:cursor-grabbing',
                })
              "
              @click.stop
            >
              <GripVerticalIcon class="text-muted-foreground size-4" />
            </div>

            <CategoryCircle :category-id="item.id" />

            <span class="min-w-0 flex-1 truncate text-sm">{{ item.name }}</span>

            <Button
              data-testid="cst-remove-category"
              size="icon-sm"
              variant="ghost-destructive"
              @click.stop="removeCategory({ categoryId: item.id })"
            >
              <Trash2Icon class="size-3.5" />
            </Button>
          </div>
        </VueDraggable>
      </template>
    </CategorySpendingBody>

    <CategoryPickerDialog
      v-model:open="pickerOpen"
      :disabled-category-ids="disabledCategoryIds"
      @select="(id: string) => handleCategorySelected({ categoryId: id })"
    />
  </WidgetWrapper>
</template>
