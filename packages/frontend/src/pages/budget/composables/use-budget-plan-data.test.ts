import { loadBudgetPlan, loadBudgetPlanPeriodView, loadBudgetPlanPeriods } from '@/api/budget-plans';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { ApiErrorResponseError } from '@/js/errors';
import { ROUTES_NAMES } from '@/routes/constants';
import {
  API_ERROR_CODES,
  type BudgetPlanDetails,
  type BudgetPlanPeriod,
  type BudgetPlanPeriodView,
  type RecordId,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { defineComponent } from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';

import { useBudgetPlanData } from './use-budget-plan-data';

vi.mock('@/api/budget-plans', () => ({
  loadBudgetPlan: vi.fn(),
  loadBudgetPlanPeriods: vi.fn(),
  loadBudgetPlanPeriodView: vi.fn(),
}));

const oldPeriod: BudgetPlanPeriod = { id: 'old', startDate: '2026-01-01', endDate: '2026-02-01', isCurrent: false };
const currentPeriod: BudgetPlanPeriod = {
  id: 'current',
  startDate: '2026-02-01',
  endDate: '2026-03-01',
  isCurrent: true,
};
const futurePeriod: BudgetPlanPeriod = { id: 'next', startDate: '2026-03-01', endDate: '2026-04-01', isCurrent: false };
const makeView = (period: BudgetPlanPeriod, available = -25000): BudgetPlanPeriodView => ({
  period,
  header: { totalAssigned: 200000, totalActivity: -225000, totalAvailable: available, totalCarriedIn: 0 },
  lines: [],
  groups: [],
  pool: null,
  unbudgeted: [],
  coverage: null,
  goals: null,
});
const plan: BudgetPlanDetails = {
  plan: {
    id: 'plan-1' as RecordId,
    userId: 1,
    name: 'Rumah',
    type: 'category_caps',
    currencyCode: 'IDR',
    cadence: 'months',
    intervalN: 1,
    anchorDate: '2026-01-01',
    secondAnchorDay: null,
    epochDate: '2026-01-01',
    carryPolicy: 'signed',
    autoAttachAccounts: false,
    poolFrom: currentPeriod.startDate,
    zeroSum: false,
    expectedIncome: null,
    createdAt: '2026-01-01',
    updatedAt: '2026-01-01',
    deletedAt: null,
  },
  accountIds: ['account-1'],
  lines: [
    {
      id: 'line-1',
      name: 'Live',
      sortOrder: 1,
      groupId: 'live',
      activeFrom: oldPeriod.startDate,
      activeUntil: null,
      categoryIds: [],
    },
    {
      id: 'line-2',
      name: 'Archived',
      sortOrder: 2,
      groupId: 'archived',
      activeFrom: oldPeriod.startDate,
      activeUntil: currentPeriod.startDate,
      categoryIds: [],
    },
  ],
};
const dispose: Array<() => void> = [];
beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(loadBudgetPlan).mockResolvedValue(plan);
  vi.mocked(loadBudgetPlanPeriods).mockResolvedValue([oldPeriod, currentPeriod, futurePeriod]);
  vi.mocked(loadBudgetPlanPeriodView).mockImplementation(async ({ periodId }) =>
    makeView([oldPeriod, currentPeriod, futurePeriod].find(({ id }) => id === periodId)!),
  );
});
afterEach(() => dispose.splice(0).forEach((fn) => fn()));

async function setup(period?: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const component = defineComponent({ render: () => null });
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/budget', name: ROUTES_NAMES.budget, component },
      { path: '/budget/:planId', name: 'plan-test', component },
    ],
  });
  await router.push({ name: 'plan-test', params: { planId: 'plan-1' }, query: { period, other: 'preserve' } });
  let data!: ReturnType<typeof useBudgetPlanData>;
  const wrapper = mount(
    defineComponent({
      setup() {
        data = useBudgetPlanData();
        return () => null;
      },
    }),
    { global: { plugins: [router, [VueQueryPlugin, { queryClient }]] } },
  );
  dispose.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { data, router, queryClient };
}

