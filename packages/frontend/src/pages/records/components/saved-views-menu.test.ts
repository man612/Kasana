// @vitest-environment jsdom
import { loadTransactionsSummary } from '@/api/transactions';
import { DEFAULT_FILTERS } from '@/components/records-filters/const';
import { resolveView } from '@/components/records-filters/saved-views';
import { buildFilterParams } from '@/components/records-filters/transactions-with-filters';
import { DEFAULT_SORTING } from '@/components/transactions-table/columns';
import { SORT_DIRECTIONS, type SavedTransactionView } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import SavedViewsMenu from './saved-views-menu.vue';

vi.mock('@/api/transactions', () => ({ loadTransactionsSummary: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: vi.fn(), addErrorNotification: vi.fn() }),
}));
const { useUserSettings } = vi.hoisted(() => ({ useUserSettings: vi.fn() }));
vi.mock('@/composable/data-queries/user-settings', () => ({ useUserSettings }));

const cleanups: (() => void)[] = [];
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  sessionStorage.removeItem('records:active-view');
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

const byText = (text: string) => {
  const element = [...document.body.querySelectorAll<HTMLButtonElement>('button')].find(
    (button) => button.textContent?.trim() === text,
  );
  if (!element) throw new Error(`Missing action: ${text}`);
  return element;
};

it('keeps cached duplicate counts, native nested row actions and selected view identity in sync through reorder', async () => {
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  );
  const first: SavedTransactionView = {
    id: 'synthetic-first',
    name: 'Synthetic First',
    filters: { accountIds: ['synthetic-account'] },
    sorting: DEFAULT_SORTING,
    datePreset: 'thisMonth',
  };
  const second: SavedTransactionView = {
    ...first,
    id: 'synthetic-second',
    name: 'Synthetic Second',
    sorting: { ...DEFAULT_SORTING, order: SORT_DIRECTIONS.asc },
  };
  const settings = ref({ savedTransactionViews: [first, second] });
  const isPatching = ref(false);
  const pending = Promise.withResolvers<void>();
  const patchAsync = vi.fn(async ({ savedTransactionViews }: { savedTransactionViews: SavedTransactionView[] }) => {
    isPatching.value = true;
    await pending.promise;
    settings.value = { savedTransactionViews };
    isPatching.value = false;
  });
  useUserSettings.mockReturnValue({ data: settings, patchAsync, isPatching });
  const summary = Promise.withResolvers<Awaited<ReturnType<typeof loadTransactionsSummary>>>();
  vi.mocked(loadTransactionsSummary).mockReturnValue(summary.promise);

  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  const wrapper = mount(SavedViewsMenu, {
    props: { filters: { ...DEFAULT_FILTERS }, sorting: DEFAULT_SORTING },
    attachTo: document.body,
    global: {
      plugins: [[VueQueryPlugin, { queryClient }], createI18n({ legacy: false, locale: 'en', missingWarn: false })],
      stubs: { DesktopOnlyTooltip: { template: '<span><slot /></span>' } },
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });

  const trigger = wrapper.get<HTMLButtonElement>('[data-testid="saved-views-trigger"]');
  expect(loadTransactionsSummary).not.toHaveBeenCalled();
  await trigger.trigger('click');
  const rowButtons = () =>
    [...document.body.querySelectorAll<HTMLButtonElement>('button')].filter(
      (button) => button.textContent?.trim().startsWith('Synthetic ') && button !== trigger.element,
    );
  await vi.waitFor(() => expect(rowButtons()).toHaveLength(2));
  expect(loadTransactionsSummary).toHaveBeenCalledExactlyOnceWith(
    buildFilterParams({ filter: resolveView({ view: first }).filters }),
  );
  expect(rowButtons().every((row) => row.querySelector('.animate-pulse'))).toBe(true);

  summary.resolve({ count: 0, expense: 0, income: 0, net: 0, transfers: 0 });
  await vi.waitFor(() =>
    expect(rowButtons().every((row) => row.querySelector('.tabular-nums')?.textContent?.trim() === '0')).toBe(true),
  );
  expect(rowButtons()[0]?.textContent).toContain(
    'transactions.filters.dateRange.presets.thisMonth · transactions.savedViews.filtersCount',
  );

  const actions = () => [
    ...document.body.querySelectorAll<HTMLButtonElement>('button[aria-label="transactions.savedViews.actions"]'),
  ];
  const firstAction = actions()[0]!;
  firstAction.click();
  await vi.waitFor(() => expect(byText('transactions.savedViews.moveUp').disabled).toBe(true));
  byText('transactions.savedViews.moveDown').click();
  await nextTick();
  expect(patchAsync).toHaveBeenCalledExactlyOnceWith({ savedTransactionViews: [second, first] });
  expect(byText('transactions.savedViews.moveDown').disabled).toBe(true);
  expect(wrapper.emitted('applied')).toBeUndefined();

  pending.resolve();
  await flushPromises();
  await vi.waitFor(() => expect(rowButtons()[0]?.textContent?.trim().startsWith(second.name)).toBe(true));
  expect(actions()[1]).toBe(firstAction);
  expect(loadTransactionsSummary).toHaveBeenCalledTimes(1);

  rowButtons()[0]!.click();
  await vi.waitFor(() => expect(trigger.attributes('aria-expanded')).toBe('false'));
  expect(wrapper.emitted('update:filters')).toEqual([[resolveView({ view: second }).filters]]);
  expect(wrapper.emitted('update:sorting')).toEqual([[second.sorting]]);
  expect(wrapper.emitted('applied')).toEqual([[]]);
  expect(trigger.text()).toBe(second.name);
  expect(JSON.parse(sessionStorage.getItem('records:active-view') ?? 'null')?.id).toBe(second.id);

  await trigger.trigger('click');
  await vi.waitFor(() => expect(rowButtons()).toHaveLength(2));
  expect(loadTransactionsSummary).toHaveBeenCalledTimes(1);
});

