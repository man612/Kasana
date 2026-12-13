import { editCategory } from '@/api';
import { type CategoryDropPosition, type FormattedCategory } from '@/common/types';
import { useNotificationCenter } from '@/components/notification-center';
import { useUserSettings } from '@/composable/data-queries/user-settings';
import { ApiErrorResponseError } from '@/js/errors';
import { useCategoriesStore } from '@/stores/categories/categories';
import { buildCategoriesObjectGraph, findFormattedCategoryById } from '@/stores/categories/helpers';
import { CATEGORY_ORDER_ROOT_KEY, MAX_CATEGORIES_NESTING, type CategoryOrder, type RecordId } from '@bt/shared/types';
import { storeToRefs } from 'pinia';
import { computed, type Ref, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import {
  type PendingCategoryMove,
  applyPendingMoves,
  netMoves,
  reorderSiblingIds,
  sanitizeMoves,
} from './apply-pending-moves';
import { type CategoryDropError, categoryDropError, categorySiblingDropError } from './can-drop-category';

export interface QueuedCategoryMove extends PendingCategoryMove {
  name: string;
  destinationName: string;
}

/** Desktop's staged hierarchy/order decisions. The page still owns the expanded rows and CRUD dialogs. */
export function useCategoryOrganization(expandedCategories: Ref<string[]>) {
  const { t } = useI18n();
  const categoriesStore = useCategoriesStore();
  const { ownCategories, categoriesMap, categoryOrder } = storeToRefs(categoriesStore);
  const { addErrorNotification, addSuccessNotification } = useNotificationCenter();
  const { patchAsync: patchSettings } = useUserSettings();

  const pendingMoves = ref<PendingCategoryMove[]>([]);
  const pendingOrder = ref<CategoryOrder>({});

  const localCategories = computed<FormattedCategory[]>(() =>
    buildCategoriesObjectGraph({
      items: applyPendingMoves({ categories: ownCategories.value, moves: pendingMoves.value }),
      order: { ...categoryOrder.value, ...pendingOrder.value },
    }),
  );

  const draggedCategory = ref<FormattedCategory | null>(null);
  const isTopLevelZoneActive = ref(false);
  const isSavingMoves = ref(false);
  const isOrganizing = ref(false);
  const dragHoverError = ref<string | null>(null);
  const queuePopoverOpen = ref(false);

  const hasPendingChanges = computed(() => pendingMoves.value.length > 0 || Object.keys(pendingOrder.value).length > 0);

  const queuedMoves = computed<QueuedCategoryMove[]>(() =>
    netMoves({ moves: pendingMoves.value, categories: ownCategories.value }).map((move) => ({
      ...move,
      name: categoriesMap.value[move.categoryId]?.name ?? '',
      destinationName: move.parentId
        ? (categoriesMap.value[move.parentId]?.name ?? '')
        : t('settings.categories.topLevel'),
    })),
  );

  // Re-validate on every queue mutation: each queued move was validated against the tree
  // its predecessors produced, so removing or invalidating one entry can leave survivors
  // that cycle or orphan, and an inconsistent queue renders a broken tree.
  const setPendingMoves = (moves: PendingCategoryMove[]) => {
    const sanitized = sanitizeMoves({ categories: ownCategories.value, moves, maxNesting: MAX_CATEGORIES_NESTING });
    const dropped = moves.length - sanitized.length;
    if (dropped > 0) {
      addErrorNotification(t('settings.categories.notifications.staleMovesRemoved', dropped));
    }
    pendingMoves.value = sanitized;
    if (!sanitized.length) queuePopoverOpen.value = false;
  };

  const unqueueMove = (categoryId: RecordId) => {
    setPendingMoves(pendingMoves.value.filter((move) => move.categoryId !== categoryId));
  };

  // A reload can invalidate queued moves (a category deleted, a dialog edit applied), so
  // re-check the queue against every fresh tree.
  watch(ownCategories, () => {
    if (pendingMoves.value.length) setPendingMoves(pendingMoves.value);
  });

  const cancelOrganizing = () => {
    pendingMoves.value = [];
    pendingOrder.value = {};
    queuePopoverOpen.value = false;
    isOrganizing.value = false;
  };

  const canDropOnTopLevel = computed(
    () =>
      !!draggedCategory.value &&
      categoryDropError({ dragged: draggedCategory.value, target: null, maxNesting: MAX_CATEGORIES_NESTING }) === null,
  );

  // 'self' maps to no message: the source row is already dimmed, a chip there is noise.
  const DROP_ERROR_MESSAGE_KEYS: Partial<Record<CategoryDropError, string>> = {
    'current-parent': 'settings.categories.dropErrors.currentParent',
    'inside-itself': 'settings.categories.dropErrors.insideItself',
    'internal-target': 'settings.categories.dropErrors.internalTarget',
    'too-deep': 'settings.categories.dropErrors.tooDeep',
    'children-too-deep': 'settings.categories.dropErrors.childrenTooDeep',
  };

  const categoryDropErrorMessage = ({
    target,
    depth,
    position,
  }: {
    target: FormattedCategory;
    depth: number;
    position: CategoryDropPosition;
  }): string | null => {
    if (!draggedCategory.value) return '';

    const params = { dragged: draggedCategory.value, target, targetDepth: depth, maxNesting: MAX_CATEGORIES_NESTING };
    const reason = position === 'inside' ? categoryDropError(params) : categorySiblingDropError(params);

    if (reason === null) return null;

    const key = DROP_ERROR_MESSAGE_KEYS[reason];
    return key ? t(key, { max: MAX_CATEGORIES_NESTING }) : '';
  };

  const handleDragStart = (category: FormattedCategory) => {
    draggedCategory.value = category;
  };

  const handleDragEnd = () => {
    draggedCategory.value = null;
    isTopLevelZoneActive.value = false;
    dragHoverError.value = null;
  };

  const handleTopLevelDragOver = (event: DragEvent) => {
    if (!canDropOnTopLevel.value) return;

    event.preventDefault();
    isTopLevelZoneActive.value = true;
  };

  const queueMove = ({ parentId }: { parentId: RecordId | null }) => {
    const dragged = draggedCategory.value;

    handleDragEnd();

    if (!dragged) return;

    pendingMoves.value.push({ categoryId: dragged.id, parentId });

    if (parentId && !expandedCategories.value.includes(parentId)) {
      expandedCategories.value.push(parentId);
    }
  };

  const handleDropOnCategory = ({
    target,
    position,
  }: {
    target: FormattedCategory;
    position: CategoryDropPosition;
  }) => {
    const dragged = draggedCategory.value;
    if (!dragged || position === 'inside') return queueMove({ parentId: target.id });

    if (dragged.parentId === target.parentId) handleDragEnd();
    else queueMove({ parentId: target.parentId });

    const siblings = target.parentId
      ? findFormattedCategoryById(localCategories.value, target.parentId)?.subCategories
      : localCategories.value;
    const ids =
      siblings &&
      reorderSiblingIds({
        siblingIds: siblings.map((category) => category.id),
        draggedId: dragged.id,
        targetId: target.id,
        position,
      });
    if (ids) pendingOrder.value = { ...pendingOrder.value, [target.parentId ?? CATEGORY_ORDER_ROOT_KEY]: ids };
  };

  const handleDropOnTopLevel = () => queueMove({ parentId: null });

  const savePendingMoves = async () => {
    if (!hasPendingChanges.value || isSavingMoves.value) return;

    const moves = [...pendingMoves.value];
    isSavingMoves.value = true;

    let completed = 0;
    let failure: unknown = null;

    try {
      // Each move was validated against the tree its predecessors produced, so replaying
      // them out of order or in parallel can trip the nesting limit server-side.
      for (const move of moves) {
        try {
          await editCategory({ categoryId: move.categoryId, parentId: move.parentId });
          completed += 1;
        } catch (err) {
          failure = err;
          break;
        }
      }

      // On failure the completed prefix is already persisted; the failed move is reported
      // and dropped, while moves that never ran stay queued for re-validation after reload.
      pendingMoves.value = failure ? moves.slice(completed + 1) : [];

      // A failed patch is already reported by `useUserSettings`, and the order stays queued.
      let isOrderSaved = true;
      if (!failure && Object.keys(pendingOrder.value).length) {
        isOrderSaved = await patchSettings({ categoryOrder: pendingOrder.value }).then(
          () => true,
          () => false,
        );
        if (isOrderSaved) pendingOrder.value = {};
      }

      await categoriesStore.loadCategories({ force: true });

      if (failure) {
        addErrorNotification(
          failure instanceof ApiErrorResponseError && failure.data.message
            ? failure.data.message
            : t('settings.categories.notifications.moveFailed'),
        );
      } else if (isOrderSaved) {
        addSuccessNotification(t('settings.categories.notifications.saveSuccess'));
        queuePopoverOpen.value = false;
        isOrganizing.value = false;
      }
    } finally {
      isSavingMoves.value = false;
    }
  };

  return {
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
  };
}
