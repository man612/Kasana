import type { RouteRecordRaw } from 'vue-router';

import { ROUTES_NAMES } from './constants';

export const transactionsRoutes: RouteRecordRaw[] = [
  {
    path: '/transactions',
    name: ROUTES_NAMES.transactions,
    component: () => import('@/pages/records/root.vue'),
    meta: { navSection: 'transactions', i18nChunks: ['pages/transactions'] },
  },
  {
    path: '/transactions/trash',
    name: ROUTES_NAMES.transactionsTrash,
    component: () => import('@/pages/transactions-trash/index.vue'),
    meta: { navSection: 'transactions', i18nChunks: ['pages/transactions'] },
  },
  {
    path: '/transaction-groups',
    name: ROUTES_NAMES.transactionGroups,
    component: () => import('@/pages/transaction-groups/index.vue'),
    meta: { navSection: 'transactions', i18nChunks: ['pages/transactions'] },
  },
  {
    path: '/transactions/optimizations',
    name: ROUTES_NAMES.optimizations,
    component: () => import('@/pages/optimizations/index.vue'),
    meta: {
      navSection: 'transactions',
      i18nChunks: ['pages/optimizations', 'pages/automations', 'pages/transactions'],
    },
  },
  {
    path: '/transactions/optimizations/transfers',
    name: ROUTES_NAMES.optimizationsTransfers,
    component: () => import('@/pages/optimizations/transfers/index.vue'),
    meta: {
      navSection: 'transactions',
      i18nChunks: ['pages/optimizations', 'pages/transactions'],
    },
  },
  {
    path: '/transactions/optimizations/ai-categorization',
    name: ROUTES_NAMES.optimizationsAiCategorization,
    component: () => import('@/pages/optimizations/ai-categorization/index.vue'),
    meta: {
      navSection: 'transactions',
      i18nChunks: ['pages/optimizations', 'pages/transactions'],
    },
  },
  {
    path: '/transactions/optimizations/reconciliation',
    name: ROUTES_NAMES.optimizationsReconciliation,
    component: () => import('@/pages/optimizations/reconciliation/index.vue'),
    meta: {
      navSection: 'transactions',
      i18nChunks: ['pages/optimizations', 'pages/transactions'],
    },
  },
];
