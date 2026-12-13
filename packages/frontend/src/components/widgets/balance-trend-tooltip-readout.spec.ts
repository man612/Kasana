import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import type { ChartPoint } from './balance-trend-series';
import { buildBalanceTrendTooltipData } from './balance-trend-tooltip-data';
import BalanceTrendTooltipReadout from './balance-trend-tooltip-readout.vue';

const point: ChartPoint = {
  date: 1,
  value: 60.25,
  accountsBalance: 100.5,
  portfoliosBalance: 5,
  venturesBalance: 7,
  vehiclesBalance: 13,
  loansBalance: -45.25,
  totalBalance: 80.25,
};
const previous: ChartPoint = {
  ...point,
  date: 0,
  value: 0,
  accountsBalance: 100.25,
  loansBalance: -50.75,
};

const mountReadout = ({
  balanceType = 'total',
  compact = true,
}: { balanceType?: 'total' | 'loans'; compact?: boolean } = {}) =>
  mount(BalanceTrendTooltipReadout, {
    attrs: compact ? { 'aria-hidden': 'true' } : {},
    props: {
      content: buildBalanceTrendTooltipData({
        point: balanceType === 'loans' ? { ...point, value: 45.25 } : point,
        previous: balanceType === 'loans' ? { ...previous, value: 50.75 } : previous,
        dateLabel: 'Jan 2, 2026',
      }),
      balanceType,
      metricLabel: 'Loan balance',
      usesLoanBalance: balanceType === 'loans',
      currency: 'IDR',
      included: { ventures: false, vehicles: false, loans: true },
      formatBaseCurrency: (value: number) => `BASE ${value}`,
    },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          messages: {
            en: {
              dashboard: {
                widgets: {
                  balanceTrend: {
                    tooltip: {
                      accounts: 'Accounts',
                      portfolios: 'Portfolios',
                      ventures: 'Ventures',
                      vehicles: 'Vehicles',
                      loans: 'Loans',
                      total: 'Total',
                    },
                  },
                },
              },
            },
          },
        }),
      ],
    },
  });

describe('balance trend tooltip readout', () => {
  it('retains selected values and signed component deltas without inventing a percentage at zero', () => {
    const result = buildBalanceTrendTooltipData({ point, previous, dateLabel: 'Jan 2, 2026' });
    expect(result).toMatchObject({
      dateLabel: 'Jan 2, 2026',
      totalBalance: 60.25,
      deltaAbsolute: 60.25,
      deltaPercent: null,
      breakdown: {
        accounts: { value: 100.5, delta: 0.25 },
        loans: { value: -45.25, delta: 5.5 },
        portfolios: { value: 5, delta: 0 },
      },
    });
    expect(buildBalanceTrendTooltipData({ point })).toMatchObject({
      deltaAbsolute: null,
      deltaPercent: null,
      breakdown: { accounts: { value: 100.5, delta: 0 }, loans: { value: -45.25, delta: 0 } },
    });
  });

  it('keeps readout ARIA on the existing root and displays just the eligible breakdown rows in order', () => {
    const wrapper = mountReadout();
    const detail = mountReadout({ compact: false });
    try {
      const readout = wrapper.get('[data-testid="balance-trend-tooltip-content"]');
      expect(readout.element).toBe(wrapper.element);
      expect(readout.attributes('aria-hidden')).toBe('true');
      expect(readout.text()).toContain('Jan 2, 2026');
      expect(readout.text()).toMatch(/Accounts.*Portfolios.*Loans.*Total/);
      expect(readout.text()).not.toMatch(/Ventures|Vehicles|%/);
      expect(readout.text()).toContain('BASE -45.25');
      expect(readout.text()).toContain('BASE 60.25');
      expect(detail.get('[data-testid="balance-trend-tooltip-content"]').attributes('aria-hidden')).toBeUndefined();
    } finally {
      detail.unmount();
      wrapper.unmount();
    }
  });

  it('does not show Total breakdown in loan-only view and keeps the inverted delta tone', () => {
    const wrapper = mountReadout({ balanceType: 'loans' });
    try {
      expect(wrapper.text()).toContain('Loan balance');
      expect(wrapper.text()).toContain('BASE 45.25');
      expect(wrapper.text()).not.toMatch(/Accounts|Total/);
      expect(wrapper.get('.text-success-text').text()).toContain('-');
      expect(wrapper.get('.text-success-text').text()).toContain('%');
    } finally {
      wrapper.unmount();
    }
  });
});