it('keeps a rolling preset based on the active day and only rebases the active stamp after its accepted update', async () => {
  const today = new Date(2026, 10, 10, 12);
  const yesterday = new Date(2026, 10, 9, 12);
  vi.setSystemTime(today);
  const saved: SavedTransactionView = {
    id: 'synthetic-rolling',
    name: 'Rolling',
    filters: { accountIds: ['synthetic-account'] },
    sorting: DEFAULT_SORTING,
    datePreset: 'thisMonth',
  };
  sessionStorage.setItem('records:active-view', JSON.stringify({ id: saved.id, appliedOn: yesterday.toISOString() }));
  const oldFilters = resolveView({ view: saved, now: yesterday }).filters;
  const newFilters = resolveView({ view: saved, now: today }).filters;
  const settings = ref({ savedTransactionViews: [saved] });
  const patchAsync = vi.fn(async ({ savedTransactionViews }: { savedTransactionViews: SavedTransactionView[] }) => {
    settings.value = { savedTransactionViews };
  });
  useUserSettings.mockReturnValue({ data: settings, patchAsync, isPatching: ref(false) });
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  const imported = { ...oldFilters, batchId: 'synthetic-never-saved' };
  const wrapper = mount(SavedViewsMenu, {
    props: { block: true, filters: imported, sorting: DEFAULT_SORTING },
    attachTo: document.body,
    global: {
      plugins: [[VueQueryPlugin, { queryClient }], createI18n({ legacy: false, locale: 'en', missingWarn: false })],
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
    vi.useRealTimers();
  });
  const stamp = () => JSON.parse(sessionStorage.getItem('records:active-view') ?? 'null');
  const updateLabel = 'transactions.savedViews.updateShort';
  expect(wrapper.text()).not.toContain(updateLabel);
  expect(patchAsync).not.toHaveBeenCalled();

  const olderDraft = { ...imported, noteIncludes: 'untouched rolling dates' };
  await wrapper.setProps({ filters: olderDraft });
  byText(updateLabel).click();
  await flushPromises();
  expect(patchAsync).toHaveBeenCalledExactlyOnceWith({
    savedTransactionViews: [{ ...saved, filters: JSON.parse(JSON.stringify({ ...olderDraft, batchId: null })) }],
  });
  expect(stamp()).toEqual({ id: saved.id, appliedOn: yesterday.toISOString() });

  const newerDraft = { ...newFilters, noteIncludes: 'rebased after save' };
  await wrapper.setProps({ filters: newerDraft });
  patchAsync.mockRejectedValueOnce(new Error('Synthetic write failure'));
  byText(updateLabel).click();
  await flushPromises();
  expect(patchAsync).toHaveBeenCalledTimes(2);
  expect(stamp()).toEqual({ id: saved.id, appliedOn: yesterday.toISOString() });
  byText(updateLabel).click();
  await flushPromises();
  expect(patchAsync).toHaveBeenCalledTimes(3);
  expect(patchAsync).toHaveBeenLastCalledWith({
    savedTransactionViews: [{ ...saved, filters: JSON.parse(JSON.stringify({ ...newerDraft, batchId: null })) }],
  });
  expect(stamp()).toEqual({ id: saved.id, appliedOn: today.toISOString() });
  expect(wrapper.emitted('applied')).toBeUndefined();
  expect(loadTransactionsSummary).not.toHaveBeenCalled();
});
