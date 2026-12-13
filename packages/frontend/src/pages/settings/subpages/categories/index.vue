<template>
  <div>
    <Card class="max-w-2xl">
      <CardHeader class="flex flex-col gap-2 border-b">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <h2 class="min-w-0 text-2xl font-semibold">{{ $t('settings.categories.title') }}</h2>

          <Button variant="default" size="sm" class="gap-1.5" @click="openEditDialog()">
            <PlusIcon class="size-4" />
            {{ $t('settings.categories.addButton') }}
          </Button>
        </div>

        <p class="text-sm opacity-80">
          {{ $t('settings.categories.description') }}
          <DocsLink path="/transactions/categories/" />
        </p>
      </CardHeader>

      <CardContent class="mt-6">
        <CategoryOrganizeToolbar
          v-model:queue-popover-open="queuePopoverOpen"
          :category-count="ownCategories.length"
          :is-organizing="isOrganizing"
          :is-saving-moves="isSavingMoves"
          :has-pending-changes="hasPendingChanges"
          :queued-moves="queuedMoves"
          :dragged-category="draggedCategory"
          :drag-hover-error="dragHoverError"
          :can-drop-on-top-level="canDropOnTopLevel"
          :is-top-level-zone-active="isTopLevelZoneActive"
          @top-dragover="handleTopLevelDragOver"
          @top-dragleave="isTopLevelZoneActive = false"
          @top-drop="handleDropOnTopLevel"
          @unqueue="unqueueMove"
          @cancel="cancelOrganizing"
          @save="savePendingMoves"
          @organize="isOrganizing = true"
        />

        <div class="grid gap-2">
          <template v-if="localCategories.length">
            <Accordion
              :categories="localCategories"
              :expanded-categories="expandedCategories"
              :max-level="MAX_CATEGORIES_NESTING"
              :current-level="1"
              :active-category-id="selectedCategoryId"
              show-actions
              :draggable="isOrganizing"
              :dragged-category-id="draggedCategory?.id ?? null"
              :drop-error="categoryDropErrorMessage"
              @toggle="toggleCategory"
              @select="selectCategory"
              @edit="openEditDialog"
              @move="openMoveDialog"
              @add-subcategory="openAddSubcategoryDialog"
              @delete="openDeleteConfirmation"
              @view-transactions="viewCategoryTransactions"
              @view-analytics="viewCategoryAnalytics"
              @drag-start="handleDragStart"
              @drag-end="handleDragEnd"
              @drag-over-error="dragHoverError = $event"
              @drop="handleDropOnCategory"
            />
          </template>
          <template v-else>
            <div class="text-muted-foreground py-8 text-center">
              {{ $t('settings.categories.empty') }}
            </div>
          </template>
        </div>
      </CardContent>
    </Card>

    <CategoryFormDialog
      v-model:open="dialogState.isOpen"
      :key="dialogState.key"
      :category="dialogState.category"
      :parent-category="dialogState.parentCategory"
      @saved="handleCategorySaved"
    />

    <MoveCategoryDialog
      v-model:open="moveDialogState.isOpen"
      :category="moveDialogState.category"
      @moved="handleCategoryMoved"
    />

    <AlertDialog v-model:open="deleteDialogState.isOpen">
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{{ $t('settings.categories.delete.title') }}</AlertDialogTitle>
          <AlertDialogDescription>
            {{ $t('settings.categories.delete.description', { name: deleteDialogState.category?.name }) }}
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>{{ $t('settings.categories.delete.cancelButton') }}</AlertDialogCancel>
          <AlertDialogAction variant="destructive" @click="handleDeleteCategory">
            {{ $t('settings.categories.delete.deleteButton') }}
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>

    <ReassignCategoryDialog
      v-model:open="reassignDialogState.isOpen"
      :category="reassignDialogState.category ?? null"
      :transaction-count="reassignDialogState.transactionCount"
      @deleted="handleReassignDeleted"
    />
  </div>
</template>

<script setup lang="ts">
import { deleteCategory as apiDeleteCategory, getCategoryTransactionCount } from '@/api';
import { type FormattedCategory } from '@/common/types';
import { buildTrendsLocation } from '@/common/utils/trends-deep-link';
import Accordion from '@/components/common/accordion/accordion.vue';
import DocsLink from '@/components/common/docs-link.vue';
import CategoryFormDialog from '@/components/dialogs/category-form-dialog.vue';
import ReassignCategoryDialog from '@/components/dialogs/reassign-category-dialog.vue';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/lib/ui/alert-dialog';
import { Button } from '@/components/lib/ui/button';
import { Card, CardContent, CardHeader } from '@/components/lib/ui/card';
import { useNotificationCenter } from '@/components/notification-center';
import { ApiErrorResponseError } from '@/js/errors';
import { ROUTES_NAMES } from '@/routes';
import { useCategoriesStore } from '@/stores/categories/categories';
import { MAX_CATEGORIES_NESTING, API_ERROR_CODES } from '@bt/shared/types';
import { PlusIcon } from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { reactive, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRouter } from 'vue-router';

import CategoryOrganizeToolbar from './components/category-organize-toolbar.vue';
import MoveCategoryDialog from './components/move-category-dialog.vue';
import { useCategoryOrganization } from './use-category-organization';

