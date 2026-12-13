import { ROUTES_NAMES } from './constants';
import { router } from './index';

const { loadDataManagement, loadCsv, loadExporter } = vi.hoisted(() => ({
  loadDataManagement: vi.fn(),
  loadCsv: vi.fn(),
  loadExporter: vi.fn(),
}));

vi.mock('./guards', () => ({
  authPageGuard: vi.fn(),
  baseCurrencyExists: vi.fn(),
  billingPageGuard: vi.fn(),
  redirectRouteGuard: vi.fn(),
}));
vi.mock('@/pages/settings/subpages/data-management/index.vue', () => {
  loadDataManagement();
  return { default: { name: 'SyntheticDataManagement' } };
});
vi.mock('@/pages/import-export/csv-import.vue', () => {
  loadCsv();
  return { default: { name: 'SyntheticCsv' } };
});
vi.mock('@/pages/settings/subpages/data-management/pages/export-configure.vue', () => {
  loadExporter();
  return { default: { name: 'SyntheticExporter' } };
});

const dataManagement = 'settings/data-management';
const importShared = 'pages/import-shared';
const familySiblings = [
  ['data-management/export/configure', ROUTES_NAMES.settingsDataManagementExportConfigure, [dataManagement]],
  ['data-management/import/csv', ROUTES_NAMES.importCsv, ['pages/import-csv', importShared, dataManagement]],
  [
    'data-management/import/text-source',
    ROUTES_NAMES.importStatement,
    ['pages/import-statement', importShared, dataManagement],
  ],
  ['data-management/import/ynab', ROUTES_NAMES.importYnab, ['pages/import-ynab', importShared, dataManagement]],
  [
    'data-management/import/budget-bakers-wallet',
    ROUTES_NAMES.importBudgetBakersWallet,
    ['pages/import-budget-bakers-wallet', importShared, dataManagement],
  ],
  [
    'data-management/import/ms-money',
    ROUTES_NAMES.importMsMoney,
    ['pages/import-ms-money', importShared, dataManagement],
  ],
  ['data-management/import/ofx', ROUTES_NAMES.importOfx, ['pages/import-ofx', importShared, dataManagement]],
  ['data-management/import/history', ROUTES_NAMES.importHistory, ['pages/import-history', dataManagement]],
] as const;
const tabs = [
  ['import', ROUTES_NAMES.settingsDataManagementImport],
  ['export', ROUTES_NAMES.settingsDataManagementExport],
] as const;

it('keeps the Data Management redirect and child tabs distinct from its sibling workflows', async () => {
  const settings = router.options.routes
    .find((route) => route.name === ROUTES_NAMES.dashboard)
    ?.children?.find((route) => route.name === ROUTES_NAMES.settings);
  const siblings = settings?.children ?? [];
  const index = siblings.findIndex((route) => route.name === ROUTES_NAMES.settingsDataManagement);
  const root = siblings[index]!;
  expect(siblings[index - 1]?.name).toBe(ROUTES_NAMES.settingsAccounts);
  expect(siblings[index + 1 + familySiblings.length]?.name).toBe(ROUTES_NAMES.settingsAppearance);
  expect([root.path, root.name, root.meta?.i18nChunks]).toEqual([
    'data-management',
    ROUTES_NAMES.settingsDataManagement,
    [dataManagement],
  ]);
  expect(root.redirect).toEqual({ name: ROUTES_NAMES.settingsDataManagementImport });
  expect(root.children?.map(({ path, name }) => [path, name])).toEqual(tabs);
  expect(typeof root.component).toBe('function');
  expect(root.children?.every(({ component }) => typeof component === 'function')).toBe(true);

  const workflowRecords = siblings.slice(index + 1, index + 1 + familySiblings.length);
  expect(workflowRecords.map(({ path, name, meta }) => [path, name, meta?.i18nChunks])).toEqual(familySiblings);
  expect(
    workflowRecords.every(
      ({ children, redirect, component }) => !children && !redirect && typeof component === 'function',
    ),
  ).toBe(true);

  const commonParents = [ROUTES_NAMES.dashboard, ROUTES_NAMES.settings];
  const rootResolved = router.resolve('/settings/data-management');
  expect(rootResolved.matched.map(({ name }) => name)).toEqual([...commonParents, ROUTES_NAMES.settingsDataManagement]);
  for (const [path, name] of tabs) {
    const resolved = router.resolve({ name });
    expect(resolved.path).toBe(`/settings/data-management/${path}`);
    expect(resolved.matched.map((record) => record.name)).toEqual([
      ...commonParents,
      ROUTES_NAMES.settingsDataManagement,
      name,
    ]);
    expect(resolved.meta.i18nChunks).toEqual([dataManagement]);
    expect(router.resolve(resolved.path).name).toBe(name);
  }
  for (const [path, name, i18nChunks] of familySiblings) {
    const resolved = router.resolve({ name, query: { source: 'synthetic' } });
    expect(resolved.fullPath).toBe(`/settings/${path}?source=synthetic`);
    expect(resolved.matched.map((record) => record.name)).toEqual([...commonParents, name]);
    expect(resolved.meta.i18nChunks).toEqual(i18nChunks);
    expect(router.resolve(resolved.path).name).toBe(name);
  }
  expect(router.currentRoute.value.matched).toEqual([]);
  expect(loadDataManagement).not.toHaveBeenCalled();
  expect(loadCsv).not.toHaveBeenCalled();
  expect(loadExporter).not.toHaveBeenCalled();

  // Evaluate only the replaced lazy entry; no live page, navigation, session or provider.
  const component = router.resolve({ name: ROUTES_NAMES.importCsv }).matched.at(-1)?.components?.default;
  expect(typeof component).toBe('function');
  const loaded = await (component as () => Promise<{ default: { name: string } }>)();
  expect(loaded.default.name).toBe('SyntheticCsv');
  expect(loadCsv).toHaveBeenCalledOnce();
  expect(loadDataManagement).not.toHaveBeenCalled();
  expect(loadExporter).not.toHaveBeenCalled();
});
