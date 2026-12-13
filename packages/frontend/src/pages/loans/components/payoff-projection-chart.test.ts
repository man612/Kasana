import type { LoanApi } from '@/api/loans';
import commonMessages from '@/i18n/locales/chunks/en/common.json';
import loanMessages from '@/i18n/locales/chunks/en/pages/loans.json';
import { ACCOUNT_CATEGORIES, ACCOUNT_STATUSES, ACCOUNT_TYPES, LOAN_TYPE, NONEXISTENT_ID } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { defineComponent } from 'vue';
import { createI18n } from 'vue-i18n';

import PayoffProjectionChart from './payoff-projection-chart.vue';

const mutation = vi.hoisted(() => ({ update: vi.fn(), success: vi.fn(), error: vi.fn() }));
vi.mock('@/composable/data-queries/loans', async () => {
  const { ref } = await import('vue');
  return { useUpdateLoan: () => ({ isPending: ref(false), mutateAsync: mutation.update }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: mutation.success, addErrorNotification: mutation.error }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (value: number, code: string) => `${code} ${value.toFixed(2)}`,
    getCurrencySymbol: (code: string) => code,
  }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { format } = await import('date-fns');
  return { useDateLocale: () => ({ format }) };
});

const loan: LoanApi = {
  id: NONEXISTENT_ID,
  name: 'Synthetic USD loan',
  initialBalance: -1200,
  refInitialBalance: -18_000_000,
  currentBalance: -1200,
  refCurrentBalance: -18_000_000,
  creditLimit: 0,
  refCreditLimit: 0,
  type: ACCOUNT_TYPES.system,
  accountCategory: ACCOUNT_CATEGORIES.loan,
  defaultPaymentType: null,
  currencyCode: 'USD',
  userId: 1,
  externalId: null,
  status: ACCOUNT_STATUSES.active,
  excludeFromStats: false,
  bankDataProviderConnectionId: null,
  bankProviderType: null,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
  loanDetails: {
    id: NONEXISTENT_ID,
    loanType: LOAN_TYPE.personal,
    originalPrincipal: 1200,
    refOriginalPrincipal: 18_000_000,
    interestRate: 12,
    termMonths: 18,
    startDate: '2026-04-01',
    balanceAnchorDate: '2026-04-01',
    minPayment: 100,
    refMinPayment: 1_500_000,
    plannedPayment: 200,
    refPlannedPayment: 3_000_000,
    paymentDayOfMonth: 10,
    lenderName: null,
    accountNumber: null,
    events: [],
    createdAt: '2026-04-01T00:00:00.000Z',
    updatedAt: '2026-04-01T00:00:00.000Z',
  },
  projection: {
    isPaidOff: false,
    warning: null,
    payoffDate: '2027-02-20',
    monthsRemaining: 7,
    totalInterestRemaining: 40,
    estimatedInterestPaid: null,
    monthlyPrincipal: 188,
    paidToDate: 0,
    paidToDatePercent: 0,
    monthlyInterest: 12,
  },
  paymentsCount: 0,
};

const Confirmation = defineComponent({
  props: { open: Boolean, confirmDisabled: Boolean },
  emits: ['confirm', 'update:open'],
  template: `<section v-if="open" aria-label="confirmation"><slot name="description" /><button :disabled="confirmDisabled" @click="$emit('confirm')">Confirm payment</button></section>`,
});

class ChartObserver {
  static instances: ChartObserver[] = [];
  readonly observe = vi.fn<ResizeObserver['observe']>();
  readonly unobserve = vi.fn<ResizeObserver['unobserve']>();
  readonly disconnect = vi.fn<ResizeObserver['disconnect']>();
  constructor(private readonly callback: ResizeObserverCallback) {
    ChartObserver.instances.push(this);
  }
  resize() {
    this.callback([], this);
  }
}

