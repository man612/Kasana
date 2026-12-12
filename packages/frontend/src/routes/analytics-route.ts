import type { RouteRecordRaw } from 'vue-router';

import { ROUTES_NAMES } from './constants';

export const analyticsRoute: RouteRecordRaw = {
  path: '/analytics',
  name: ROUTES_NAMES.analytics,
  component: () => import('@/pages/analytics/index.vue'),
  meta: { i18nChunks: ['pages/analytics', 'pages/transactions'] },
  children: [
    {
      path: 'trends-comparison',
      name: ROUTES_NAMES.analyticsTrendsComparison,
      component: () => import('@/pages/analytics/subpages/annual-overview/index.vue'),
    },
    {
      path: 'cash-flow',
      name: ROUTES_NAMES.analyticsCashFlow,
      component: () => import('@/pages/analytics/subpages/cash-flow/index.vue'),
    },
    {
      path: 'net-worth-history',
      name: ROUTES_NAMES.analyticsNetWorthHistory,
      component: () => import('@/pages/analytics/subpages/net-worth-history/index.vue'),
    },
    {
      path: 'fire',
      name: ROUTES_NAMES.analyticsFire,
      component: () => import('@/pages/analytics/subpages/fire/index.vue'),
    },
    {
      path: 'net-worth-drivers',
      name: ROUTES_NAMES.analyticsNetWorthDrivers,
      component: () => import('@/pages/analytics/subpages/net-worth-drivers/index.vue'),
    },
    {
      path: 'investment-contributions',
      name: ROUTES_NAMES.analyticsInvestmentContributions,
      component: () => import('@/pages/analytics/subpages/investment-contributions/index.vue'),
    },
    {
      path: 'pivot-report',
      name: ROUTES_NAMES.analyticsPivotReport,
      component: () => import('@/pages/analytics/subpages/pivot-report/index.vue'),
    },
    {
      path: 'investment-calculator',
      name: ROUTES_NAMES.analyticsInvestmentCalculator,
      component: () => import('@/pages/analytics/subpages/investment-calculator/index.vue'),
    },
  ],
};
