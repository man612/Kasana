// @vitest-environment jsdom
import { buildFirePlan, type FireWarning } from '@/composable/fire/build-fire-plan';
import { resolveFireSettings } from '@/composable/fire/resolve-fire-settings';
import commonMessages from '@/i18n/locales/chunks/en/common.json';
import analyticsMessages from '@/i18n/locales/chunks/en/pages/analytics.json';
import { ANALYTICS_HEADER_ACTIONS_ID } from '@/pages/analytics/utils';
import { mount } from '@vue/test-utils';
import { computed, defineComponent, h, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import FirePlanner from './index.vue';

const { patchAsync, track } = vi.hoisted(() => ({ patchAsync: vi.fn(), track: vi.fn() }));
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: track }));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error' },
  useNotificationCenter: () => ({
    addNotification: vi.fn(),
    removeNotification: vi.fn(),
    addSuccessNotification: vi.fn(),
    addErrorNotification: vi.fn(),
  }),
}));
vi.mock('@/stores/user', () => ({
  useUserStore: () => ({
    entitlements: null,
    isFeatureGated: () => false,
    featureTrialDaysLeft: () => null,
    startFeatureTrial: vi.fn(),
  }),
}));
vi.mock('@/pages/dashboard/composables/use-dashboard-layout', () => ({
  useDashboardLayout: () => ({ activeWidgets: ref([{ widgetId: 'synthetic-active' }]) }),
}));
vi.mock('@/components/widgets/widget-registry', () => ({
  FIRE_WIDGET_ID: 'synthetic-active',
  WIDGET_REGISTRY: {},
}));
vi.mock('@/composable/data-queries/user-settings', () => ({
  useUserSettings: () => ({
    data: ref({ fire: {} }),
    isLoading: ref(false),
    isError: ref(false),
    refetch: vi.fn(),
    patchAsync,
  }),
}));
vi.mock('@/composable/use-date-locale', () => ({ useDateLocale: () => ({ format: vi.fn() }) }));
vi.mock('@/composable/fire/use-fire-pace', () => ({
  useFirePace: () => ({
    pace: ref(null),
    anchor: ref(null),
    isLoading: ref(false),
    isError: ref(false),
    retry: vi.fn(),
  }),
}));

const settings = {
  ...resolveFireSettings({ fire: { annualSpendingOverride: 25_000 }, portfolioReturns: [] }),
  realAnnual: -0.126,
  returnPeriodDays: 730,
};
const fixture = buildFirePlan({
  settings,
  history: undefined,
  cashFlowPeriods: [],
  filteredCashFlowPeriods: [],
  ventureContributions: [],
  hasOwnedAccounts: true,
  isLoading: false,
  now: new Date(2026, 5, 20),
});
const defaultWarnings: FireWarning[] = [
  'contribution-clamped',
  'return-below-inflation',
  'portfolio-short-history',
  'portfolio-unavailable',
  'history-degraded',
];
const warnings = ref<FireWarning[]>([]);
vi.mock('@/composable/fire/use-fire-plan', () => ({
  useResolvedFireSettings: () => ({
    settings: ref(settings),
    isLoading: ref(false),
    isError: ref(false),
    refetch: vi.fn(),
  }),
  useFirePlan: () => ({
    plan: computed(() => ({ ...fixture, warnings: warnings.value })),
    isError: ref(false),
    refetch: vi.fn(),
  }),
}));

const hiddenKey = 'fire:hidden-callouts';
const cleanup: (() => void)[] = [];
beforeEach(() => {
  warnings.value = [...defaultWarnings];
  localStorage.removeItem(hiddenKey);
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) => Object.assign(new EventTarget(), { matches: false, media })),
  );
});
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  localStorage.removeItem(hiddenKey);
  vi.unstubAllGlobals();
  vi.clearAllMocks();
});

function render() {
  const actions = document.createElement('div');
  actions.id = ANALYTICS_HEADER_ACTIONS_ID;
  document.body.append(actions);
  const wrapper = mount(FirePlanner, {
    attachTo: document.body,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          messages: { 'en-US': { ...commonMessages, ...analyticsMessages } },
          missingWarn: false,
          fallbackWarn: false,
        }),
      ],
      stubs: {
        PlanRestricted: { template: '<section><slot /></section>' },
        FireHero: { template: '<div data-fire-test-view="hero" />' },
        FireProgress: { template: '<div data-fire-test-view="progress" />' },
        FireTypeChips: true,
        FireChart: true,
        FireMilestones: true,
        FireAssumptions: defineComponent({
          setup(_props, { expose }) {
            const input = ref<HTMLInputElement | null>(null);
            expose({
              focusField: ({ field }: { field: string }) => {
                if (field === 'contribution') input.value?.focus();
              },
            });
            return () => h('input', { ref: input, 'data-fire-test-field': 'contribution' });
          },
        }),
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
        RouterLink: { template: '<a><slot /></a>' },
      },
    },
  });

  let disposed = false;
  const dispose = () => {
    if (disposed) return;
    wrapper.unmount();
    actions.remove();
    disposed = true;
  };
  cleanup.push(dispose);

  const buttons = (text: string) =>
    wrapper.findAll<HTMLButtonElement>('button').filter((button) => button.text() === text);
  const hide = () => wrapper.findAll<HTMLButtonElement>('button[aria-label="Hide warning"]');
  return { wrapper, buttons, hide, dispose };
}

