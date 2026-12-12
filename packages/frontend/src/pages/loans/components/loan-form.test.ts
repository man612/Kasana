import type { LoanApi } from '@/api/loans';
import messages from '@/i18n/locales/chunks/en/forms.json';
import { ACCOUNT_CATEGORIES, ACCOUNT_STATUSES, ACCOUNT_TYPES, LOAN_TYPE, type RecordId } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import LoanForm from './loan-form.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (amount: number, currency: string) =>
      new Intl.NumberFormat('en-US', { style: 'currency', currency, maximumFractionDigits: 2 }).format(amount),
  }),
}));

const id = '00000000-0000-4000-8000-000000000301' as RecordId;
const initialLoan: LoanApi = {
  id,
  name: 'Synthetic loan',
  initialBalance: -300,
  refInitialBalance: -300,
  currentBalance: -125.53,
  refCurrentBalance: -125.53,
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
  logoIcon: null,
  logoInitials: null,
  logoColor: null,
  logoImageId: null,
  paymentsCount: 0,
  loanDetails: {
    id,
    loanType: LOAN_TYPE.personal,
    originalPrincipal: 300,
    refOriginalPrincipal: 300,
    interestRate: 0,
    termMonths: 12,
    startDate: '2025-12-20',
    balanceAnchorDate: '2025-12-20',
    minPayment: null,
    refMinPayment: null,
    plannedPayment: 0,
    refPlannedPayment: 0,
    paymentDayOfMonth: null,
    lenderName: null,
    accountNumber: null,
    events: [],
    createdAt: '2025-12-20T00:00:00.000Z',
    updatedAt: '2025-12-20T00:00:00.000Z',
  },
  projection: {
    isPaidOff: false,
    warning: 'no_planned_payment',
    payoffDate: null,
    monthsRemaining: null,
    totalInterestRemaining: null,
    estimatedInterestPaid: null,
    monthlyPrincipal: null,
    paidToDate: 174.47,
    paidToDatePercent: 58,
    monthlyInterest: 0,
  },
};

beforeEach(() => {
  vi.setSystemTime(new Date(2026, 5, 20, 13));
});
afterEach(() => {
  vi.useRealTimers();
});

function render(loan?: LoanApi) {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': messages },
    fallbackWarn: false,
    missingWarn: false,
  });
  const wrapper = mount(LoanForm, {
    attachTo: document.body,
    props: {
      mode: loan ? 'edit' : 'create',
      initialLoan: loan ?? null,
      formId: 'synthetic-loan-form',
    },
    global: {
      plugins: [i18n],
      stubs: {
        FormFieldHelp: true,
        OptionPickerDialog: true,
      },
    },
  });
  const input = (placeholder: string) => wrapper.get<HTMLInputElement>(`input[placeholder="${placeholder}"]`);
  return {
    wrapper,
    input,
    planned: () => input('What you actually pay'),
    minimum: () => input('Optional, from your lender'),
    quote: () => wrapper.get<HTMLButtonElement>('button[aria-label="Use estimated minimum payment"]'),
    correctionTrigger: () =>
      wrapper.find('button[data-testid="date-field-calendar-trigger"][aria-label="Balance as of"]'),
    correctionDate: () => wrapper.get<HTMLInputElement>('input[type="date"][min="2025-12-20"]'),
    submit: () => wrapper.get('form#synthetic-loan-form').trigger('submit'),
    payloads: () => wrapper.emitted('submit') ?? [],
  };
}

