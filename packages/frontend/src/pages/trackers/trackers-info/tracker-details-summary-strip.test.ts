// @vitest-environment jsdom
import enCommon from '@/i18n/locales/chunks/en/common.json';
import enBudgetDetails from '@/i18n/locales/chunks/en/pages/budget-details.json';
import enBudgets from '@/i18n/locales/chunks/en/pages/budgets.json';
import idCommon from '@/i18n/locales/chunks/id/common.json';
import idBudgetDetails from '@/i18n/locales/chunks/id/pages/budget-details.json';
import idBudgets from '@/i18n/locales/chunks/id/pages/budgets.json';
import { currencyDisplayPreference, numberFormatLocale } from '@/js/helpers/formatters';
import {
  ACCESS_SOURCES,
  NONEXISTENT_ID,
  RESOURCE_TYPES,
  SHARE_PERMISSIONS,
  TRACKER_LIMIT_KINDS,
  TRACKER_STATUSES,
  type TrackerModel,
  type TrackerStatsResponse,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { defineComponent, nextTick } from 'vue';
import { createI18n } from 'vue-i18n';
import { RouterView, createMemoryHistory, createRouter } from 'vue-router';

import TrackerInfo from './index.vue';

const api = vi.hoisted(() => ({
  loadTrackerById: vi.fn(),
  loadTrackerStats: vi.fn(),
  syncTrackerRules: vi.fn(),
  listShareMembers: vi.fn(),
  invalidate: vi.fn(),
  removeLimits: vi.fn(),
  toggleArchive: vi.fn(),
  duplicate: vi.fn(),
}));

vi.mock('@/api/trackers', () => ({
  loadTrackerById: api.loadTrackerById,
  loadTrackerStats: api.loadTrackerStats,
  syncTrackerRules: api.syncTrackerRules,
}));
vi.mock('@/api/share', () => ({ listShareMembers: api.listShareMembers }));
vi.mock('@/composable', async () => {
  const { useFormatCurrency } = await import('@/composable/formatters');
  return { useFormatCurrency };
});
vi.mock('@/stores/currencies', async () => {
  const { reactive, ref } = await import('vue');
  return { useCurrenciesStore: () => reactive({ baseCurrency: ref({ currency: { code: 'IDR' } }) }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));
vi.mock('../components/use-tracker-actions', async () => {
  const { ref } = await import('vue');
  return {
    useInvalidateTracker: () => api.invalidate,
    useTrackerActions: () => ({
      archive: { isPending: ref(false) },
      unarchive: { isPending: ref(false) },
      toggleArchive: api.toggleArchive,
      duplicate: { isPending: ref(false), mutate: api.duplicate },
    }),
  };
});
vi.mock('./limits/use-tracker-line-mutations', async () => {
  const { ref } = await import('vue');
  return { useTrackerLineMutations: () => ({ deleteAllLines: { isPending: ref(false), mutate: api.removeLimits } }) };
});
vi.mock('./smart-tracking/use-tracker-suggestions', () => ({ useTrackerScanEvents: vi.fn() }));

const tracker: TrackerModel = {
  id: NONEXISTENT_ID,
  userId: 1,
  status: TRACKER_STATUSES.active,
  name: 'Synthetic project tracker',
  startDate: new Date(2026, 0, 10),
  endDate: new Date(2026, 0, 20),
  limitKind: TRACKER_LIMIT_KINDS.spending,
  limitAmount: 1000.25,
  rulesEnabled: false,
  rulesCleanup: false,
  rulesSyncedAt: null,
  archivePromptDismissed: false,
  aiEnabled: false,
  aiDescription: null,
  aiPreWindowDays: 0,
  aiLastScannedAt: null,
  lines: [],
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
};

const stats: TrackerStatsResponse = {
  summary: {
    actualIncome: 250.25,
    actualExpense: 1100.25,
    balance: -850,
    utilizationRate: 84.98,
    transactionsCount: 2,
    firstTransactionDate: '2026-01-11',
    lastTransactionDate: '2026-01-12',
  },
  lines: [],
  otherSpent: 1100.25,
};

const ReadOnlyTransactions = defineComponent({
  props: { canWrite: Boolean },
  template: '<div id="transaction-body" :data-write="String(canWrite)" />',
});

async function mountTracker() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/trackers/:id', component: TrackerInfo }],
  });
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      'en-US': { ...enCommon, ...enBudgets, ...enBudgetDetails },
      id: { ...idCommon, ...idBudgets, ...idBudgetDetails },
    },
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await router.push(`/trackers/${tracker.id}?tab=transactions`);
  await router.isReady();
  const wrapper = mount(RouterView, {
    attachTo: document.body,
    global: {
      plugins: [router, i18n, [VueQueryPlugin, { queryClient: client }]],
      stubs: {
        ResponsiveAlertDialog: true,
        ResponsiveDialog: true,
        ResponsiveTooltip: { template: '<span><slot /></span>' },
        DeleteTrackerDialog: true,
        TrackerSharingPanel: true,
        TransactionsList: ReadOnlyTransactions,
        TrackerLinesTable: true,
        TrackerStatistics: true,
      },
    },
  });
  return {
    wrapper,
    router,
    setIndonesian() {
      i18n.global.locale.value = 'id';
      numberFormatLocale.value = 'id-ID';
    },
    dispose() {
      wrapper.unmount();
      client.clear();
    },
  };
}

