import type { DashboardWidgetConfig } from '@/api/user-settings';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import commonMessages from '@/i18n/locales/chunks/en/common.json';
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import { ACCOUNT_CATEGORIES, ACCOUNT_STATUSES, SORT_DIRECTIONS, TRANSACTION_TYPES } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { format } from 'date-fns';
import { defineComponent, nextTick, ref as vueRef } from 'vue';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

import BalanceTrendHeadline from './balance-trend-headline.vue';
import BalanceTrend from './balance-trend.vue';

const api = vi.hoisted(() => ({ history: vi.fn(), plans: vi.fn(), save: vi.fn() }));
vi.mock('@/services/stats', () => ({ loadCombinedBalanceTrendData: api.history }));
vi.mock('@/api/transactions', () => ({ loadTransactions: api.plans }));
vi.mock('@/stores/accounts', async () => {
  const { reactive, ref } = await import('vue');
  return {
    useAccountsStore: () =>
      reactive({
        accounts: ref([
          { id: 'real', accountCategory: ACCOUNT_CATEGORIES.general, status: ACCOUNT_STATUSES.active },
          { id: 'archived', accountCategory: ACCOUNT_CATEGORIES.general, status: ACCOUNT_STATUSES.archived },
          { id: 'loan', accountCategory: ACCOUNT_CATEGORIES.loan, status: ACCOUNT_STATUSES.active },
          { id: 'vehicle', accountCategory: ACCOUNT_CATEGORIES.vehicle, status: ACCOUNT_STATUSES.active },
        ]),
      }),
  };
});
vi.mock('@/stores/user', () => ({ useUserStore: () => ({ user: { id: 'synthetic-projection' } }) }));
vi.mock('@/stores/currencies', async () => {
  const { reactive, ref } = await import('vue');
  return { useCurrenciesStore: () => reactive({ baseCurrency: ref({ currency: { code: 'IDR' } }) }) };
});
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `IDR ${value.toFixed(2)}`,
    getCurrencySymbol: () => 'Rp',
  }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `IDR ${value.toFixed(2)}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `compact IDR ${amount.toFixed(2)}`,
  }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { format: formatDate } = await import('date-fns');
  const { ref } = await import('vue');
  return { useDateLocale: () => ({ format: formatDate, locale: ref('en-US') }) };
});

const history = Array.from({ length: 40 }, (_, index) => ({
  date: format(new Date(2026, 4, 7 + index), 'yyyy-MM-dd'),
  accountsBalance: 1000,
  portfoliosBalance: 200,
  venturesBalance: 0,
  vehiclesBalance: 0,
  loansBalance: 0,
  totalBalance: 1200,
}));
const june = { from: new Date(2026, 3, 1), to: new Date(2026, 5, 30, 18) };
const july = { from: new Date(2026, 3, 1), to: new Date(2026, 6, 31, 18) };
const may = { from: new Date(2026, 3, 1), to: new Date(2026, 4, 31, 18) };
const plan = (accountId: string, amount: number, day: Date, transactionType = TRANSACTION_TYPES.income) => ({
  accountId,
  refAmount: amount,
  time: day.toISOString(),
  transactionType,
  note: 'Synthetic plan',
});
const planned = [
  plan('real', 100, new Date(2026, 5, 20, 15), TRANSACTION_TYPES.expense),
  plan('real', 25, new Date(2026, 5, 22, 15)),
  plan('archived', 800, new Date(2026, 5, 20, 15)),
  plan('loan', 900, new Date(2026, 5, 20, 15)),
  plan('vehicle', 1000, new Date(2026, 5, 20, 15)),
  plan('real', 1001, new Date(2026, 6, 22, 15)),
];

const DetailDialog = defineComponent({
  props: { open: Boolean },
  emits: ['update:open'],
  template: `<div><div @click="$emit('update:open', true)"><slot name="trigger" /></div><div v-if="open"><slot /></div></div>`,
});

const balancePreferenceKey = 'dashboard-balance-type:synthetic-projection';
const scrollBy = Object.getOwnPropertyDescriptor(Element.prototype, 'scrollBy');
beforeEach(() => {
  vi.setSystemTime(new Date(2026, 5, 15, 12));
  Object.defineProperty(Element.prototype, 'scrollBy', { configurable: true, value: vi.fn() });
  localStorage.removeItem(balancePreferenceKey);
  api.history.mockResolvedValue(history);
  api.plans.mockResolvedValue(planned);
});
afterEach(() => {
  vi.useRealTimers();
  if (scrollBy) Object.defineProperty(Element.prototype, 'scrollBy', scrollBy);
  else Reflect.deleteProperty(Element.prototype, 'scrollBy');
  vi.resetAllMocks();
  localStorage.removeItem(balancePreferenceKey);
});

async function render({ richSummary = false }: { richSummary?: boolean } = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: { template: '<div />' } }],
  });
  await router.push('/');
  await router.isReady();
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': { ...commonMessages, ...dashboardMessages } },
    missingWarn: false,
    fallbackWarn: false,
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const config = vueRef<DashboardWidgetConfig>({
    widgetId: 'synthetic-balance-trend',
    colSpan: 1,
    config: { includePlanned: true, fitToLatestData: true, spikesEnabled: false },
  });
  const wrapper = mount(BalanceTrend, {
    attachTo: document.body,
    props: { selectedPeriod: june },
    global: {
      plugins: [router, i18n, [VueQueryPlugin, { queryClient: client }]],
      provide: { 'dashboard-widget-config': config, 'dashboard-save-widget-config': api.save },
      stubs: {
        ResponsiveDialog: DetailDialog,
        BalanceTrendSettingsPopover: true,
        BalanceTrendHeadline: true,
        SpikeTransactionsPanel: true,
        FitAmount: !richSummary,
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
      },
    },
  });
  const summary = () => wrapper.find('[data-testid="bt-projection-summary"]');
  const chart = () => wrapper.get('div[data-vaul-no-drag] > svg');
  const open = async () => {
    await vi.waitFor(() => expect(wrapper.find('[data-testid="balance-trend-details"]').exists()).toBe(true));
    await wrapper.get('[data-testid="balance-trend-details"]').trigger('click');
    const container = chart().element.parentElement;
    if (!container) throw new Error('Expected an actual detail chart host');
    Object.defineProperties(container, { clientWidth: { value: 600 }, clientHeight: { value: 240 } });
  };
  const choose = async (kind: string) =>
    wrapper.get(`[data-testid="balance-trend-components"] button[data-value="${kind}"]`).trigger('click');
  return {
    wrapper,
    config,
    summary,
    open,
    chart,
    choose,
    client,
    dispose() {
      wrapper.unmount();
      client.clear();
    },
  };
}

const request = (end: Date) => ({
  isPlanned: true,
  offset: 0,
  limit: 30,
  order: SORT_DIRECTIONS.asc,
  to: new Date(end.getFullYear(), end.getMonth(), end.getDate(), 23, 59, 59, 999).toISOString(),
});
const queryKey = (period: typeof june, included: boolean) => [
  ...VUE_QUERY_CACHE_KEYS.widgetBalanceTrendPlanned,
  `${period.from.getTime()}-${period.to.getTime()}`,
  included,
];

describe('balance trend mounted planned projection', () => {
  it('retains exact request scope, total/accounts eligibility, chart pan and cached toggle behavior', async () => {
    const f = await render();
    try {
      await f.open();
      await vi.waitFor(() => expect(f.summary().text()).toContain('IDR 1125.00'));
      expect(f.summary().text()).toContain('2 planned entries through Jun 22');
      expect(api.plans).toHaveBeenCalledExactlyOnceWith(request(june.to));
      expect(f.client.getQueryState(queryKey(june, true))?.status).toBe('success');
      await vi.waitFor(() => expect(f.chart().findAll('.projection-dot')).toHaveLength(2));

      await f.chart().trigger('keydown', { key: 'ArrowLeft' });
      await vi.waitFor(() => expect(f.chart().findAll('.projection-dot')).toHaveLength(0));
      expect(f.summary().text()).toContain('IDR 1125.00');
      const full = f.wrapper.findAll('button').find((button) => button.text() === 'Show full range');
      if (!full) throw new Error('Expected original full-range recovery control');
      await full.trigger('click');
      await vi.waitFor(() => expect(f.chart().findAll('.projection-dot')).toHaveLength(2));

      await f.choose('accounts');
      expect(f.summary().text()).toContain('IDR 925.00');
      await f.choose('portfolios');
      expect(f.summary().exists()).toBe(false);
      expect(api.plans).toHaveBeenCalledTimes(1);
      await f.choose('total');
      expect(f.summary().text()).toContain('IDR 1125.00');

      f.config.value.config = { ...f.config.value.config, includePlanned: false };
      await f.wrapper.vm.$nextTick();
      expect(f.summary().exists()).toBe(false);
      expect(api.plans).toHaveBeenCalledTimes(1);
      f.config.value.config = { ...f.config.value.config, includePlanned: true };
      await vi.waitFor(() => expect(f.summary().text()).toContain('IDR 1125.00'));
      expect(api.plans).toHaveBeenCalledTimes(1);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      f.dispose();
    }
  });

  it('keeps the previous displayed horizon while requests advance and does not query a past selected period', async () => {
    const f = await render();
    try {
      await f.open();
      await vi.waitFor(() => expect(f.summary().text()).toContain('IDR 1125.00'));
      const incomingHistory = Promise.withResolvers<typeof history>();
      api.history.mockReturnValue(incomingHistory.promise);
      await f.wrapper.setProps({ selectedPeriod: july });
      await vi.waitFor(() => expect(f.client.getQueryState(queryKey(july, true))?.status).toBe('success'));
      expect(api.plans).toHaveBeenNthCalledWith(2, request(july.to));
      expect(f.summary().text()).toContain('2 planned entries through Jun 22');

      incomingHistory.resolve(history);
      await vi.waitFor(() => expect(f.summary().text()).toContain('IDR 2126.00'));
      expect(f.summary().text()).toContain('3 planned entries through Jul 22');
      await f.wrapper.setProps({ selectedPeriod: may });
      await vi.waitFor(() => expect(f.summary().exists()).toBe(false));
      expect(api.plans).toHaveBeenCalledTimes(2);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      f.dispose();
    }
  });
});

describe('balance trend alternate table and shared inspection', () => {
  it('recenters an off-window row, keeps the same native focus target, and updates the one selected point', async () => {
    const previousMatrix = Object.getOwnPropertyDescriptor(SVGElement.prototype, 'getScreenCTM');
    // Real D3 guide writes still run; JSDOM does not implement viewport CTM.
    Object.defineProperty(SVGElement.prototype, 'getScreenCTM', { configurable: true, value: () => null });
    const f = await render();
    try {
      await f.open();
      await vi.waitFor(() => expect(f.chart().findAll('.projection-dot')).toHaveLength(2));
      const historyCalls = api.history.mock.calls.length;
      const planCalls = api.plans.mock.calls.length;
      const chart = f.chart();
      const table = f.wrapper.get('table');
      const rows = table.findAll('tbody tr');
      const buttons = table.findAll<HTMLButtonElement>('tbody button');
      const first = buttons[0]!;
      const last = buttons.at(-1)!;
      const slider = f.wrapper.get('[data-testid="balance-trend-sparkline"] svg[role="slider"]');
      expect(rows).toHaveLength(12);
      expect(first.text()).toBe('May 7, 2026');
      expect(last.text()).toBe('Jun 15, 2026');
      expect(rows[0]?.findAll('td')[1]?.text()).toBe('IDR 1200.00');
      expect(slider.attributes('aria-valuenow')).toBe('40');

      await chart.trigger('keydown', { key: 'ArrowLeft' });
      await vi.waitFor(() => expect(chart.get('.x-axis .tick').text()).toBe('May 16'));
      expect(chart.find('.hover-line').element.parentElement?.getAttribute('visibility')).toBe('hidden');

      first.element.focus();
      first.element.click();
      await vi.waitFor(() => expect(chart.get('.x-axis .tick').text()).toBe('May 7'));
      expect(table.findAll('tbody button[aria-pressed="true"]')).toHaveLength(1);
      expect(first.attributes('aria-pressed')).toBe('true');
      expect(document.activeElement).toBe(first.element);
      expect(table.get('tbody tr button').element).toBe(first.element);
      expect(slider.attributes('aria-valuenow')).toBe('1');
      expect(slider.attributes('aria-valuetext')).toBe('May 7, 2026, IDR 1200.00');
      expect(chart.get('.hover-line').element.parentElement?.getAttribute('visibility')).toBe('visible');

      document.body.click();
      expect(chart.get('.hover-line').element.parentElement?.getAttribute('visibility')).toBe('visible');
      await rows.at(-1)!.trigger('click');
      await vi.waitFor(() => expect(chart.get('.x-axis .tick').text()).toBe('May 16'));
      expect(last.attributes('aria-pressed')).toBe('true');
      expect(first.attributes('aria-pressed')).toBe('false');
      expect(table.findAll('tbody button[aria-pressed="true"]')).toHaveLength(1);
      expect(slider.attributes('aria-valuenow')).toBe('40');
      expect(chart.get('.hover-line').element.parentElement?.getAttribute('visibility')).toBe('visible');
      expect(api.history).toHaveBeenCalledTimes(historyCalls);
      expect(api.plans).toHaveBeenCalledTimes(planCalls);
    } finally {
      f.dispose();
      if (previousMatrix) Object.defineProperty(SVGElement.prototype, 'getScreenCTM', previousMatrix);
      else Reflect.deleteProperty(SVGElement.prototype, 'getScreenCTM');
    }
  });
});

it('lets keyboard inspection supersede queued mini pointer work and preserves native selection and teardown', async () => {
  const oldMatrix = Object.getOwnPropertyDescriptor(SVGElement.prototype, 'getScreenCTM');
  const matrix = {
    inverse() {
      return this;
    },
  };
  Object.defineProperty(SVGElement.prototype, 'getScreenCTM', { configurable: true, value: () => matrix });
  vi.stubGlobal(
    'DOMPoint',
    class {
      constructor(
        public readonly x: number,
        public readonly y: number,
      ) {}
      matrixTransform() {
        return this;
      }
    },
  );
  const f = await render();
  let needsDispose = true;
  try {
    const mini = () => f.wrapper.get<SVGSVGElement>('[data-testid="balance-trend-sparkline"] svg[role="slider"]');
    const tooltipVisible = () => {
      const tooltip = document.querySelector<HTMLElement>('[data-testid="balance-trend-tooltip"]');
      if (!tooltip) throw new Error('Expected the actual tooltip in the body portal');
      return tooltip.style.display !== 'none';
    };
    await vi.waitFor(() => expect(mini().attributes('aria-valuenow')).toBe('40'));

    const frames = new Map<number, FrameRequestCallback>();
    let frameId = 1000;
    vi.stubGlobal('requestAnimationFrame', (callback: FrameRequestCallback) => {
      frames.set(++frameId, callback);
      return frameId;
    });
    vi.stubGlobal('cancelAnimationFrame', (id: number) => frames.delete(id));
    const runFrames = () => {
      const scheduled = [...frames.values()];
      frames.clear();
      scheduled.forEach((callback) => callback(performance.now()));
    };
    const pointer = (type: string, { isPrimary = true, pointerType = 'touch', buttons = 1, clientX = 300 } = {}) =>
      mini().element.dispatchEvent(
        Object.assign(new MouseEvent(type, { bubbles: true, buttons, clientX }), { isPrimary, pointerType }),
      );
    const original = mini().element;
    const historyCalls = api.history.mock.calls.length;
    const planCalls = api.plans.mock.calls.length;

    pointer('pointermove');
    const queuedPointer = frameId;
    expect(frames.has(queuedPointer)).toBe(true);
    await mini().trigger('keydown', { key: 'Home' });
    expect(frames.has(queuedPointer)).toBe(false);
    runFrames();
    await nextTick();
    expect(mini().attributes('aria-valuenow')).toBe('1');
    expect(mini().attributes('aria-valuetext')).toBe('May 7, 2026, IDR 1200.00');
    expect(tooltipVisible()).toBe(true);

    pointer('pointercancel', { buttons: 0 });
    pointer('pointerleave', { buttons: 0 });
    pointer('pointermove', { isPrimary: false });
    runFrames();
    await nextTick();
    expect(tooltipVisible()).toBe(true);
    expect(mini().attributes('aria-valuenow')).toBe('1');

    pointer('pointermove', { pointerType: 'mouse', buttons: 0 });
    runFrames();
    await nextTick();
    expect(mini().attributes('aria-valuenow')).toBe('40');
    expect(tooltipVisible()).toBe(true);
    pointer('pointerleave', { pointerType: 'mouse', buttons: 0 });
    await nextTick();
    expect(tooltipVisible()).toBe(false);

    pointer('pointermove', { pointerType: 'mouse', buttons: 0 });
    const queuedAtUnmount = frameId;
    expect(frames.has(queuedAtUnmount)).toBe(true);
    expect(mini().element).toBe(original);
    expect(api.history).toHaveBeenCalledTimes(historyCalls);
    expect(api.plans).toHaveBeenCalledTimes(planCalls);
    expect(api.save).not.toHaveBeenCalled();
    f.dispose();
    needsDispose = false;
    expect(frames.has(queuedAtUnmount)).toBe(false);
  } finally {
    if (needsDispose) f.dispose();
    if (oldMatrix) Object.defineProperty(SVGElement.prototype, 'getScreenCTM', oldMatrix);
    else Reflect.deleteProperty(SVGElement.prototype, 'getScreenCTM');
    vi.unstubAllGlobals();
  }
});

describe('balance trend details period summary', () => {
  it('keeps actual combined/loan/portfolio labels and signed full-range amounts independent of chart pan and plan preview', async () => {
    const syntheticBalances = history.map((point, index) => {
      const atEnd = index === history.length - 1;
      return {
        ...point,
        accountsBalance: atEnd ? 1100 : 1000,
        portfoliosBalance: atEnd ? 240 : 200,
        loansBalance: atEnd ? -250 : -300,
        totalBalance: atEnd ? 1090 : 900,
      };
    });
    api.history.mockResolvedValue(syntheticBalances);
    const f = await render({ richSummary: true });
    try {
      await f.open();
      await vi.waitFor(() => expect(f.summary().text()).toContain('IDR 1015.00'));
      const detail = f.wrapper.get('[data-testid="balance-trend-summary"]');
      const amounts = () =>
        [...detail.element.querySelectorAll('dd > span')].map((amount) => amount.lastChild?.textContent?.trim());
      expect([...detail.element.querySelectorAll('dt')].map((node) => node.textContent)).toEqual([
        'Period start',
        'Change during period',
      ]);
      expect(detail.text()).toContain('Account balances, assets, and liabilities');
      expect(amounts()).toEqual(['IDR 900.00', '+IDR 190.00']);
      expect(f.summary().text()).toContain('2 planned entries through Jun 22');
      const historyCalls = api.history.mock.calls.length;
      const plansCalls = api.plans.mock.calls.length;

      f.config.value.config!.includeLoansInTotal = false;
      await vi.waitFor(() => expect(amounts()).toEqual(['IDR 1200.00', '+IDR 140.00']));
      expect(f.summary().text()).toContain('IDR 1265.00');
      f.config.value.config!.includeLoansInTotal = null;
      await vi.waitFor(() => expect(amounts()).toEqual(['IDR 900.00', '+IDR 190.00']));
      expect(f.summary().text()).toContain('IDR 1015.00');
      expect(api.history).toHaveBeenCalledTimes(historyCalls);
      expect(api.plans).toHaveBeenCalledTimes(plansCalls);
      expect(api.save).not.toHaveBeenCalled();
      await vi.waitFor(() => expect(f.chart().findAll('.projection-dot')).toHaveLength(2));
      await f.chart().trigger('keydown', { key: 'ArrowLeft' });
      await vi.waitFor(() => expect(f.chart().findAll('.projection-dot')).toHaveLength(0));
      expect(amounts()).toEqual(['IDR 900.00', '+IDR 190.00']);
      expect(f.summary().text()).toContain('IDR 1015.00');

      await f.choose('loans');
      expect(detail.text()).toContain('Amount still owed. A decrease means less debt remains.');
      expect(amounts()).toEqual(['IDR 300.00', 'IDR -50.00']);
      expect(f.wrapper.getComponent(BalanceTrendHeadline).props('balanceTarget')).toBe(250);
      expect(f.wrapper.get('table tbody tr:last-child td:nth-child(2)').text()).toBe('IDR 250.00');
      expect(f.summary().exists()).toBe(false);
      expect(localStorage.getItem(balancePreferenceKey)).toBe('loans');

      await f.choose('portfolios');
      expect(detail.text()).toContain('Value of investments and cash in portfolios.');
      expect(amounts()).toEqual(['IDR 200.00', '+IDR 40.00']);
      expect(f.summary().exists()).toBe(false);
      expect(localStorage.getItem(balancePreferenceKey)).toBe('portfolios');
      expect(api.history).toHaveBeenCalledTimes(historyCalls);
      expect(api.plans).toHaveBeenCalledTimes(plansCalls);
      expect(api.save).not.toHaveBeenCalled();
    } finally {
      f.dispose();
    }
  });
});
