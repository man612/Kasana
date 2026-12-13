import { type CombinedBalanceHistoryEntity, getCombinedBalanceHistory } from '@/api/stats';
import type { DashboardWidgetConfig } from '@/api/user-settings';
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import { ROUTES_NAMES } from '@/routes/constants';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { type DOMWrapper, mount } from '@vue/test-utils';
import { endOfMonth } from 'date-fns';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import NetWorthWidget from './index.vue';

vi.mock('@/api/stats', () => ({ getCombinedBalanceHistory: vi.fn() }));
vi.mock('pinia', async (importOriginal) => ({
  ...(await importOriginal<typeof import('pinia')>()),
  storeToRefs: (store: Record<string, unknown>) => store,
}));
vi.mock('@/stores/root', async () => {
  const { ref: value } = await import('vue');
  return { useRootStore: () => ({ isAppInitialized: value(true) }) };
});
vi.mock('@/composable/data-queries/user-settings', async () => {
  const { ref: value } = await import('vue');
  return { useUserSettings: () => ({ data: value({ payday: 1 }), isPending: value(false) }) };
});
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `IDR ${amount}`,
  }),
}));
vi.mock('@/composable/use-animated-number', () => ({
  useAnimatedNumber: ({ value }: { value: unknown }) => ({ displayValue: value }),
}));

const point = (date: string, assets: number, loans: number): CombinedBalanceHistoryEntity => ({
  date,
  accountsBalance: assets,
  portfoliosBalance: 0,
  venturesBalance: 0,
  vehiclesBalance: 0,
  loansBalance: loans,
  totalBalance: assets + loans,
});
// Out of order on purpose: query helper owns stable date sorting, not the chart.
const series = [
  point('2026-06-11', 161, -41),
  point('2026-02-13', 100, -30),
  point('2026-05-19', 120, -20),
  point('2026-04-20', 190, -40),
];
const month = (index: number) => {
  const from = new Date(2026, index, 1);
  return { from, to: endOfMonth(from) };
};

beforeEach(() => {
  vi.mocked(getCombinedBalanceHistory).mockReset().mockResolvedValue(series);
});

function render() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const widget = ref<DashboardWidgetConfig>({ widgetId: 'net-worth', colSpan: 1, config: { includeLoans: true } });
  const save = vi.fn();
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': dashboardMessages },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(NetWorthWidget, {
    attachTo: document.body,
    props: { selectedPeriod: month(5) },
    global: {
      plugins: [i18n, [VueQueryPlugin, { queryClient: client }]],
      provide: { 'dashboard-widget-config': widget, 'dashboard-save-widget-config': save },
      stubs: {
        HintIcon: true,
        NetWorthSettingsPopover: true,
        RouterLink: { props: ['to'], template: '<a :data-route="to.name" href="/synthetic-history"><slot /></a>' },
      },
    },
  });
  const bars = (): DOMWrapper<HTMLElement>[] => wrapper.get('.h-25').findAll<HTMLElement>('.min-h-1');
  const triggers = (): DOMWrapper<HTMLElement>[] =>
    wrapper.get('.h-25').findAll<HTMLElement>('[aria-haspopup="dialog"]');
  return {
    wrapper,
    save,
    bars,
    triggers,
    async excludeLoans() {
      widget.value = { ...widget.value, config: { includeLoans: false } };
      await nextTick();
    },
    cleanup() {
      wrapper.unmount();
      client.clear();
    },
  };
}

describe('dashboard Net Worth trend presentation', () => {
  it('keeps missing separate from zero and updates the live calendar tooltip from cached data when inclusion changes', async () => {
    const previous = Object.getOwnPropertyDescriptor(window, 'matchMedia');
    Object.defineProperty(window, 'matchMedia', {
      configurable: true,
      value: (media: string) =>
        Object.assign(new EventTarget(), {
          matches: media === '(pointer: coarse)',
          media,
          onchange: null,
          addListener: () => {},
          removeListener: () => {},
        }),
    });
    const f = render();
    try {
      await vi.waitFor(() => expect(f.wrapper.text()).toContain('+IDR 20'));
      expect(getCombinedBalanceHistory).toHaveBeenCalledExactlyOnceWith({
        from: new Date(2025, 11, 31),
        to: month(5).to,
      });
      expect(f.wrapper.get('.h-25').text()).toBe('JanFebMarAprMayJun');
      expect(f.bars().map(({ element }) => element.style.height)).toEqual(['4%', '4%', '4%', '100%', '62.5%', '25%']);
      expect(f.bars()[0]?.classes()).toContain('bg-muted');
      expect(f.bars()[1]?.classes()).toContain('bg-app-income-color/90');
      expect(f.bars()[4]?.classes()).toContain('bg-app-expense-color/90');
      const history = f.wrapper.get<HTMLAnchorElement>(`a[data-route="${ROUTES_NAMES.analyticsNetWorthHistory}"]`);
      expect(history.attributes('aria-label')).toBe('View history');

      const [first, zero, , , negative, last] = f.triggers();
      const popup = () => document.querySelector<HTMLElement>('[data-state="open"][role="dialog"]');
      const dismiss = async (trigger: DOMWrapper<HTMLElement>) => {
        popup()?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
        await vi.waitFor(() => expect(trigger.attributes('data-state')).toBe('closed'));
      };
      await first!.trigger('click');
      await vi.waitFor(() => expect(popup()?.textContent).toContain('No data for this period'));
      expect(popup()?.textContent).not.toContain('IDR 0');
      await dismiss(first!);

      await zero!.trigger('click');
      await vi.waitFor(() => expect(popup()?.textContent).toContain('IDR 0'));
      expect(popup()?.textContent).toContain('IDR 70');
      await dismiss(zero!);

      await negative!.trigger('click');
      await vi.waitFor(() => expect(popup()?.textContent).toContain('IDR -50'));
      await dismiss(negative!);

      await last!.trigger('click');
      await vi.waitFor(() => expect(popup()?.textContent).toContain('+IDR 20'));
      expect(popup()?.textContent).toContain('IDR 120');
      await f.excludeLoans();
      expect(f.triggers().at(-1)?.element).toBe(last!.element);
      expect(last!.attributes('data-state')).toBe('open');
      expect(popup()?.textContent).toContain('+IDR 41');
      expect(popup()?.textContent).toContain('IDR 161');
      expect(f.wrapper.get('[data-testid="nw-excluded-badge"]').text()).toBe('1');
      expect(getCombinedBalanceHistory).toHaveBeenCalledTimes(1);
      expect(f.save).not.toHaveBeenCalled();
      await dismiss(last!);

      history.element.focus();
      await f.wrapper.setProps({ selectedPeriod: month(6) });
      await vi.waitFor(() => expect(getCombinedBalanceHistory).toHaveBeenCalledTimes(2));
      expect(getCombinedBalanceHistory).toHaveBeenLastCalledWith({ from: new Date(2026, 0, 31), to: month(6).to });
      expect(document.activeElement).toBe(history.element);
      expect(f.wrapper.get('.h-25').text()).toBe('FebMarAprMayJunJul');
    } finally {
      f.cleanup();
      if (previous) Object.defineProperty(window, 'matchMedia', previous);
      else Reflect.deleteProperty(window, 'matchMedia');
    }
  });
});
