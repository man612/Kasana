import { getOnboardingState, updateOnboardingState } from '@/api/onboarding';
import { ROUTES_NAMES } from '@/routes/constants';
import { USER_ROLES } from '@bt/shared/types';
import { USER } from '@tests/mocks';
import { createPinia, setActivePinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useOnboardingStore } from './onboarding';
import { useUserStore } from './user';

const { addErrorNotification } = vi.hoisted(() => ({ addErrorNotification: vi.fn() }));
vi.mock('@/api/onboarding', () => ({ getOnboardingState: vi.fn(), updateOnboardingState: vi.fn() }));
vi.mock('@/api', () => ({ loadUserData: vi.fn(), startFeatureTrial: vi.fn() }));
vi.mock('@/components/notification-center', () => ({ useNotificationCenter: () => ({ addErrorNotification }) }));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));

const update = vi.mocked(updateOnboardingState);
const fetchState = vi.mocked(getOnboardingState);
type State = Awaited<ReturnType<typeof updateOnboardingState>>;
const state = (overrides: Partial<State> = {}): State => ({
  completedTasks: [],
  isDismissed: false,
  dismissedAt: null,
  ...overrides,
});
const now = new Date('2026-12-09T12:00:00Z');
const deferred = () => {
  let resolve!: (value: State) => void;
  let reject!: (error: Error) => void;
  const promise = new Promise<State>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
};

