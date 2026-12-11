import type { LoanApi } from '@/api/loans';
import { ROUTES_NAMES } from '@/routes/constants';
import { ACCOUNT_CATEGORIES, ACCOUNT_STATUSES, LOAN_TYPE, type RecordId } from '@bt/shared/types';
import { enableAutoUnmount, mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

import ArchivedLoanRow from './archived-loan-list-row.vue';
import ActiveLoanRow from './loan-list-row.vue';
import PaidOffLoanRow from './paid-off-loan-list-row.vue';

const { unarchive } = vi.hoisted(() => ({ unarchive: vi.fn() }));
vi.mock('../composables/use-unarchive-loan', () => ({
  useUnarchiveLoan: () => ({ unarchive, isPending: ref(false) }),
}));

vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (amount: number, currencyCode: string) => `${currencyCode} ${amount}`,
  }),
}));

const i18n = createI18n({
  legacy: false,
  locale: 'en',
  missingWarn: false,
  fallbackWarn: false,
  messages: {
    en: {
      loans: { types: { mortgage: 'Mortgage' }, settings: { unarchiveButton: 'Restore loan' } },
    },
  },
});

function buildLoan(state: 'active' | 'archived' | 'paid-off'): LoanApi {
  const paidOff = state === 'paid-off';
  return {
    id: 'synthetic-loan',
    name: 'Test mortgage',
    initialBalance: -100_000,
    refInitialBalance: -100_000,
    currentBalance: paidOff ? 0 : -50_000,
    refCurrentBalance: paidOff ? 0 : -50_000,
    creditLimit: 0,
    refCreditLimit: 0,
    type: 'system',
    accountCategory: ACCOUNT_CATEGORIES.loan,
    defaultPaymentType: null,
    currencyCode: 'IDR',
    userId: 1,
    externalId: null,
    status: state === 'archived' ? ACCOUNT_STATUSES.archived : ACCOUNT_STATUSES.active,
    excludeFromStats: false,
    bankDataProviderConnectionId: null,
    bankProviderType: null,
    logoDomain: null,
    logoInitials: null,
    logoColor: null,
    logoIcon: null,
    logoImageId: null,
    paymentsCount: 0,
    loanDetails: {
      id: 'synthetic-details' as RecordId,
      loanType: LOAN_TYPE.mortgage,
      originalPrincipal: 100_000,
      refOriginalPrincipal: 100_000,
      interestRate: 4,
      termMonths: 12,
      startDate: '2024-01-01',
      balanceAnchorDate: '2024-01-01',
      minPayment: null,
      refMinPayment: null,
      plannedPayment: 10_000,
      refPlannedPayment: 10_000,
      paymentDayOfMonth: null,
      lenderName: 'Test Lender',
      accountNumber: null,
      events: [],
      createdAt: '2024-01-01T00:00:00Z',
      updatedAt: '2024-01-01T00:00:00Z',
    },
    projection: paidOff
      ? {
          isPaidOff: true,
          warning: null,
          payoffDate: null,
          monthsRemaining: 0,
          totalInterestRemaining: 0,
          estimatedInterestPaid: 20,
          monthlyPrincipal: null,
          paidToDate: 100_000,
          paidToDatePercent: 100,
          monthlyInterest: 0,
        }
      : {
          isPaidOff: false,
          warning: null,
          payoffDate: '2026-02-01',
          monthsRemaining: 6,
          totalInterestRemaining: 45,
          estimatedInterestPaid: 20,
          monthlyPrincipal: 9_900,
          paidToDate: 50_000,
          paidToDatePercent: 50,
          monthlyInterest: 100,
        },
  };
}

enableAutoUnmount(afterEach);

describe('loan list row subtitle', () => {
  it.each([
    ['active', ActiveLoanRow],
    ['archived', ArchivedLoanRow],
    ['paid-off', PaidOffLoanRow],
  ] as const)('renders the %s subtitle without changing its link or actions', async (state, component) => {
    unarchive.mockClear();
    const loan = buildLoan(state);
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: { template: '<div />' } },
        { path: '/loans/:id', name: ROUTES_NAMES.loanDetail, component: { template: '<div />' } },
      ],
    });
    await router.push('/');
    const wrapper = mount(component, {
      props: { loan },
      global: {
        plugins: [i18n, router],
        stubs: { LoanLogo: true, DesktopOnlyTooltip: { template: '<div><slot /></div>' } },
      },
    });

    expect(wrapper.text()).toContain('Mortgage · Test Lender');
    for (const lenderName of [null, '']) {
      await wrapper.setProps({ loan: { ...loan, loanDetails: { ...loan.loanDetails, lenderName } } });
      expect(wrapper.text()).toContain('Mortgage · IDR');
      expect(wrapper.text()).not.toContain('Mortgage · Test Lender');
    }

    expect(wrapper.get('a').attributes('href')).toBe('/loans/synthetic-loan');
    if (state === 'archived') {
      expect(wrapper.get('a').attributes('aria-label')).toBe(loan.name);
      expect(wrapper.find('a button').exists()).toBe(false);
      await wrapper.get('button[aria-label="Restore loan"]').trigger('click');
      expect(unarchive).toHaveBeenCalledOnce();
    } else {
      expect(wrapper.find('button[aria-label="Restore loan"]').exists()).toBe(false);
    }
  });
});
