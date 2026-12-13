import {
  getOnboardingState as fetchOnboardingStateApi,
  updateOnboardingState as updateOnboardingStateApi,
} from '@/api/onboarding';
import { useNotificationCenter } from '@/components/notification-center';
import { i18n } from '@/i18n';
import { defineStore, storeToRefs } from 'pinia';
import { computed, onScopeDispose, ref, watch } from 'vue';

import { getOnboardingCategories, getOnboardingCatalogTasks, RAW_CATEGORIES } from './onboarding-catalog';
import { useUserStore } from './user';

/** Ratio of the draggable guide button's left/top within its safe viewport. */
export interface QuickStartPosition {
  x: number;
  y: number;
}

const POSITION_STORAGE_KEY = 'kasana.quick-start-position-v1';

function readLocalSetting(key: string): string | null {
  try {
    return typeof window === 'undefined' ? null : window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

function saveLocalSetting(key: string, value: string | null) {
  try {
    if (typeof window === 'undefined') return;
    if (value === null) window.localStorage.removeItem(key);
    else window.localStorage.setItem(key, value);
  } catch {
    // Private browsing or disabled storage: controls still work for this session.
  }
}

function readQuickStartPosition(): QuickStartPosition | null {
  const raw = readLocalSetting(POSITION_STORAGE_KEY);
  if (!raw) return null;
  try {
    const data: unknown = JSON.parse(raw);
    if (typeof data !== 'object' || data === null) return null;
    const value = data as Record<string, unknown>;
    if (typeof value.x !== 'number' || typeof value.y !== 'number') return null;
    if (!Number.isFinite(value.x) || !Number.isFinite(value.y)) return null;
    if (value.x < 0 || value.x > 1 || value.y < 0 || value.y > 1) return null;
    return { x: value.x, y: value.y };
  } catch {
    return null;
  }
}

export type { OnboardingCategory, OnboardingTask } from './onboarding-catalog';

export const useOnboardingStore = defineStore('onboarding', () => {
  // External stores
  const userStore = useUserStore();
  const { isDemo } = storeToRefs(userStore);

  // State
  const completedTasks = ref<string[]>([]);
  const isDismissed = ref(false);
  const dismissedAt = ref<string | null>(null);
  const isPanelOpen = ref(false);
  const expandedCategories = ref<string[]>([]);
  const isLoading = ref(false);
  const isInitialized = ref(false);

  // The floating button's position follows the device viewport. Hiding Quick
  // Start is an account preference stored as an absolute server-side expiry.
  const triggerPosition = ref<QuickStartPosition | null>(readQuickStartPosition());
  const hiddenUntil = ref(0);
  const isSavingVisibility = ref(false);
  let visibilityRevision = 0;
  const { addErrorNotification } = useNotificationCenter();
  const visibilityTick = ref(0);
  // Date.now() is not reactive: schedule the exact deadline rather than
  // waiting for another unrelated store change or a page reload.
  let hiddenDeadlineTimer: ReturnType<typeof setTimeout> | undefined;
  const refreshHiddenDeadline = () => {
    if (hiddenDeadlineTimer !== undefined) {
      clearTimeout(hiddenDeadlineTimer);
      hiddenDeadlineTimer = undefined;
    }
    const remaining = hiddenUntil.value - Date.now();
    if (!Number.isFinite(remaining) || remaining <= 0) {
      if (hiddenUntil.value !== 0) {
        hiddenUntil.value = 0;
        visibilityTick.value++;
      }
      return;
    }
    // setTimeout is capped at a signed 32-bit millisecond delay.
    hiddenDeadlineTimer = setTimeout(refreshHiddenDeadline, Math.min(remaining, 2_147_483_647));
  };
  watch(hiddenUntil, refreshHiddenDeadline, { immediate: true });

  if (typeof window !== 'undefined') {
    // Background timers may be throttled, so compare against the original expiry on resume.
    window.addEventListener('focus', refreshHiddenDeadline);
    onScopeDispose(() => {
      if (hiddenDeadlineTimer !== undefined) clearTimeout(hiddenDeadlineTimer);
      window.removeEventListener('focus', refreshHiddenDeadline);
    });
  }

  const isAtDefaultPosition = computed(() => triggerPosition.value === null);
  const isTemporarilyHidden = computed(() => {
    void visibilityTick.value;
    return hiddenUntil.value > Date.now();
  });

  const setTriggerPosition = (position: QuickStartPosition, persist = true) => {
    if (!Number.isFinite(position.x) || !Number.isFinite(position.y)) return;
    triggerPosition.value = {
      x: Math.min(1, Math.max(0, position.x)),
      y: Math.min(1, Math.max(0, position.y)),
    };
    // Dragging fires many pointermove events: avoid synchronous storage writes per frame.
    if (persist) saveLocalSetting(POSITION_STORAGE_KEY, JSON.stringify(triggerPosition.value));
  };
  const resetTriggerPosition = () => {
    triggerPosition.value = null;
    saveLocalSetting(POSITION_STORAGE_KEY, null);
  };
  type VisibilitySave = {
    request: () => ReturnType<typeof updateOnboardingStateApi>;
    apply: (data: Awaited<ReturnType<typeof updateOnboardingStateApi>>) => void;
  };

  // Keep the write lock and account-bound completion in one place for all visibility actions.
  const saveVisibility = async (prepare: () => VisibilitySave) => {
    if (isSavingVisibility.value) return;
    isSavingVisibility.value = true;
    visibilityRevision++;
    const { request, apply } = prepare();
    const accountId = userStore.user?.id;
    try {
      const data = await request();
      if (accountId !== userStore.user?.id) return;
      apply(data);
    } catch {
      if (accountId === userStore.user?.id) addErrorNotification(i18n.global.t('common.errors.settingsSaveFailed'));
    } finally {
      if (accountId === userStore.user?.id) isSavingVisibility.value = false;
    }
  };

  const hideTriggerFor = (minutes: number) => {
    if (!Number.isFinite(minutes) || minutes <= 0) return Promise.resolve();
    return saveVisibility(() => {
      const deadline = Date.now() + minutes * 60_000;
      return {
        request: () => updateOnboardingStateApi({ state: { hiddenUntil: deadline } }),
        apply: (result) => {
          hiddenUntil.value = result.hiddenUntil ?? deadline;
          isPanelOpen.value = false;
        },
      };
    });
  };

  // Getters
  const categories = computed(() => getOnboardingCategories({ isDemo: isDemo.value, t: i18n.global.t }));

  const allTasks = computed(() => getOnboardingCatalogTasks({ isDemo: isDemo.value }));

  const totalTasks = computed(() => allTasks.value.length);

  // Only count tasks that exist in the current task list (filters out old/removed task IDs)
  const validTaskIds = computed(() => new Set(allTasks.value.map((t) => t.id)));
  const completedCount = computed(() => completedTasks.value.filter((id) => validTaskIds.value.has(id)).length);

  const progressPercentage = computed(() => Math.round((completedCount.value / totalTasks.value) * 100));

  const isAllComplete = computed(() => completedCount.value === totalTasks.value);

  const remainingCount = computed(() => totalTasks.value - completedCount.value);

  const shouldShowTrigger = computed(() => !isDismissed.value && isInitialized.value && !isTemporarilyHidden.value);

  const isTaskCompleted = (taskId: string): boolean => completedTasks.value.includes(taskId);

  const getCategoryProgress = (categoryId: string): { completed: number; total: number } => {
    const category = RAW_CATEGORIES.find((c) => c.id === categoryId);
    if (!category) return { completed: 0, total: 0 };
    const completed = category.tasks.filter((t) => isTaskCompleted(t.id)).length;
    return { completed, total: category.tasks.length };
  };

  const isCategoryExpanded = (categoryId: string): boolean => expandedCategories.value.includes(categoryId);

  const isCategoryComplete = (categoryId: string): boolean => {
    const progress = getCategoryProgress(categoryId);
    return progress.completed === progress.total;
  };

  // Actions
  const fetchOnboardingState = async () => {
    if (isLoading.value) return;
    const accountId = userStore.user?.id;
    const isFirstLoad = !isInitialized.value;
    const revision = visibilityRevision;
    isLoading.value = true;
    try {
      const data = await fetchOnboardingStateApi();
      if (accountId !== userStore.user?.id) return;
      const canRestoreVisibility = revision === visibilityRevision && !isSavingVisibility.value;
      if (canRestoreVisibility) {
        hiddenUntil.value = data.hiddenUntil ?? 0;
        isDismissed.value = data.isDismissed;
        dismissedAt.value = data.dismissedAt;
      }
      completedTasks.value = data.completedTasks;
      isInitialized.value = true;

      // Auto-open panel on first visit if not dismissed and not all complete.
      // Demo users land on a data-rich dashboard — starting collapsed avoids
      // shrinking the page content on first impression.
      if (
        canRestoreVisibility &&
        isFirstLoad &&
        !data.isDismissed &&
        !isTemporarilyHidden.value &&
        completedTasks.value.length < allTasks.value.length &&
        !isDemo.value
      ) {
        isPanelOpen.value = true;

        // Expand the first category that has incomplete tasks
        const firstIncompleteCategory = RAW_CATEGORIES.find((category) => {
          const hasIncompleteTasks = category.tasks.some((task) => !completedTasks.value.includes(task.id));
          return hasIncompleteTasks;
        });
        if (firstIncompleteCategory) {
          expandedCategories.value = [firstIncompleteCategory.id];
        }
      }
    } catch (error) {
      console.error('Failed to fetch onboarding state:', error);
    } finally {
      if (accountId === userStore.user?.id) isLoading.value = false;
    }
  };

  const completeTask = async (taskId: string) => {
    // Skip if already completed or if onboarding is dismissed
    if (completedTasks.value.includes(taskId) || isDismissed.value) return;

    // Optimistically update UI
    completedTasks.value = [...completedTasks.value, taskId];

    try {
      await updateOnboardingStateApi({
        state: { completedTasks: completedTasks.value },
      });
    } catch (error) {
      // Revert on failure
      completedTasks.value = completedTasks.value.filter((id) => id !== taskId);
      console.error('Failed to complete task:', error);
    }
  };

  const dismissPermanently = () =>
    saveVisibility(() => ({
      request: () =>
        updateOnboardingStateApi({
          state: { isDismissed: true, dismissedAt: new Date().toISOString() },
        }),
      apply: (data) => {
        isDismissed.value = data.isDismissed;
        dismissedAt.value = data.dismissedAt;
        isPanelOpen.value = false;
      },
    }));

  const reopen = () =>
    saveVisibility(() => ({
      request: () =>
        updateOnboardingStateApi({
          state: { isDismissed: false, dismissedAt: null, hiddenUntil: 0 },
        }),
      apply: (data) => {
        isDismissed.value = data.isDismissed;
        dismissedAt.value = data.dismissedAt;
        hiddenUntil.value = data.hiddenUntil ?? 0;
        void fetchOnboardingState();
      },
    }));

  const toggleCategory = (categoryId: string) => {
    const index = expandedCategories.value.indexOf(categoryId);
    if (index === -1) {
      expandedCategories.value.push(categoryId);
    } else {
      expandedCategories.value.splice(index, 1);
    }
  };

  const openPanel = () => {
    if (isTemporarilyHidden.value) return;
    isPanelOpen.value = true;
  };

  const closePanel = () => {
    isPanelOpen.value = false;
  };

  const reset = () => {
    completedTasks.value = [];
    isDismissed.value = false;
    dismissedAt.value = null;
    isPanelOpen.value = false;
    expandedCategories.value = [];
    isInitialized.value = false;
    hiddenUntil.value = 0;
    visibilityRevision++;
    isSavingVisibility.value = false;
    isLoading.value = false;
  };

  return {
    // State
    completedTasks,
    isDismissed,
    dismissedAt,
    isPanelOpen,
    expandedCategories,
    isLoading,
    isInitialized,

    // Getters
    categories,
    allTasks,
    totalTasks,
    completedCount,
    progressPercentage,
    isAllComplete,
    remainingCount,
    shouldShowTrigger,
    triggerPosition,
    hiddenUntil,
    isTemporarilyHidden,
    isAtDefaultPosition,
    setTriggerPosition,
    resetTriggerPosition,
    hideTriggerFor,
    isSavingVisibility,
    isTaskCompleted,
    getCategoryProgress,
    isCategoryExpanded,
    isCategoryComplete,

    // Actions
    fetchOnboardingState,
    completeTask,
    dismissPermanently,
    reopen,
    toggleCategory,
    openPanel,
    closePanel,
    reset,
  };
});