async function openAlert() {
  const get = () => document.body.querySelector<HTMLElement>('[role="alertdialog"][data-state="open"]');
  await vi.waitFor(() => expect(get()).not.toBeNull());
  const alert = get()!;
  expect(alert.textContent).toContain('Hide this warning?');
  expect(alert.textContent).toContain('It comes back the next time you open the planner.');
  return alert;
}

function alertButton(alert: HTMLElement, label: string) {
  const button = Array.from(alert.querySelectorAll('button')).find(
    (candidate) => candidate.textContent?.trim() === label,
  );
  expect(button).toBeDefined();
  return button!;
}

const clampedCopy = 'You spent more than you earned';
const goneCopy = 'The portfolio this plan used is gone';
const degradedCopy = 'Some holdings are valued at cost';
async function expectAlertClosed() {
  await vi.waitFor(() => expect(document.body.querySelector('[role="alertdialog"][data-state="open"]')).toBeNull());
}

it('keeps warning order, signed interpolations and contribution focus without writing settings', async () => {
  const f = render();
  const text = f.wrapper.text();
  const ordered = [clampedCopy, '(-12.6% real)', 'only 2 years', goneCopy, degradedCopy];
  const positions = ordered.map((content) => text.indexOf(content));
  expect(positions.every((position) => position >= 0)).toBe(true);
  expect(positions).toEqual([...positions].sort((a, b) => a - b));
  expect(f.wrapper.get('[data-fire-test-view="hero"]').element.nextElementSibling?.textContent).toContain(clampedCopy);
  expect(f.wrapper.get('[data-fire-test-view="progress"]').element.previousElementSibling?.textContent).toContain(
    degradedCopy,
  );
  const hero = f.wrapper.get('[data-fire-test-view="hero"]').element;
  const siblings = [...hero.parentElement!.children];
  const warningCards = siblings.slice(
    siblings.indexOf(hero) + 1,
    siblings.indexOf(f.wrapper.get('[data-fire-test-view="progress"]').element),
  );
  expect(warningCards).toHaveLength(5);
  expect(warningCards.map((card) => card.classList.contains('text-warning-text'))).toEqual([
    true,
    true,
    true,
    false,
    false,
  ]);
  expect(warningCards.map((card) => card.classList.contains('text-muted-foreground'))).toEqual([
    false,
    false,
    false,
    true,
    true,
  ]);
  expect(f.hide()).toHaveLength(2);

  const focus = f.buttons('Enter a contribution');
  expect(focus).toHaveLength(1);
  await focus[0]!.trigger('click');
  await vi.waitFor(() =>
    expect(document.activeElement).toBe(f.wrapper.get('[data-fire-test-field="contribution"]').element),
  );
  expect(f.buttons('Adjust assumptions')[0]?.attributes('aria-expanded')).toBe('true');
  expect(patchAsync).not.toHaveBeenCalled();

  warnings.value = [];
  await vi.waitFor(() => expect(f.hide()).toHaveLength(0));
  expect(f.wrapper.text()).not.toContain(clampedCopy);
  expect(f.wrapper.get('[data-fire-test-view="hero"]').element.nextElementSibling).toBe(
    f.wrapper.get('[data-fire-test-view="progress"]').element,
  );
});

it('keeps dismissible warnings session-only unless the user remembers the history warning', async () => {
  const f = render();
  await f.hide()[0]!.trigger('click');
  const transientAlert = await openAlert();
  expect(transientAlert.querySelector('[role=checkbox]')).toBeNull();
  const cancel = alertButton(transientAlert, 'Cancel');
  await vi.waitFor(() => expect(document.activeElement).toBe(cancel));
  cancel.click();
  await expectAlertClosed();
  expect(f.wrapper.text()).toContain(goneCopy);
  expect(f.wrapper.text()).toContain(degradedCopy);
  await f.hide()[0]!.trigger('click');
  alertButton(await openAlert(), 'Hide').click();
  await expectAlertClosed();
  expect(f.wrapper.text()).not.toContain(goneCopy);
  expect(f.wrapper.text()).toContain(degradedCopy);

  await f.hide()[0]!.trigger('click');
  const remember = await openAlert();
  const rememberOption = remember.querySelector<HTMLButtonElement>('[role=checkbox]');
  expect(rememberOption?.getAttribute('aria-checked')).toBe('false');
  rememberOption!.click();
  await vi.waitFor(() => expect(rememberOption?.getAttribute('aria-checked')).toBe('true'));
  alertButton(remember, 'Cancel').click();
  await expectAlertClosed();
  expect(f.wrapper.text()).toContain(degradedCopy);
  expect(JSON.parse(localStorage.getItem(hiddenKey) ?? '[]')).toEqual([]);

  await f.hide()[0]!.trigger('click');
  const repeat = await openAlert();
  const repeatOption = repeat.querySelector<HTMLButtonElement>('[role=checkbox]');
  expect(repeatOption?.getAttribute('aria-checked')).toBe('false');
  repeatOption!.click();
  await vi.waitFor(() => expect(repeatOption?.getAttribute('aria-checked')).toBe('true'));
  alertButton(repeat, 'Hide').click();
  await expectAlertClosed();
  expect(f.wrapper.text()).not.toContain(degradedCopy);
  expect(JSON.parse(localStorage.getItem(hiddenKey) ?? '[]')).toEqual(['history-degraded']);
  f.dispose();
  const fresh = render();
  expect(fresh.wrapper.text()).toContain(goneCopy);
  expect(fresh.wrapper.text()).not.toContain(degradedCopy);
  expect(patchAsync).not.toHaveBeenCalled();
});