const rows = (wrapper: Awaited<ReturnType<typeof mountTracker>>['wrapper']) =>
  wrapper.findAll('.tabular-nums').map((value) => {
    const container = value.element.parentElement;
    return {
      label: container?.firstElementChild?.textContent?.trim(),
      value: value.element.firstElementChild?.textContent?.trim(),
      hint: value.element.children[1]?.textContent?.trim(),
      classes: value.element.firstElementChild?.className,
    };
  });

const clockAndLocale = {
  locale: numberFormatLocale.value,
  currency: currencyDisplayPreference.value,
};
beforeEach(() => {
  vi.setSystemTime(new Date(2026, 0, 15, 12));
  numberFormatLocale.value = 'en-US';
  currencyDisplayPreference.value = 'code';
  api.loadTrackerById.mockResolvedValue(tracker);
  api.loadTrackerStats.mockResolvedValue(stats);
  api.listShareMembers.mockResolvedValue({ members: [] });
  api.syncTrackerRules.mockResolvedValue({ added: 0, removed: 0 });
});
afterEach(() => {
  vi.useRealTimers();
  vi.resetAllMocks();
  numberFormatLocale.value = clockAndLocale.locale;
  currencyDisplayPreference.value = clockAndLocale.currency;
});

describe('tracker details mounted summary', () => {
  it('preserves dated spending limit, pending rows, signed precision, locale update and native opener focus', async () => {
    const pending = Promise.withResolvers<TrackerStatsResponse>();
    api.loadTrackerStats.mockReturnValue(pending.promise);
    const { wrapper, router, setIndonesian, dispose } = await mountTracker();
    try {
      await vi.waitFor(() =>
        expect(rows(wrapper).map(({ label }) => label)).toEqual(['Limit', 'Spent', 'Left', 'Income', 'Net']),
      );
      const opener = wrapper.get('button[aria-label="Share"]').element;
      if (!(opener instanceof HTMLButtonElement)) throw new Error('Expected a native share opener');
      opener.focus();
      expect(document.activeElement).toBe(opener);
      expect(rows(wrapper)[0]?.value).toBe('IDR 1,000.25');
      expect(
        rows(wrapper)
          .slice(1)
          .every(({ classes }) => classes?.includes('animate-pulse')),
      ).toBe(true);
      expect(wrapper.text()).toContain('Jan 10 → Jan 20, 2026');
      expect(wrapper.text()).toContain('5 days left');

      pending.resolve(stats);
      await vi.waitFor(() => expect(rows(wrapper)[1]?.value).toBe('IDR 850'));
      expect(rows(wrapper).map(({ value, hint }) => [value, hint])).toEqual([
        ['IDR 1,000.25', undefined],
        ['IDR 850', '85%'],
        ['IDR 150.25', 'IDR 25.04 / day'],
        ['IDR 250.25', undefined],
        ['-IDR 850', undefined],
      ]);
      expect(rows(wrapper)[4]?.classes).toContain('text-app-expense-color');
      expect(wrapper.text()).toContain('Jan 10 → Jan 20, 2026 · 2 transactions');
      expect(wrapper.get('button[data-value="transactions"]').attributes('aria-pressed')).toBe('true');
      expect(wrapper.get('#transaction-body').attributes('data-write')).toBe('true');
      expect(wrapper.get('button[aria-label="Share"]').element).toBe(opener);
      expect(document.activeElement).toBe(opener);
      expect(api.loadTrackerById).toHaveBeenCalledExactlyOnceWith({ trackerId: tracker.id });
      expect(api.loadTrackerStats).toHaveBeenCalledExactlyOnceWith({ trackerId: tracker.id });
      expect(api.listShareMembers).toHaveBeenCalledExactlyOnceWith({
        resourceType: RESOURCE_TYPES.tracker,
        resourceId: tracker.id,
      });

      setIndonesian();
      await nextTick();
      expect(rows(wrapper)[0]).toMatchObject({ label: 'Batas', value: 'IDR 1.000,25' });
      expect(rows(wrapper)[2]?.hint).toBe('IDR 25,04 per hari');
      expect(wrapper.get('button[aria-label="Bagikan"]').element).toBe(opener);
      expect(document.activeElement).toBe(opener);
      expect(router.currentRoute.value.query).toEqual({ tab: 'transactions' });
      expect(api.removeLimits).not.toHaveBeenCalled();
      expect(api.toggleArchive).not.toHaveBeenCalled();
    } finally {
      dispose();
    }
  });

  it('keeps unbounded read-only stats retry, transaction-date fallback and rules chip without write or members', async () => {
    api.loadTrackerById.mockResolvedValue({
      ...tracker,
      startDate: null,
      endDate: null,
      limitAmount: null,
      rulesEnabled: true,
      tags: [{ id: NONEXISTENT_ID, name: 'Synthetic rule', color: '#112233', icon: null }],
      share: {
        isOwner: false,
        owner: { id: 2, username: 'synthetic-owner', avatar: null },
        permission: SHARE_PERMISSIONS.read,
        policy: null,
        accessSource: ACCESS_SOURCES.share,
      },
    } satisfies TrackerModel);
    api.loadTrackerStats.mockRejectedValueOnce(new Error('Synthetic statistics failure'));
    const { wrapper, dispose } = await mountTracker();
    try {
      const retry = () => wrapper.findAll('button').find((button) => button.text() === 'Try again');
      await vi.waitFor(() => expect(retry()).toBeDefined());
      expect(rows(wrapper).map(({ label, value }) => [label, value])).toEqual([
        ['Income', '—'],
        ['Expenses', '—'],
        ['Net', '—'],
        ['Transactions', '—'],
      ]);
      expect(rows(wrapper).some(({ classes }) => classes?.includes('animate-pulse'))).toBe(false);
      expect(wrapper.get('#transaction-body').attributes('data-write')).toBe('false');
      expect(wrapper.find('button[aria-label="Share"]').exists()).toBe(false);

      await retry()?.trigger('click');
      await vi.waitFor(() => expect(rows(wrapper)[3]?.value).toBe('2'));
      expect(rows(wrapper)[1]?.value).toBe('IDR 1,100.25');
      expect(rows(wrapper)[3]?.hint).toBe('Jan 11 → Jan 12, 2026');
      expect(wrapper.text()).toContain('Jan 11 → Jan 12, 2026 · 2 transactions');
      expect(wrapper.text()).toContain('Synthetic rule');
      expect(wrapper.text()).toContain('@synthetic-owner');
      expect(api.loadTrackerStats).toHaveBeenCalledTimes(2);
      expect(api.loadTrackerStats).toHaveBeenNthCalledWith(2, { trackerId: tracker.id });
      expect(api.syncTrackerRules).toHaveBeenCalledExactlyOnceWith({ trackerId: tracker.id });
      expect(api.invalidate).not.toHaveBeenCalled();
      expect(api.listShareMembers).not.toHaveBeenCalled();
      expect(api.duplicate).not.toHaveBeenCalled();
    } finally {
      dispose();
    }
  });

  it.each([
    { kind: TRACKER_LIMIT_KINDS.incomeTarget, label: 'Above target by', tone: 'text-success-text' },
    { kind: TRACKER_LIMIT_KINDS.incomeCap, label: 'Over by', tone: 'text-app-expense-color' },
  ])('preserves positive income surplus semantics and no pace for $kind', async ({ kind, label, tone }) => {
    api.loadTrackerById.mockResolvedValue({ ...tracker, limitKind: kind });
    api.loadTrackerStats.mockResolvedValue({
      ...stats,
      summary: { ...stats.summary, actualIncome: 1160.25, actualExpense: 100, balance: 1060.25, utilizationRate: 106 },
    });
    const { wrapper, dispose } = await mountTracker();
    try {
      await vi.waitFor(() => expect(rows(wrapper)[2]?.label).toBe(label));
      expect(rows(wrapper)[1]).toMatchObject({ label: 'Earned', value: 'IDR 1,060.25', hint: '106%' });
      expect(rows(wrapper)[2]?.value).toBe('IDR 60');
      expect(rows(wrapper)[2]?.classes).toContain(tone);
      expect(rows(wrapper)[2]?.hint).toBeUndefined();
      expect(rows(wrapper)[4]?.classes).toContain('text-app-income-color');
    } finally {
      dispose();
    }
  });
});
