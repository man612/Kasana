// @vitest-environment jsdom
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import type { BudgetPlanPeriod, BudgetPlanPeriodView } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import BudgetWidget from './budget-widget.vue';

const api = vi.hoisted(() => ({
  loadBudgetPlans: vi.fn(),
  loadBudgetPlanPeriods: vi.fn(),
  loadBudgetPlanPeriodView: vi.fn(),
  save: vi.fn(),
}));
vi.mock('@/api/budget-plans', () => api);
vi.mock('@/stores/root', async () => {
  const { reactive, ref: makeRef } = await import('vue');
  return { useRootStore: () => reactive({ isAppInitialized: makeRef(true) }) };
});
vi.mock('@/pages/budget/composables/use-grid-display-options', async () => {
  const { ref: makeRef } = await import('vue');
  return { useGridDisplayOptions: () => ({ rowBars: makeRef('none') }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `Rp ${amount}`,
    formatShortBaseCurrency: ({ amount }: { amount: number }) => `Rp ${amount}`,
  }),
}));

const observers: FixtureIntersectionObserver[] = [];
class FixtureIntersectionObserver implements IntersectionObserver {
  readonly root: Element | Document | null;
  readonly rootMargin = '0px';
  readonly scrollMargin = '0px';
  readonly thresholds = [0];
  target: Element | undefined;
  readonly disconnect = vi.fn();

  constructor(
    private readonly callback: IntersectionObserverCallback,
    options?: IntersectionObserverInit,
  ) {
    this.root = options?.root ?? null;
    observers.push(this);
  }

  observe(target: Element) {
    this.target = target;
  }
  unobserve() {
    this.target = undefined;
  }
  takeRecords(): IntersectionObserverEntry[] {
    return [];
  }
  emit(isIntersecting: boolean) {
    const target = this.target;
    if (!target) throw new Error('The widget did not register an observed element');
    this.callback(
      [
        {
          target,
          isIntersecting,
          intersectionRatio: isIntersecting ? 1 : 0,
          time: 1,
          rootBounds: this.root instanceof Element ? this.root.getBoundingClientRect() : null,
          intersectionRect: new DOMRect(),
          boundingClientRect: target.getBoundingClientRect(),
        },
      ],
      this,
    );
  }
}

const period: BudgetPlanPeriod = { id: 'current', startDate: '2026-09-01', endDate: '2026-10-01', isCurrent: true };
const view: BudgetPlanPeriodView = {
  period,
  header: { totalAssigned: 1000, totalActivity: -500, totalAvailable: -40, totalCarriedIn: 0 },
  lines: [],
  groups: [],
  pool: null,
  unbudgeted: [],
  goals: null,
  coverage: null,
};

function mountBudget() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = mount(BudgetWidget, {
    attachTo: document.body,
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({ legacy: false, locale: 'en-US', messages: { 'en-US': dashboardMessages }, missingWarn: false }),
      ],
      provide: {
        'dashboard-widget-config': ref({ widgetId: 'budget', config: {} }),
        'dashboard-save-widget-config': api.save,
      },
      stubs: {
        DesktopOnlyTooltip: { template: '<slot />' },
        RouterLink: { template: '<a><slot /></a>' },
      },
    },
  });
  return {
    wrapper,
    dispose() {
      wrapper.unmount();
      client.clear();
    },
  };
}

beforeEach(() => {
  observers.length = 0;
  vi.stubGlobal('IntersectionObserver', FixtureIntersectionObserver);
  vi.setSystemTime(new Date(2026, 8, 27, 12));
  Object.values(api).forEach((call) => call.mockReset());
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
});