describe('LoanForm repayment amount controls', () => {
  it('shows a currency quote without writing, preserves draft focus/order, and applies it only on intent', async () => {
    const f = render();
    try {
      expect(f.wrapper.find('button[aria-label="Use estimated minimum payment"]').exists()).toBe(false);
      await f.input('e.g. Primary mortgage').setValue(' Synthetic create ');
      await f.input('e.g. 320000').setValue('300');
      await f.input('What you owe today').setValue('100');
      await f.input('e.g. 6.25').setValue('0');
      await f.input('e.g. 360 for a 30-year loan').setValue('3');
      expect(f.minimum().element.value).toBe('');
      expect(f.planned().element.value).toBe('');
      expect(f.quote().text()).toBe('IDR\u00a033.33');
      expect(f.quote().element.type).toBe('button');
      expect(f.planned().element.compareDocumentPosition(f.minimum().element)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
      f.planned().element.focus();
      await f.planned().setValue('0');
      expect(document.activeElement).toBe(f.planned().element);
      expect(f.minimum().element.value).toBe('');
      expect(f.payloads()).toEqual([]);
      await f.quote().trigger('click');
      expect(f.minimum().element.value).toBe('33,33');
      expect(f.payloads()).toEqual([]);
      await f.submit();
      expect(f.payloads()).toEqual([
        [
          {
            name: 'Synthetic create',
            currencyCode: 'IDR',
            initialBalance: 100,
            loanType: LOAN_TYPE.personal,
            originalPrincipal: 300,
            interestRate: 0,
            termMonths: 3,
            startDate: '2026-06-20',
            minPayment: 33.33,
            plannedPayment: 0,
            paymentDayOfMonth: null,
            lenderName: null,
            accountNumber: null,
          },
        ],
      ]);
    } finally {
      f.wrapper.unmount();
    }
  });

  it('uses the edit loan currency and remaining balance, blocks unchanged/invalid saves, and keeps correction fields conditional', async () => {
    const f = render(initialLoan);
    try {
      expect(f.quote().text()).toBe('$20.92');
      expect(f.minimum().element.value).toBe('');
      expect(f.planned().element.value).toBe('0');
      expect(f.correctionTrigger().exists()).toBe(false);
      await f.submit();
      expect(f.payloads()).toEqual([]);

      await f.minimum().setValue('-1,25');
      await f.minimum().trigger('blur');
      expect(f.wrapper.text()).toContain('Must be 0 or greater.');
      await f.submit();
      expect(f.payloads()).toEqual([]);
      await f.minimum().setValue('');
      await f.submit();
      expect(f.payloads()).toEqual([]);

      await f.planned().setValue('');
      await f.quote().trigger('click');
      expect(f.payloads()).toEqual([]);
      await f.submit();
      const common = {
        name: 'Synthetic loan',
        interestRate: 0,
        termMonths: 12,
        startDate: '2025-12-20',
        minPayment: 20.92,
        plannedPayment: null,
        paymentDayOfMonth: null,
        lenderName: null,
        accountNumber: null,
      };
      expect(f.payloads()).toEqual([[common]]);
      await f.input('What you owe today').setValue('120,47');
      expect(f.correctionTrigger().exists()).toBe(true);
      await f.submit();
      expect(f.payloads()).toEqual([
        [common],
        [{ ...common, currentBalance: 120.47, currentBalanceAsOf: '2026-06-20' }],
      ]);
    } finally {
      f.wrapper.unmount();
    }
  });
});

describe('LoanForm balance adjustment fields', () => {
  const warning = 'Outstanding balance is higher than the original principal';
  it('keeps the creation warning soft, the fixed-rate estimate current, and the focused input in place', async () => {
    const f = render();
    try {
      await f.input('e.g. Primary mortgage').setValue('Synthetic loan');
      const principal = f.input('e.g. 320000');
      const balance = f.input('What you owe today');
      await principal.setValue('300');
      await f.input('e.g. 6.25').setValue('12');
      await f.input('e.g. 360 for a 30-year loan').setValue('3');

      balance.element.focus();
      await balance.setValue('300');
      expect(f.wrapper.text()).not.toContain(warning);
      await balance.setValue('300,01');
      expect(f.wrapper.text()).toContain(warning);
      expect(f.quote().text()).toBe('IDR\u00a0102.01');
      expect(f.correctionTrigger().exists()).toBe(false);
      expect(document.activeElement).toBe(balance.element);
      expect(principal.element.compareDocumentPosition(balance.element)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);

      await f.wrapper.setProps({ submitting: true });
      await f.submit();
      expect(f.payloads()).toEqual([]);
      expect(document.activeElement).toBe(balance.element);
      await f.wrapper.setProps({ submitting: false });
      await f.submit();
      expect(f.payloads()).toEqual([
        [
          {
            name: 'Synthetic loan',
            currencyCode: 'IDR',
            initialBalance: 300.01,
            originalPrincipal: 300,
            loanType: LOAN_TYPE.personal,
            interestRate: 12,
            termMonths: 3,
            startDate: '2026-06-20',
            minPayment: null,
            plannedPayment: null,
            paymentDayOfMonth: null,
            lenderName: null,
            accountNumber: null,
          },
        ],
      ]);
    } finally {
      f.wrapper.unmount();
    }
  });

  it('uses the edit reference principal and sends the chosen local day only for a balance correction', async () => {
    const f = render(initialLoan);
    try {
      expect(f.wrapper.find('input[placeholder="e.g. 320000"]').exists()).toBe(false);
      const balance = f.input('What you owe today');
      balance.element.focus();
      await balance.setValue('301,28');
      expect(f.wrapper.text()).toContain(warning);
      expect(document.activeElement).toBe(balance.element);
      expect(f.correctionTrigger().exists()).toBe(true);
      const date = f.correctionDate();
      expect(date.attributes('max')).toBe('2026-06-20');
      expect(date.element.value).toBe('2026-06-20');
      expect(balance.element.compareDocumentPosition(date.element)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
      date.element.focus();
      await date.setValue('2026-06-18');
      expect(document.activeElement).toBe(date.element);
      expect(f.payloads()).toEqual([]);
      await f.submit();
      const common = {
        name: 'Synthetic loan',
        interestRate: 0,
        termMonths: 12,
        startDate: '2025-12-20',
        minPayment: null,
        plannedPayment: 0,
        paymentDayOfMonth: null,
        lenderName: null,
        accountNumber: null,
      };
      expect(f.payloads()).toEqual([[{ ...common, currentBalance: 301.28, currentBalanceAsOf: '2026-06-18' }]]);

      balance.element.focus();
      await balance.setValue('125,53');
      expect(f.wrapper.text()).not.toContain(warning);
      expect(f.correctionTrigger().exists()).toBe(false);
      expect(document.activeElement).toBe(balance.element);
      await f.submit();
      expect(f.payloads()).toEqual([
        [{ ...common, currentBalance: 301.28, currentBalanceAsOf: '2026-06-18' }],
        [common],
      ]);
    } finally {
      f.wrapper.unmount();
    }
  });
});
