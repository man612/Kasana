// @vitest-environment jsdom
import type { DashboardWidgetConfig } from '@/api/user-settings';
import { buildFirePlan, type FirePlan } from '@/composable/fire/build-fire-plan';
import type { FirePace } from '@/composable/fire/fire-pace';
import { resolveFireSettings } from '@/composable/fire/resolve-fire-settings';
import { ROUTES_NAMES } from '@/routes/constants';
import { FEATURES } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { format } from 'date-fns';
import { afterEach, expect, it, vi } from 'vitest';
import { nextTick, ref, toValue, type MaybeRefOrGetter } from 'vue';
import { createI18n } from 'vue-i18n';

import FireProgressWidget from './index.vue';

const now = new Date(2026, 10, 15, 12);
const eta = new Date(2030, 1, 15, 12);
const settings = ref(
  resolveFireSettings({ fire: { withdrawalRatePct: 4.2, targetType: 'regular' }, portfolioReturns: [] }),
);
const plan = ref<FirePlan>();
const pace = ref<FirePace | null>(null);
const paceLoading = ref(false);
const settingsLoading = ref(false);
const settingsError = ref(false);
const returnsError = ref(false);
const planError = ref(false);
const isGated = ref(false);
const refetchSettings = vi.fn();
const refetchReturns = vi.fn();
const refetchPlan = vi.fn();
const historyInput = vi.fn();
const paceInput = vi.fn();
const returnsInput = vi.fn();
const feature = vi.fn(() => isGated.value);