describe('Budget widget native headline ownership', () => {
  it('waits for the active plan and current period, then toggles its compact headline from the actual scroll viewport', async () => {
    const delayed = Promise.withResolvers<BudgetPlanPeriodView>();
    api.loadBudgetPlans.mockResolvedValue([
      { id: 'inactive', deletedAt: '2026-06-01' },
      { id: 'active', deletedAt: null },
    ]);
    api.loadBudgetPlanPeriods.mockResolvedValue([{ ...period, id: 'older', isCurrent: false }, period]);
    api.loadBudgetPlanPeriodView.mockReturnValue(delayed.promise);
    const w = mountBudget();
    let observedViewport: FixtureIntersectionObserver | undefined;
    try {
      await vi.waitFor(() =>
        expect(api.loadBudgetPlanPeriodView).toHaveBeenCalledExactlyOnceWith({ planId: 'active', periodId: 'current' }),
      );
      expect(api.loadBudgetPlanPeriods).toHaveBeenCalledExactlyOnceWith({ planId: 'active' });
      expect(w.wrapper.find('.animate-pulse[aria-hidden="true"]').exists()).toBe(true);
      expect(w.wrapper.find('[data-reka-scroll-area-viewport]').exists()).toBe(false);

      delayed.resolve(view);
      const mainRing = () => w.wrapper.get('div[role="img"]');
      await vi.waitFor(() => expect(mainRing().attributes('aria-label')).toBe('100% of the budget is spent'));
      const viewport = w.wrapper.get('[data-reka-scroll-area-viewport]').element;
      const headline = mainRing().element.parentElement!;
      const observer = observers.find((value) => value.target === headline && value.root === viewport);
      expect(observer).toBeDefined();
      observedViewport = observer;
      const compact = w.wrapper.findAll('span[aria-hidden]').find((node) => node.text() === 'Rp 40 over')!;
      expect(compact.attributes('aria-hidden')).toBe('true');
      expect(compact.classes()).toContain('opacity-0');
      expect(compact.get('svg').attributes('aria-hidden')).toBe('true');
      expect(compact.findAll('circle').map((circle) => circle.attributes('stroke-width'))).toEqual(['6', '6']);
      expect(
        mainRing()
          .findAll('circle')
          .map((circle) => circle.attributes('stroke-width')),
      ).toEqual(['3', '3']);
      expect(mainRing().get('circle[stroke-dasharray]').attributes('stroke-dasharray')).toBe('100 100');
      expect(mainRing().get('circle[stroke-dasharray]').classes()).toContain('stroke-app-expense-color');
      expect(w.wrapper.text()).toContain('over the Rp 460 budget');
      expect(w.wrapper.text()).toContain('Sep 2026 · 3 days left');

      observer!.emit(false);
      await nextTick();
      expect(compact.attributes('aria-hidden')).toBe('false');
      expect(compact.classes()).toContain('opacity-100');
      observer!.emit(true);
      await nextTick();
      expect(compact.attributes('aria-hidden')).toBe('true');
      expect(mainRing().element.parentElement).toBe(headline);
      expect(w.wrapper.get('[data-reka-scroll-area-viewport]').element).toBe(viewport);
      expect(api.loadBudgetPlans).toHaveBeenCalledTimes(1);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      w.dispose();
    }
    expect(observedViewport?.disconnect).toHaveBeenCalledTimes(1);
  });

  it('does not open period or view queries or produce a headline when every plan is deleted', async () => {
    api.loadBudgetPlans.mockResolvedValue([{ id: 'inactive', deletedAt: '2026-06-01' }]);
    const w = mountBudget();
    try {
      await vi.waitFor(() => expect(w.wrapper.text()).toContain('No budget yet'));
      expect(w.wrapper.find('a').exists()).toBe(true);
      expect(w.wrapper.text()).toContain('Set up a budget');
      expect(w.wrapper.find('[data-reka-scroll-area-viewport]').exists()).toBe(false);
      expect(w.wrapper.find('[role="img"]').exists()).toBe(false);
      expect(api.loadBudgetPlanPeriods).not.toHaveBeenCalled();
      expect(api.loadBudgetPlanPeriodView).not.toHaveBeenCalled();
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      w.dispose();
    }
  });

  it('refetches the plan list and failed view, not a successful period query, when the user retries', async () => {
    api.loadBudgetPlans.mockResolvedValue([{ id: 'active', deletedAt: null }]);
    api.loadBudgetPlanPeriods.mockResolvedValue([period]);
    api.loadBudgetPlanPeriodView.mockRejectedValueOnce(new Error('Synthetic unavailable')).mockResolvedValue(view);
    const w = mountBudget();
    try {
      const retry = () => w.wrapper.findAll('button').find((button) => button.text() === 'common.actions.retry');
      await vi.waitFor(() => expect(retry()).toBeDefined());
      expect(w.wrapper.find('[data-reka-scroll-area-viewport]').exists()).toBe(false);
      await retry()!.trigger('click');
      await vi.waitFor(() =>
        expect(w.wrapper.get('div[role="img"]').attributes('aria-label')).toBe('100% of the budget is spent'),
      );
      expect(api.loadBudgetPlans).toHaveBeenCalledTimes(2);
      expect(api.loadBudgetPlanPeriods).toHaveBeenCalledExactlyOnceWith({ planId: 'active' });
      expect(api.loadBudgetPlanPeriodView.mock.calls).toEqual([
        [{ planId: 'active', periodId: 'current' }],
        [{ planId: 'active', periodId: 'current' }],
      ]);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      w.dispose();
    }
  });
});