describe('Quick Start visibility saves', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.useFakeTimers();
    vi.setSystemTime(now);
    setActivePinia(createPinia());
    useUserStore().user = USER;
    fetchState.mockResolvedValue(state());
  });

  afterEach(() => {
    useOnboardingStore().$dispose();
    vi.useRealTimers();
  });

  it('projects the ordered catalog and known progress without changing role-specific first-open behavior', async () => {
    const store = useOnboardingStore();
    const completed = ['create-account', 'add-transaction', 'create-category', 'legacy-removed-task'];
    fetchState.mockResolvedValue(state({ completedTasks: completed }));
    await store.fetchOnboardingState();

    expect(store.categories.map(({ id, icon, tasks }) => [id, icon, tasks.length])).toEqual([
      ['getting-started', 'rocket', 2],
      ['advanced-transactions', 'layers', 5],
      ['organization', 'folder', 6],
      ['bank-import', 'link', 1],
      ['analytics', 'chart', 2],
      ['ai-settings', 'sparkles', 2],
      ['sharing', 'users', 2],
    ]);
    expect(store.allTasks.map(({ id }) => id)).toEqual(
      store.categories.flatMap(({ tasks }) => tasks.map(({ id }) => id)),
    );
    const tracker = store.categories
      .find(({ id }) => id === 'organization')
      ?.tasks.find(({ id }) => id === 'create-tracker');
    expect(tracker).toEqual({
      id: 'create-tracker',
      route: ROUTES_NAMES.plannedTrackers,
      title: 'dashboard.onboarding.quickStart.tasks.create-budget.title',
      description: 'dashboard.onboarding.quickStart.tasks.create-budget.description',
    });
    expect(store.getCategoryProgress('organization')).toEqual({ completed: 1, total: 6 });
    expect([store.completedCount, store.totalTasks, store.progressPercentage, store.remainingCount]).toEqual([
      3, 20, 15, 17,
    ]);
    expect(store.completedTasks).toEqual(completed);
    expect(store.isPanelOpen).toBe(true);
    expect(store.expandedCategories).toEqual(['advanced-transactions']);

    const categories = store.categories;
    store.reset();
    useUserStore().user = { ...USER, id: USER.id + 1, role: USER_ROLES.demo };
    await store.fetchOnboardingState();
    expect(store.categories).toEqual(categories);
    expect(store.isPanelOpen).toBe(false);
    expect(store.expandedCategories).toEqual([]);
    expect(fetchState).toHaveBeenCalledTimes(2);
    expect(update).not.toHaveBeenCalled();
  });

  it('retains the deadline fallback and closes the panel only after success', async () => {
    const store = useOnboardingStore();
    store.isPanelOpen = true;
    const pending = deferred();
    update.mockReturnValueOnce(pending.promise);
    const save = store.hideTriggerFor(5);
    expect(store.isSavingVisibility).toBe(true);
    expect(store.isPanelOpen).toBe(true);
    expect(update).toHaveBeenCalledWith({ state: { hiddenUntil: now.getTime() + 300_000 } });
    pending.resolve(state());
    await save;
    expect(store.hiddenUntil).toBe(now.getTime() + 300_000);
    expect(store.isPanelOpen).toBe(false);
    expect(store.isSavingVisibility).toBe(false);
  });

  it('keeps dismissal and reopen payloads distinct and refetches only on reopen', async () => {
    const store = useOnboardingStore();
    store.isPanelOpen = true;
    update.mockResolvedValueOnce(state({ isDismissed: true, dismissedAt: now.toISOString() }));
    await store.dismissPermanently();
    expect(update).toHaveBeenNthCalledWith(1, { state: { isDismissed: true, dismissedAt: now.toISOString() } });
    expect(store.isDismissed).toBe(true);
    expect(store.dismissedAt).toBe(now.toISOString());
    expect(store.isPanelOpen).toBe(false);
    expect(fetchState).not.toHaveBeenCalled();
    update.mockResolvedValueOnce(state({ hiddenUntil: 0 }));
    await store.reopen();
    expect(update).toHaveBeenNthCalledWith(2, { state: { isDismissed: false, dismissedAt: null, hiddenUntil: 0 } });
    expect(store.isDismissed).toBe(false);
    expect(store.dismissedAt).toBeNull();
    expect(store.hiddenUntil).toBe(0);
    expect(fetchState).toHaveBeenCalledTimes(1);
  });

  it('rejects invalid durations and serializes all three visibility actions', async () => {
    const store = useOnboardingStore();
    for (const minutes of [0, -1, NaN, Infinity]) await store.hideTriggerFor(minutes);
    expect(update).not.toHaveBeenCalled();
    const pending = deferred();
    update.mockReturnValueOnce(pending.promise);
    const save = store.hideTriggerFor(5);
    await store.dismissPermanently();
    await store.reopen();
    await store.hideTriggerFor(10);
    expect(update).toHaveBeenCalledTimes(1);
    pending.resolve(state({ hiddenUntil: now.getTime() + 1000 }));
    await save;
    expect(store.hiddenUntil).toBe(now.getTime() + 1000);
  });

  it.each(['hide', 'dismiss', 'reopen'] as const)(
    'keeps local state and releases the lock after %s failure',
    async (action) => {
      const store = useOnboardingStore();
      store.isPanelOpen = true;
      update.mockRejectedValueOnce(new Error('write failed'));
      if (action === 'hide') await store.hideTriggerFor(5);
      else if (action === 'dismiss') await store.dismissPermanently();
      else await store.reopen();
      expect(store.isPanelOpen).toBe(true);
      expect(store.isDismissed).toBe(false);
      expect(store.hiddenUntil).toBe(0);
      expect(store.isSavingVisibility).toBe(false);
      expect(addErrorNotification).toHaveBeenCalledTimes(1);
      expect(addErrorNotification).toHaveBeenCalledWith('common.errors.settingsSaveFailed');
      expect(fetchState).not.toHaveBeenCalled();
    },
  );

  it.each(['resolve', 'reject'] as const)(
    'ignores a stale account completion (%s) without unlocking the new save',
    async (outcome) => {
      const store = useOnboardingStore();
      const first = deferred();
      const second = deferred();
      update.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
      const oldSave = store.dismissPermanently();
      useUserStore().user = { ...USER, id: USER.id + 1 };
      store.reset();
      const newSave = store.hideTriggerFor(5);
      if (outcome === 'resolve') first.resolve(state({ isDismissed: true, dismissedAt: now.toISOString() }));
      else first.reject(new Error('stale failure'));
      await oldSave;
      expect(store.isDismissed).toBe(false);
      expect(store.dismissedAt).toBeNull();
      expect(store.isSavingVisibility).toBe(true);
      expect(addErrorNotification).not.toHaveBeenCalled();
      second.resolve(state());
      await newSave;
      expect(store.hiddenUntil).toBe(now.getTime() + 300_000);
      expect(store.isSavingVisibility).toBe(false);
    },
  );
});