vi.mock('@/stores/user', () => ({
  useUserStore: () => ({ isFeatureGated: feature }),
}));
vi.mock('@/composable/data-queries/user-settings', () => ({
  useUserSettings: () => ({
    data: ref({ fire: { withdrawalRatePct: 4.2 }, fireHistory: [] }),
    isLoading: settingsLoading,
    isError: settingsError,
    refetch: refetchSettings,
  }),
}));
vi.mock('@/composable/fire/use-fire-plan', () => ({
  useResolvedFireSettings: (input: unknown) => {
    returnsInput(input);
    return { settings, isLoading: ref(false), isError: returnsError, refetch: refetchReturns };
  },
  useFirePlan: (input: unknown) => {
    historyInput(input);
    return { plan, isError: planError, refetch: refetchPlan };
  },
}));
vi.mock('@/composable/fire/use-fire-pace', () => ({
  useFirePace: (input: unknown) => {
    paceInput(input);
    return { pace, isLoading: paceLoading };
  },
}));
vi.mock('@/composable/use-date-locale', () => ({ useDateLocale: () => ({ format }) }));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatWholeBaseCurrency: (amount: number) => `full-${amount}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `compact-${amount}`,
  }),
}));

function ready(): FirePlan {
  const model = buildFirePlan({
    settings: settings.value,
    history: undefined,
    cashFlowPeriods: [],
    filteredCashFlowPeriods: [],
    ventureContributions: [],
    hasOwnedAccounts: false,
    isLoading: false,
    now,
  });
  return {
    ...model,
    status: 'ready',
    progress: 0.519,
    inputs: { ...model.inputs, balance: 519 },
    target: 1000,
    eta: { months: 39, date: eta, ageAtDate: 42.9 },
    milestones: [
      { pct: 25, reached: true, hitMonth: 0, date: null, amount: 250 },
      { pct: 50, reached: true, hitMonth: 0, date: now, amount: 500 },
      { pct: 75, reached: false, hitMonth: 14, date: new Date(2028, 0, 15, 12), amount: 750 },
      { pct: 100, reached: false, hitMonth: 39, date: eta, amount: 1000 },
    ],
    nextMilestone: { pct: 75, reached: false, hitMonth: 14, date: new Date(2028, 0, 15, 12), amount: 750 },
    warnings: ['history-degraded', 'custom-missing', 'portfolio-unavailable'],
    chart: {
      history: [{ date: now, value: 519 }],
      projection: [{ date: eta, value: 1000 }],
      targetLine: 1000,
      milestoneMonths: [],
      rangeHigh: null,
      rangeLow: null,
      fireMonth: 39,
    },
  };
}

const i18n = () =>
  createI18n({
    legacy: false,
    locale: 'en',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      en: {
        common: {
          actions: { retry: 'Retry' },
          loading: 'Loading pace',
          duration: { years: '{n} years', months: '{n} months' },
          fire: {
            targets: { regular: 'Standard FIRE', lean: 'Lean FIRE' },
            pace: { ahead: '{duration} ahead' },
          },
        },
        analytics: {
          fire: { callouts: { customMissing: 'Synthetic custom warning', portfolioUnavailable: 'Portfolio fallback' } },
        },
        widgets: {
          fireProgress: {
            title: 'FIRE trial',
            openPlan: 'Open FIRE plan',
            reached: 'Reached',
            reachedType: '{type} reached',
            timeTo: 'Time to {type}',
            ringLabelFor: '{pct}% of {type}, {duration}',
            ringLabelReachedFor: '{type} complete',
            ringLabelUnreachableFor: '{pct}% of {type}, unavailable',
            unitYears: '{n} years',
            unitMonths: '{n} months',
            atAge: 'age {age}',
            paceVs: 'Compared with {month}',
            milestonesReached: '{n} of {total} milestones',
            milestoneIn: '{pct}% in {duration}',
            balanceOfTarget: '{balance} of {target}',
            atRate: 'rate {rate}',
            typeNumber: '{type} total',
            supports: 'Supports {amount}',
            pctOfSpending: '{pct}% of spending',
            unreachable: 'Not reachable',
            needs: 'Needs {amount} for {duration}',
            loadFailed: 'Load failed',
            setup: { title: 'Setup FIRE', action: 'Configure' },
            locked: { title: 'FIRE locked', action: 'Learn more' },
            chart: { today: 'Today', typeTarget: '{type} target {amount}' },
          },
        },
      },
    },
  });

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  settings.value = resolveFireSettings({
    fire: { withdrawalRatePct: 4.2, targetType: 'regular' },
    portfolioReturns: [],
  });
  for (const flag of [paceLoading, settingsLoading, settingsError, returnsError, planError, isGated])
    flag.value = false;
  pace.value = null;
  vi.clearAllMocks();
});

function setup({ style = 'ring', cols = 1 } = {}) {
  plan.value = ready();
  const config = ref<DashboardWidgetConfig>({ widgetId: 'fire-progress', colSpan: cols, config: { style } });
  const view = mount(FireProgressWidget, {
    attachTo: document.body,
    global: {
      provide: { 'dashboard-widget-config': config },
      plugins: [i18n()],
      stubs: {
        RouterLink: {
          props: ['to'],
          template: '<a href="/fire-fixture" :data-route="to.name"><slot/></a>',
        },
        DesktopOnlyTooltip: { template: '<span><slot/></span>' },
        FirePath: {
          props: ['chart', 'targetLabel'],
          template: '<div data-path :data-target="targetLabel" :data-history="chart.history.length"/>',
        },
      },
    },
  });
  cleanup.push(() => view.unmount());
  return { view, config };
}

it('keeps the ring accessible and both milestone arrangements in the wide layout', () => {
  const { view } = setup({ cols: 2 });
  const ring = view.get('[role="img"][aria-label*="51%"]');
  expect(ring.attributes('aria-label')).toBe('51% of Standard FIRE, 3 years 3 months');
  expect(ring.get('svg').attributes('aria-hidden')).toBe('true');
  expect(view.text()).toContain('age 42');
  expect(view.find('[aria-label="Synthetic custom warning"]').exists()).toBe(true);
  expect(view.find('[aria-label="Portfolio fallback"]').exists()).toBe(false);
  expect(view.text()).toContain('compact-519 of compact-1000');
  const series = view.findAll('ol[aria-label="2 of 4 milestones"]');
  expect(series).toHaveLength(2);
  expect(series[0]!.element.tagName).toBe('OL');
  expect(series[0]!.element.parentElement!.classList.contains('@3xl:hidden')).toBe(true);
  expect(series[1]!.classes()).toContain('@3xl:block');
  expect(series[0]!.findAll('li').map((node) => node.text())).toEqual([
    'Today51%',
    '25%Reached',
    '50%Nov 2026',
    '75%Jan 2028',
    'Standard FIREFeb 2030',
  ]);
  expect(series[1]!.text()).toContain('75% in 1 years 2 months');
  expect(
    series[1]!
      .findAll('span[aria-hidden=true]')
      .map((span) => span.attributes('style'))
      .filter(Boolean),
  ).toEqual([1, 1, 0.04, 0].map((fill) => `height: calc(${fill} * (100% - 0.875rem));`));
});

it('keeps widest numbers widget history, route/link and labeled timeline in the correct containers', async () => {
  const { view, config } = setup({ style: 'numbers' });
  const request = historyInput.mock.calls[0]![0] as {
    includeHistory: MaybeRefOrGetter<boolean>;
    enabled: MaybeRefOrGetter<boolean>;
  };
  expect(toValue(request.includeHistory)).toBe(false);
  expect(view.find('[data-path]').exists()).toBe(false);
  expect(view.find('ol[aria-label="2 of 4 milestones"]').exists()).toBe(true);
  expect(view.find('[role="img"][aria-label*="51%"]').exists()).toBe(false);
  config.value.colSpan = 2;
  await nextTick();
  expect(toValue(request.includeHistory)).toBe(true);
  const chart = view.get('[data-path]');
  expect(chart.attributes('data-target')).toBe('Standard FIRE target compact-1000');
  expect(chart.attributes('data-history')).toBe('1');
  expect(chart.element.closest('a')?.getAttribute('data-route')).toBe(ROUTES_NAMES.analyticsFire);
  const timeline = view.get('ol[aria-label="2 of 4 milestones"]');
  expect(timeline.element.closest('.\\@2xl\\:hidden')).not.toBeNull();
  settings.value = { ...settings.value, targetType: 'lean' };
  await nextTick();
  expect(timeline.text()).toContain('Lean FIRE');
  expect(chart.attributes('data-target')).toBe('Lean FIRE target compact-1000');
});

it('preserves display cap, reached and unreachable labels, and pace loading/formatting', async () => {
  const { view } = setup();
  paceLoading.value = true;
  await nextTick();
  expect(view.find('[role=status][aria-label="Loading pace"]').exists()).toBe(true);
  paceLoading.value = false;
  pace.value = {
    verdict: 'ahead',
    anchor: { month: '2025-11', date: new Date(2025, 10, 15, 12), isRolling: true },
    shiftMonths: -2,
    toleranceMonths: 1,
    anchorEta: null,
    currentEta: eta,
    expectedBalance: 500,
    balance: 519,
    spending: { then: null, now: null },
    contribution: { then: 0, now: 0 },
    forecast: [],
    usesRecordedSettings: true,
  };
  await nextTick();
  expect(view.text()).toContain('2 months ahead');
  expect(view.text()).toContain('Compared with Nov 2025');
  plan.value = { ...ready(), status: 'unreachable', eta: null, unreachable: { requiredMonthlyContribution: 505 } };
  await nextTick();
  expect(view.find('[aria-label="51% of Standard FIRE, unavailable"]').exists()).toBe(true);
  expect(view.text()).toContain('Needs full-505 for 20 years');
  plan.value = {
    ...ready(),
    status: 'reached',
    progress: 1.2,
    eta: null,
    reached: { monthlyIncome: 77, pctOfSpending: 100.4 },
  };
  await nextTick();
  const reached = view.get('[aria-label="Standard FIRE complete"]');
  expect(reached.get('svg').findAll('circle')).toHaveLength(8);
  expect(view.text()).toContain('Supports full-77');
  expect(view.text()).toContain('100% of spending');
});

it('preserves feature gate short-circuit and settings retry order before showing setup state', async () => {
  const { view } = setup();
  returnsError.value = true;
  settingsError.value = true;
  await nextTick();
  expect(view.text()).toContain('Load failed');
  await view.get('button').trigger('click');
  expect(refetchPlan).toHaveBeenCalledTimes(1);
  expect(refetchReturns).toHaveBeenCalledTimes(1);
  expect(refetchSettings).toHaveBeenCalledTimes(1);
  expect(refetchPlan.mock.invocationCallOrder[0]).toBeLessThan(refetchReturns.mock.invocationCallOrder[0]!);
  expect(refetchReturns.mock.invocationCallOrder[0]).toBeLessThan(refetchSettings.mock.invocationCallOrder[0]!);
  settingsLoading.value = true;
  await nextTick();
  expect(view.find('[aria-busy=true]').exists()).toBe(true);
  isGated.value = true;
  await nextTick();
  expect(feature).toHaveBeenCalledWith(FEATURES.fire_planner);
  for (const dispatch of [historyInput, returnsInput, paceInput]) {
    const input = dispatch.mock.calls[0]![0] as { enabled: MaybeRefOrGetter<boolean> };
    expect(toValue(input.enabled)).toBe(false);
  }
  expect(view.text()).toContain('FIRE locked');
  expect(view.find('[aria-busy=true]').exists()).toBe(false);
  expect(view.find('[aria-label="Open FIRE plan"]').exists()).toBe(false);

  isGated.value = false;
  settingsLoading.value = false;
  settingsError.value = false;
  returnsError.value = false;
  plan.value = { ...ready(), status: 'needs-spending', target: null };
  await nextTick();
  expect(view.text()).toContain('Setup FIRE');
  expect(view.find('ol').exists()).toBe(false);
});

it('preserves the loading branch grid, decoration and link/focus behavior across numbers/ring and width changes', async () => {
  const { view, config } = setup({ style: 'numbers', cols: 1 });
  const loading = () => view.get('[aria-busy="true"]');

  settingsLoading.value = true;
  await nextTick();
  expect(view.findAll('[aria-busy="true"]')).toHaveLength(1);
  expect(loading().classes()).toEqual(['flex', 'h-full', 'animate-pulse', 'flex-col', 'justify-center', 'gap-4']);
  expect(loading().element.children).toHaveLength(1);
  expect(loading().get('.size-2\\.5').element.parentElement?.parentElement?.children).toHaveLength(5);
  expect(loading().find('.h-30').exists()).toBe(false);
  expect(view.findAll('a')).toHaveLength(0);

  config.value.colSpan = 2;
  await nextTick();
  expect(loading().classes()).toContain('@2xl:grid');
  expect(loading().element.children).toHaveLength(2);
  expect(loading().get('.h-30').classes()).toContain('@2xl:self-stretch');
  expect(loading().get('.\\@2xl\\:hidden').element.parentElement?.children).toHaveLength(3);
  expect(loading().get('.\\@2xl\\:flex').element.children).toHaveLength(3);

  config.value.config = { style: 'ring' };
  await nextTick();
  expect(loading().classes()).toContain('@3xl:grid');
  expect(loading().classes()).not.toContain('@2xl:grid');
  expect(loading().element.children).toHaveLength(3);
  expect(loading().get('.size-26').classes()).toContain('@3xl:size-44');
  expect(loading().get('.\\@sm\\:hidden').element.children).toHaveLength(3);
  expect(loading().get('.\\@3xl\\:hidden').element.children).toHaveLength(5);
  expect(loading().get('.\\@3xl\\:flex').element.children).toHaveLength(5);
  expect(view.findAll('a')).toHaveLength(0);

  config.value.colSpan = 1;
  await nextTick();
  expect(loading().classes()).not.toContain('@3xl:grid');
  expect(loading().element.children).toHaveLength(2);
  expect(loading().find('.\\@3xl\\:hidden').exists()).toBe(false);

  settingsLoading.value = false;
  await nextTick();
  expect(view.find('[aria-busy="true"]').exists()).toBe(false);
  const planLink = view.get<HTMLAnchorElement>('a[aria-label="Open FIRE plan"]');
  expect(planLink.attributes('data-route')).toBe(ROUTES_NAMES.analyticsFire);
  planLink.element.focus();
  expect(document.activeElement).toBe(planLink.element);
  expect(refetchSettings).not.toHaveBeenCalled();
  expect(refetchReturns).not.toHaveBeenCalled();
  expect(refetchPlan).not.toHaveBeenCalled();
});
