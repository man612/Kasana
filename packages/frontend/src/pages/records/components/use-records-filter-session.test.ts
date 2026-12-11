import { DEFAULT_FILTERS, type FiltersStruct } from '@/components/records-filters/const';
import { DEFAULT_SORTING, type TableSorting } from '@/components/transactions-table/columns';
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD } from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { defineComponent, nextTick, ref } from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';

import { useRecordsFilterSession } from './use-records-filter-session';

const { track, activeView } = vi.hoisted(() => ({ track: vi.fn(), activeView: vi.fn() }));
vi.mock('./filter-analytics', () => ({ trackNewlyActiveFilters: track }));
vi.mock('@/components/records-filters/saved-views', () => ({ useActiveView: activeView }));

const dispose: Array<() => void> = [];
const key = 'records:filters';
beforeEach(() => {
  vi.clearAllMocks();
  sessionStorage.removeItem(key);
});
afterEach(() => {
  dispose.splice(0).forEach((fn) => fn());
  vi.useRealTimers();
  sessionStorage.removeItem(key);
});

async function setup(path = '/records') {
  const routeComponent = defineComponent({ render: () => null });
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/records', component: routeComponent }],
  });
  await router.push(path);
  const filters = ref<FiltersStruct>({ ...DEFAULT_FILTERS });
  const appliedFilters = ref<FiltersStruct>({ ...DEFAULT_FILTERS });
  const sorting = ref<TableSorting>({ ...DEFAULT_SORTING });
  const activeSavedView = ref<string | null>('saved-view-1');
  activeView.mockReturnValue(activeSavedView);
  const applyFilters = vi.fn(() => {
    appliedFilters.value = { ...filters.value };
  });
  const resetFilters = vi.fn(() => {
    filters.value = { ...DEFAULT_FILTERS };
    appliedFilters.value = { ...DEFAULT_FILTERS };
  });
  let session!: ReturnType<typeof useRecordsFilterSession>;
  const wrapper = mount(
    defineComponent({
      setup() {
        session = useRecordsFilterSession({ filters, appliedFilters, sorting, applyFilters, resetFilters });
        return () => null;
      },
    }),
    { global: { plugins: [router] } },
  );
  dispose.push(() => wrapper.unmount());
  return { router, filters, appliedFilters, sorting, activeSavedView, applyFilters, resetFilters, session };
}

it('applies a deep link before stale session data and detaches it from the active saved view', async () => {
  sessionStorage.setItem(
    key,
    JSON.stringify({
      filters: { accountIds: ['old-account'] },
      sorting: { ...DEFAULT_SORTING, order: SORT_DIRECTIONS.asc },
    }),
  );
  const { session, appliedFilters, sorting, activeSavedView, router } = await setup(
    '/records?categoryIds=groceries&start=2026-11-01',
  );
  await flushPromises();
  expect(appliedFilters.value.categoryIds).toEqual(['groceries']);
  expect(appliedFilters.value.accountIds).toEqual([]);
  expect(sorting.value).toEqual(DEFAULT_SORTING);
  expect(activeSavedView.value).toBe(null);
  expect(router.currentRoute.value.query).toEqual({});
  expect(session.timeGroupRange.value?.from).toBeInstanceOf(Date);
  expect(session.contentFiltersActive.value).toBe(true);
});

it('debounces draft filters exactly once while selection scope follows only applied filters and sorting', async () => {
  vi.useFakeTimers();
  const { filters, session, sorting, activeSavedView, applyFilters, resetFilters } = await setup();
  const unfiltered = session.selectionScopeKey.value;
  filters.value = { ...filters.value, noteIncludes: 'k' };
  await nextTick();
  await vi.advanceTimersByTimeAsync(150);
  filters.value = { ...filters.value, noteIncludes: 'kopi' };
  await nextTick();
  await vi.advanceTimersByTimeAsync(399);
  expect(session.selectionScopeKey.value).toBe(unfiltered);
  expect(applyFilters).not.toHaveBeenCalled();
  await vi.advanceTimersByTimeAsync(1);
  await nextTick();
  expect(applyFilters).toHaveBeenCalledTimes(1);
  expect(JSON.parse(session.selectionScopeKey.value).filters.noteIncludes).toBe('kopi');
  expect(track).toHaveBeenCalledTimes(2);
  sorting.value = { sortBy: TRANSACTION_SORT_FIELD.time, order: SORT_DIRECTIONS.asc };
  await nextTick();
  expect(JSON.parse(sessionStorage.getItem(key)!).sorting).toEqual(sorting.value);
  session.resetFiltersAndView();
  expect(resetFilters).toHaveBeenCalledTimes(1);
  expect(activeSavedView.value).toBe(null);
});

it('rehydrates ISO dates and sorting from tab storage when the URL has no recognized filters', async () => {
  const sort = { sortBy: TRANSACTION_SORT_FIELD.time, order: SORT_DIRECTIONS.asc };
  sessionStorage.setItem(key, JSON.stringify({ filters: { start: '2026-11-01T00:00:00.000Z' }, sorting: sort }));
  const { session, sorting, activeSavedView } = await setup('/records?irrelevant=yes');
  await nextTick();
  expect(sorting.value).toEqual(sort);
  expect(activeSavedView.value).toBe('saved-view-1');
  expect(session.timeGroupRange.value?.from?.toISOString()).toBe('2026-11-01T00:00:00.000Z');
  expect(session.contentFiltersActive.value).toBe(false);
});
