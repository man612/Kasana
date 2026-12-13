import type { RouteRecordRaw } from 'vue-router';

import { ROUTES_NAMES } from './constants';

export const settingsDataManagementRoutes: RouteRecordRaw[] = [
  {
    path: 'data-management',
    name: ROUTES_NAMES.settingsDataManagement,
    component: () => import('@/pages/settings/subpages/data-management/index.vue'),
    redirect: { name: ROUTES_NAMES.settingsDataManagementImport },
    meta: { i18nChunks: ['settings/data-management'] },
    children: [
      {
        path: 'import',
        name: ROUTES_NAMES.settingsDataManagementImport,
        component: () => import('@/pages/settings/subpages/data-management/pages/import.vue'),
      },
      {
        path: 'export',
        name: ROUTES_NAMES.settingsDataManagementExport,
        component: () => import('@/pages/settings/subpages/data-management/pages/export.vue'),
      },
    ],
  },
  {
    path: 'data-management/export/configure',
    name: ROUTES_NAMES.settingsDataManagementExportConfigure,
    component: () => import('@/pages/settings/subpages/data-management/pages/export-configure.vue'),
    meta: { i18nChunks: ['settings/data-management'] },
  },
  {
    path: 'data-management/import/csv',
    name: ROUTES_NAMES.importCsv,
    component: () => import('@/pages/import-export/csv-import.vue'),
    meta: {
      i18nChunks: ['pages/import-csv', 'pages/import-shared', 'settings/data-management'],
    },
  },
  {
    path: 'data-management/import/text-source',
    name: ROUTES_NAMES.importStatement,
    component: () => import('@/pages/import-export/statement-parser/index.vue'),
    meta: { i18nChunks: ['pages/import-statement', 'pages/import-shared', 'settings/data-management'] },
  },
  {
    path: 'data-management/import/ynab',
    name: ROUTES_NAMES.importYnab,
    component: () => import('@/pages/import-export/ynab-import/index.vue'),
    meta: {
      i18nChunks: ['pages/import-ynab', 'pages/import-shared', 'settings/data-management'],
    },
  },
  {
    path: 'data-management/import/budget-bakers-wallet',
    name: ROUTES_NAMES.importBudgetBakersWallet,
    component: () => import('@/pages/import-export/budget-bakers-wallet-import/index.vue'),
    meta: {
      i18nChunks: ['pages/import-budget-bakers-wallet', 'pages/import-shared', 'settings/data-management'],
    },
  },
  {
    path: 'data-management/import/ms-money',
    name: ROUTES_NAMES.importMsMoney,
    component: () => import('@/pages/import-export/ms-money-import/index.vue'),
    meta: {
      i18nChunks: ['pages/import-ms-money', 'pages/import-shared', 'settings/data-management'],
    },
  },
  {
    path: 'data-management/import/ofx',
    name: ROUTES_NAMES.importOfx,
    component: () => import('@/pages/import-export/ofx-import/index.vue'),
    meta: {
      i18nChunks: ['pages/import-ofx', 'pages/import-shared', 'settings/data-management'],
    },
  },
  {
    path: 'data-management/import/history',
    name: ROUTES_NAMES.importHistory,
    component: () => import('@/pages/import-export/import-history/index.vue'),
    meta: { i18nChunks: ['pages/import-history', 'settings/data-management'] },
  },
];
