import { ROUTES_NAMES } from './constants';
import { router } from './index';

const { loadDashboard, loadTransactions, loadTransferSuggestions } = vi.hoisted(() => ({
  loadDashboard: vi.fn(),
  loadTransactions: vi.fn(),
  loadTransferSuggestions: vi.fn(),
}));

vi.mock('./guards', () => ({
  authPageGuard: vi.fn(),
  baseCurrencyExists: vi.fn(),
  billingPageGuard: vi.fn(),
  redirectRouteGuard: vi.fn(),
}));
vi.mock('@/layouts/dashboard.vue', () => {
  loadDashboard();
  return { default: { name: 'SyntheticDashboard' } };
});
vi.mock('@/pages/records/root.vue', () => {
  loadTransactions();
  return { default: { name: 'SyntheticTransactions' } };
});
vi.mock('@/pages/optimizations/transfers/index.vue', () => {
  loadTransferSuggestions();
  return { default: { name: 'SyntheticTransferSuggestions' } };
});

const records = [
  ['/transactions', ROUTES_NAMES.transactions, ['pages/transactions']],
  ['/transactions/trash', ROUTES_NAMES.transactionsTrash, ['pages/transactions']],
  ['/transaction-groups', ROUTES_NAMES.transactionGroups, ['pages/transactions']],
  [
    '/transactions/optimizations',
    ROUTES_NAMES.optimizations,
    ['pages/optimizations', 'pages/automations', 'pages/transactions'],
  ],
  [
    '/transactions/optimizations/transfers',
    ROUTES_NAMES.optimizationsTransfers,
    ['pages/optimizations', 'pages/transactions'],
  ],
  [
    '/transactions/optimizations/ai-categorization',
    ROUTES_NAMES.optimizationsAiCategorization,
    ['pages/optimizations', 'pages/transactions'],
  ],
  [
    '/transactions/optimizations/reconciliation',
    ROUTES_NAMES.optimizationsReconciliation,
    ['pages/optimizations', 'pages/transactions'],
  ],
] as const;

it('resolves the Transactions family in its existing Dashboard sibling slots without loading pages', async () => {
  const siblings = router.options.routes.find((route) => route.name === ROUTES_NAMES.dashboard)?.children ?? [];
  const index = siblings.findIndex((route) => route.name === ROUTES_NAMES.transactions);
  const family = siblings.slice(index, index + records.length);

  expect(siblings[index - 1]?.name).toBe(ROUTES_NAMES.subscriptionDetails);
  expect(siblings[index + records.length]?.name).toBe(ROUTES_NAMES.automations);
  expect(family.map(({ path, name, meta }) => [path, name, meta?.i18nChunks])).toEqual(records);
  expect(
    family.every(({ component, children, redirect }) => typeof component === 'function' && !children && !redirect),
  ).toBe(true);

  for (const [path, name, i18nChunks] of records) {
    const named = router.resolve({ name, query: { source: 'synthetic' } });
    expect(named.fullPath).toBe(`${path}?source=synthetic`);
    expect(named.matched.map((record) => record.name)).toEqual([ROUTES_NAMES.dashboard, name]);
    expect(named.meta).toEqual({ navSection: 'transactions', i18nChunks });
    expect(router.resolve(path).name).toBe(name);
  }
  expect(router.currentRoute.value.matched).toEqual([]);
  expect(loadDashboard).not.toHaveBeenCalled();
  expect(loadTransactions).not.toHaveBeenCalled();
  expect(loadTransferSuggestions).not.toHaveBeenCalled();

  // Import only the mocked lazy module. There is no navigation, guard execution or session access.
  const component = router.resolve({ name: ROUTES_NAMES.optimizationsTransfers }).matched.at(-1)?.components?.default;
  expect(typeof component).toBe('function');
  const loaded = await (component as () => Promise<{ default: { name: string } }>)();
  expect(loaded.default.name).toBe('SyntheticTransferSuggestions');
  expect(loadTransferSuggestions).toHaveBeenCalledOnce();
  expect(loadDashboard).not.toHaveBeenCalled();
  expect(loadTransactions).not.toHaveBeenCalled();
});