function render(model = loan) {
  const wrapper = mount(PayoffProjectionChart, {
    attachTo: document.body,
    props: { loan: model, withTitle: true },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          messages: { 'en-US': { ...commonMessages, ...loanMessages } },
          missingWarn: false,
          fallbackWarn: false,
        }),
      ],
      stubs: {
        ResponsiveAlertDialog: Confirmation,
        HintIcon: true,
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
      },
    },
  });
  const amount = () => wrapper.get<HTMLInputElement>('.input-field[aria-label="Custom payment"] input');
  const apply = () => wrapper.get('button[aria-label="Apply as planned payment"]');
  const host = () => wrapper.get('[data-testid="financial-chart-input"]');
  const tooltip = () => wrapper.get('[data-testid="financial-chart-tooltip"]');
  return { wrapper, amount, apply, host, tooltip };
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  vi.setSystemTime(new Date(2026, 3, 10, 14));
  vi.stubGlobal('ResizeObserver', ChartObserver);
  ChartObserver.instances = [];
  mutation.update.mockResolvedValue(undefined);
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

describe('loan payoff chart mounted scenario, intent and interaction', () => {
  it('shows original planned server-month, currency comparisons and applies only the debounced confirmed amount', async () => {
    const f = render();
    try {
      expect(f.amount().element.value).toBe('200');
      expect(f.wrapper.text()).toContain('Planned paymentFeb 2027');
      expect(f.wrapper.text()).toContain('Minimum paymentMay 2027');
      expect(f.wrapper.text()).toContain('Same as planned');
      expect(f.apply().attributes('disabled')).toBeDefined();

      await f.amount().setValue('350.25');
      expect(f.amount().element.value).toBe('350.25');
      await vi.advanceTimersByTimeAsync(399);
      expect(f.apply().attributes('disabled')).toBeDefined();
      await vi.advanceTimersByTimeAsync(1);
      expect(f.apply().attributes('disabled')).toBeUndefined();
      expect(f.wrapper.text()).toContain('Custom paymentAug 2026');
      expect(f.wrapper.text()).toContain('3 mo earlier');
      expect(f.wrapper.text()).toContain('−USD');
      expect(f.wrapper.text()).not.toContain('IDR');
      expect(mutation.update).not.toHaveBeenCalled();

      await f.apply().trigger('click');
      expect(f.wrapper.get('[aria-label="confirmation"]').text()).toContain('USD 350.25');
      expect(mutation.update).not.toHaveBeenCalled();
      await f.wrapper.get('[aria-label="confirmation"] button').trigger('click');
      expect(mutation.update).toHaveBeenCalledExactlyOnceWith({ id: loan.id, plannedPayment: 350.25 });
      expect(mutation.success).toHaveBeenCalledExactlyOnceWith('Planned payment updated.');
      expect(f.wrapper.find('[aria-label="confirmation"]').exists()).toBe(false);

      await f.amount().setValue('10');
      await vi.advanceTimersByTimeAsync(400);
      expect(f.wrapper.text()).toContain("This payment doesn't cover the monthly interest");
      expect(f.wrapper.text()).toContain('Custom paymentNever');
      expect(f.apply().attributes('disabled')).toBeDefined();
      expect(mutation.update).toHaveBeenCalledTimes(1);
    } finally {
      f.wrapper.unmount();
    }
  });

  it('keeps the no-baseline absolute comparison and paid-off branch after the parent changes', async () => {
    const noPlan: LoanApi = {
      ...loan,
      loanDetails: { ...loan.loanDetails, plannedPayment: null, refPlannedPayment: null },
      projection: {
        isPaidOff: false,
        warning: 'no_planned_payment',
        payoffDate: null,
        monthsRemaining: null,
        totalInterestRemaining: null,
        estimatedInterestPaid: null,
        monthlyPrincipal: null,
        paidToDate: 0,
        paidToDatePercent: 0,
        monthlyInterest: 12,
      },
    };
    const f = render(noPlan);
    try {
      expect(f.amount().element.value).toBe('100');
      expect(f.wrapper.text()).not.toContain('Interest vs planned');
      expect(f.wrapper.text()).toContain('May 10, 2027');
      expect(f.wrapper.text()).toContain('USD');
      await f.wrapper.setProps({
        loan: {
          ...noPlan,
          currentBalance: 0,
          refCurrentBalance: 0,
          projection: {
            isPaidOff: true,
            warning: null,
            payoffDate: null,
            monthsRemaining: 0,
            totalInterestRemaining: 0,
            estimatedInterestPaid: null,
            monthlyPrincipal: null,
            paidToDate: 1200,
            paidToDatePercent: 100,
            monthlyInterest: 0,
          },
        },
      });
      expect(f.wrapper.text()).toContain("This loan is paid off — there's nothing left to project.");
      expect(f.wrapper.find('[data-testid="financial-chart-input"]').exists()).toBe(false);
      expect(mutation.update).not.toHaveBeenCalled();
    } finally {
      f.wrapper.unmount();
    }
  });

  it('keeps real keyboard, single-pointer and touch readouts through a host observer redraw', async () => {
    const f = render();
    let observer: ChartObserver | undefined;
    try {
      const host = f.host().element;
      if (!(host instanceof HTMLElement)) throw new Error('Expected a native chart input host');
      const viewport = { width: 610 };
      Object.defineProperties(host, {
        clientWidth: { get: () => viewport.width },
        clientHeight: { value: 270 },
      });
      await vi.waitFor(() => {
        observer = ChartObserver.instances.find((candidate) =>
          candidate.observe.mock.calls.some(([target]) => target === host),
        );
        expect(observer).toBeDefined();
      });
      if (!observer) throw new Error('Missing chart observer');
      observer.resize();

      const svg = f.wrapper.get('svg.h-full');
      const overlay = () => svg.get('rect[fill=transparent]');
      const oldOverlay = overlay().element;
      const status = f.wrapper.get('[data-testid="financial-chart-status"]');
      const nativeMatch = host.matches.bind(host);
      Object.defineProperty(host, 'matches', {
        value: (selector: string) => selector === ':focus-visible' || nativeMatch(selector),
      });
      host.focus();
      await f.wrapper.vm.$nextTick();
      expect(status.text()).toContain('Apr 2026');
      expect(status.text()).toContain('USD 1200.00');
      await f.host().trigger('keydown', { key: 'ArrowRight' });
      expect(status.text()).toContain('May 2026');

      viewport.width = 340;
      observer.resize();
      expect(oldOverlay.isConnected).toBe(false);
      expect(overlay().element).not.toBe(oldOverlay);
      expect(document.activeElement).toBe(host);
      await f.wrapper.vm.$nextTick();
      expect(status.text()).toContain('May 2026');
      expect(svg.text()).toContain("Feb '27");

      await overlay().trigger('mousemove', { clientX: 0, clientY: 60 });
      expect(status.text()).toBe('');
      expect(f.tooltip().text()).toContain('Apr 2026');
      await overlay().trigger('mouseleave');
      expect(f.tooltip().isVisible()).toBe(false);

      const touch = new Event('touchstart', { cancelable: true });
      Object.defineProperty(touch, 'touches', { value: [{ clientX: 60, clientY: 70 }] });
      overlay().element.dispatchEvent(touch);
      await f.wrapper.vm.$nextTick();
      expect(touch.defaultPrevented).toBe(true);
      expect(f.tooltip().text()).toContain('USD 1200.00');
      await overlay().trigger('touchend');
      expect(f.tooltip().isVisible()).toBe(false);
      expect(mutation.update).not.toHaveBeenCalled();
    } finally {
      f.wrapper.unmount();
      if (observer) expect(observer.disconnect).toHaveBeenCalledTimes(1);
    }
  });
});
