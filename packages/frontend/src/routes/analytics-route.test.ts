// @vitest-environment jsdom
import { ROUTES_NAMES } from './constants';
import { router } from './index';

const { loadAnalyticsLayout, loadCashFlow } = vi.hoisted(() => ({
  loadAnalyticsLayout: vi.fn(),
  loadCashFlow: vi.fn(),
}));
vi.mock('./guards', () => ({
  authPageGuard: vi.fn(),
  baseCurrencyExists: vi.fn(),
  billingPageGuard: vi.fn(),
  redirectRouteGuard: vi.fn(),
}));
vi.mock('@/pages/analytics/index.vue', () => {
  loadAnalyticsLayout();
  return { default: { name: 'SyntheticAnalyticsLayout' } };
});
vi.mock('@/pages/analytics/subpages/cash-flow/index.vue', () => {
  loadCashFlow();
  return { default: { name: 'SyntheticCashFlow' } };
});

const children = [
  ['trends-comparison', ROUTES_NAMES.analyticsTrendsComparison],
  ['cash-flow', ROUTES_NAMES.analyticsCashFlow],
  ['net-worth-history', ROUTES_NAMES.analyticsNetWorthHistory],
  ['fire', ROUTES_NAMES.analyticsFire],
  ['net-worth-drivers', ROUTES_NAMES.analyticsNetWorthDrivers],
  ['investment-contributions', ROUTES_NAMES.analyticsInvestmentContributions],
  ['pivot-report', ROUTES_NAMES.analyticsPivotReport],
  ['investment-calculator', ROUTES_NAMES.analyticsInvestmentCalculator],
] as const;

it('retains the Analytics branch, sibling slot and inherited chunk keys without evaluating route pages', async () => {
  const dashboard = router.options.routes.find((route) => route.name === ROUTES_NAMES.dashboard)!;
  const siblings = dashboard.children!;
  const index = siblings.findIndex((route) => route.name === ROUTES_NAMES.analytics);
  expect(siblings[index - 1]?.name).toBe(ROUTES_NAMES.ventureDealDetail);
  expect(siblings[index + 1]?.name).toBe(ROUTES_NAMES.budget);
  const analytics = siblings[index]!;
  expect(analytics.path).toBe('/analytics');
  expect(analytics.children?.map((record) => [record.path, record.name])).toEqual(children);
  expect(analytics.meta?.i18nChunks).toEqual(['pages/analytics', 'pages/transactions']);
  expect(typeof analytics.component).toBe('function');
  expect(analytics.children?.every((record) => typeof record.component === 'function')).toBe(true);

  for (const [path, name] of children) {
    const resolved = router.resolve({ name, query: { source: 'synthetic' } });
    expect(resolved.fullPath).toBe(`/analytics/${path}?source=synthetic`);
    expect(resolved.matched.map((record) => record.name)).toEqual([
      ROUTES_NAMES.dashboard,
      ROUTES_NAMES.analytics,
      name,
    ]);
    expect(resolved.meta.i18nChunks).toEqual(['pages/analytics', 'pages/transactions']);
    expect(router.resolve(resolved.path).name).toBe(name);
  }
  expect(loadAnalyticsLayout).not.toHaveBeenCalled();
  expect(loadCashFlow).not.toHaveBeenCalled();

  // Execute only this replaced lazy loader on a synthetic route: no global guards or session reads.
  const cashFlow = router.resolve({ name: ROUTES_NAMES.analyticsCashFlow }).matched.at(-1);
  const component = cashFlow?.components?.default;
  expect(typeof component).toBe('function');
  const loaded = await (component as () => Promise<{ default: { name: string } }>)();
  expect(loaded.default.name).toBe('SyntheticCashFlow');
  expect(loadCashFlow).toHaveBeenCalledOnce();
  expect(loadAnalyticsLayout).not.toHaveBeenCalled();
});