it('validates the URL, keeps placeholder/read-only signal and suppresses pre-pool carry', async () => {
  const { data, router, queryClient } = await setup('does-not-exist');
  await vi.waitFor(() => expect(data.view.value?.period.id).toBe('current'));
  expect(data.previousPeriod.value).toBeUndefined();
  expect(data.archivedLines.value.map(({ id }) => id)).toEqual(['line-2']);
  expect([...data.liveGroupIds.value]).toEqual(['live']);
  expect(data.goalUnit.value).toBe('month');
  expect(data.view.value?.header.totalAvailable).toBe(-25000);
  expect(loadBudgetPlanPeriodView).toHaveBeenCalledExactlyOnceWith({ planId: 'plan-1', periodId: 'current' });

  const pending = Promise.withResolvers<BudgetPlanPeriodView>();
  vi.mocked(loadBudgetPlanPeriodView).mockReturnValueOnce(pending.promise);
  data.selectPeriod({ periodId: 'next' });
  await vi.waitFor(() => expect(data.isViewPlaceholder.value).toBe(true));
  expect(data.view.value?.period.id).toBe('current');
  expect(data.previousPeriod.value?.id).toBe('current');
  expect(router.currentRoute.value.query).toMatchObject({ period: 'next', other: 'preserve' });
  pending.resolve(makeView(futurePeriod, 70000));
  await vi.waitFor(() => expect(data.view.value?.period.id).toBe('next'));
  expect(data.isViewPlaceholder.value).toBe(false);
  expect(queryClient.getQueryData([...VUE_QUERY_CACHE_KEYS.budgetPlanPeriodView, 'plan-1', 'next'])).toEqual(
    makeView(futurePeriod, 70000),
  );

  data.selectPeriod({ periodId: 'old' });
  await vi.waitFor(() => expect(data.view.value?.period.id).toBe('old'));
  expect(data.pastActiveFrom.value).toBe(oldPeriod.startDate);
});

it('retries only the failed query and keeps a cached view visible during refetch failure', async () => {
  vi.mocked(loadBudgetPlanPeriodView).mockRejectedValueOnce(new Error('offline'));
  const { data, queryClient } = await setup();
  await vi.waitFor(() => expect(data.hasLoadError.value).toBe(true));
  data.retryLoad();
  await vi.waitFor(() => expect(data.view.value?.period.id).toBe('current'));
  expect(data.hasLoadError.value).toBe(false);
  expect(loadBudgetPlan).toHaveBeenCalledTimes(1);
  expect(loadBudgetPlanPeriods).toHaveBeenCalledTimes(1);
  expect(loadBudgetPlanPeriodView).toHaveBeenCalledTimes(2);

  vi.mocked(loadBudgetPlanPeriodView).mockRejectedValueOnce(new Error('background only'));
  await queryClient.refetchQueries({ queryKey: [...VUE_QUERY_CACHE_KEYS.budgetPlanPeriodView, 'plan-1', 'current'] });
  await vi.waitFor(() => expect(loadBudgetPlanPeriodView).toHaveBeenCalledTimes(3));
  expect(data.hasLoadError.value).toBe(false);
  expect(data.view.value?.period.id).toBe('current');
});

it('drops the stale list before replacing a missing plan route', async () => {
  vi.mocked(loadBudgetPlan).mockRejectedValueOnce(
    new ApiErrorResponseError('Missing plan', {
      code: API_ERROR_CODES.notFound,
      message: 'Missing plan',
    }),
  );
  const { router, queryClient } = await setup();
  queryClient.setQueryData(VUE_QUERY_CACHE_KEYS.budgetPlans, [plan.plan]);
  let listAtRedirect: unknown = 'guard not reached';
  router.beforeEach((to) => {
    if (to.name === ROUTES_NAMES.budget) listAtRedirect = queryClient.getQueryData(VUE_QUERY_CACHE_KEYS.budgetPlans);
  });
  await vi.waitFor(() => expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.budget));
  expect(listAtRedirect).toBeUndefined();
});