defineOptions({
  name: 'settings-categories',
});

const { t } = useI18n();
const router = useRouter();
const categoriesStore = useCategoriesStore();
const { addErrorNotification, addSuccessNotification } = useNotificationCenter();

const { ownCategories } = storeToRefs(categoriesStore);

const expandedCategories = ref<string[]>([]);
const selectedCategoryId = ref<string | null>(null);

const {
  localCategories,
  draggedCategory,
  isTopLevelZoneActive,
  isSavingMoves,
  isOrganizing,
  dragHoverError,
  queuePopoverOpen,
  hasPendingChanges,
  queuedMoves,
  unqueueMove,
  cancelOrganizing,
  canDropOnTopLevel,
  categoryDropErrorMessage,
  handleDragStart,
  handleDragEnd,
  handleTopLevelDragOver,
  handleDropOnCategory,
  handleDropOnTopLevel,
  savePendingMoves,
} = useCategoryOrganization(expandedCategories);

const dialogState = reactive<{
  isOpen: boolean;
  key: number;
  category?: FormattedCategory;
  parentCategory?: FormattedCategory;
}>({
  isOpen: false,
  key: 0,
  category: undefined,
  parentCategory: undefined,
});

const deleteDialogState = reactive<{
  isOpen: boolean;
  category?: FormattedCategory;
}>({
  isOpen: false,
  category: undefined,
});

const reassignDialogState = reactive<{
  isOpen: boolean;
  category?: FormattedCategory;
  transactionCount: number;
}>({
  isOpen: false,
  category: undefined,
  transactionCount: 0,
});

const toggleCategory = (category: FormattedCategory) => {
  const categoryId = category.id;
  const index = expandedCategories.value.indexOf(categoryId);

  if (category.parentId === null && !expandedCategories.value.includes(category.id)) {
    expandedCategories.value = [];
  }

  if (index === -1) {
    expandedCategories.value.push(categoryId);
  } else {
    expandedCategories.value.splice(index, 1);
  }

  selectedCategoryId.value = categoryId;
};

const selectCategory = (category: FormattedCategory) => {
  selectedCategoryId.value = category.id;
};

const viewCategoryTransactions = (category: FormattedCategory) => {
  router.push({
    name: ROUTES_NAMES.transactions,
    query: { categoryIds: String(category.id) },
  });
};

const viewCategoryAnalytics = (category: FormattedCategory) => {
  router.push(buildTrendsLocation({ categoryIds: [String(category.id)] }));
};

const openEditDialog = (category?: FormattedCategory) => {
  dialogState.category = category;
  dialogState.parentCategory = undefined;
  dialogState.key++;
  dialogState.isOpen = true;
};

const openAddSubcategoryDialog = (parentCategory: FormattedCategory) => {
  dialogState.category = undefined;
  dialogState.parentCategory = parentCategory;
  dialogState.key++;
  dialogState.isOpen = true;
};

// A dialog save applies immediately while drags queue, so stale queued moves for the
// saved category are dropped to keep the two paths from disagreeing on Save.
const handleCategorySaved = (category: FormattedCategory) => {
  unqueueMove(category.id);
  dialogState.isOpen = false;
};

const moveDialogState = reactive<{
  isOpen: boolean;
  category?: FormattedCategory;
}>({
  isOpen: false,
  category: undefined,
});

const openMoveDialog = (category: FormattedCategory) => {
  moveDialogState.category = category;
  moveDialogState.isOpen = true;
};

const handleCategoryMoved = (category: FormattedCategory) => {
  unqueueMove(category.id);
};

const openDeleteConfirmation = async (category: FormattedCategory) => {
  try {
    const { transactionCount } = await getCategoryTransactionCount({ categoryId: category.id });

    if (transactionCount > 0) {
      reassignDialogState.category = category;
      reassignDialogState.transactionCount = transactionCount;
      reassignDialogState.isOpen = true;
    } else {
      deleteDialogState.category = category;
      deleteDialogState.isOpen = true;
    }
  } catch {
    addErrorNotification(t('settings.categories.notifications.checkFailed'));
  }
};

const handleDeleteCategory = async () => {
  if (!deleteDialogState.category) return;

  try {
    await apiDeleteCategory({ categoryId: deleteDialogState.category.id });
    await categoriesStore.loadCategories({ force: true });
    addSuccessNotification(t('settings.categories.notifications.deleteSuccess'));

    if (selectedCategoryId.value === deleteDialogState.category.id) {
      selectedCategoryId.value = null;
    }
  } catch (err) {
    if (err instanceof ApiErrorResponseError) {
      if (err.data.code === API_ERROR_CODES.validationError) {
        addErrorNotification(err.data.message ?? '');
        return;
      }
    }
    addErrorNotification(t('settings.categories.notifications.deleteFailed'));
  } finally {
    deleteDialogState.isOpen = false;
    deleteDialogState.category = undefined;
  }
};

const handleReassignDeleted = () => {
  if (reassignDialogState.category && selectedCategoryId.value === reassignDialogState.category.id) {
    selectedCategoryId.value = null;
  }
  reassignDialogState.isOpen = false;
  reassignDialogState.category = undefined;
  reassignDialogState.transactionCount = 0;
};
</script>
