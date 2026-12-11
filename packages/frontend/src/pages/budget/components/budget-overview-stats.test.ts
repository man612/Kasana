// @vitest-environment jsdom
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import { headerStats } from '../helpers';
import BudgetOverviewStats from './budget-overview-stats.vue';

it.each(['strip', 'drawer'] as const)(
  'renders signed IDR, stable stats order and overspent count in the %s layout',
  (placement) => {
    const overviewStats = headerStats({
      view: {
        header: { totalAssigned: 750, totalActivity: -500, totalAvailable: 250 },
        lines: [{ available: -13 }, { available: 250 }, { available: -7 }],
      } as Parameters<typeof headerStats>[0]['view'],
    });
    const formatBaseCurrency = (amount: number) => `Rp${amount}`;
    const view = mount(BudgetOverviewStats, {
      props: { placement, hasPool: placement === 'strip', overviewStats, formatBaseCurrency },
      global: {
        plugins: [
          createI18n({
            legacy: false,
            locale: 'en',
            messages: {
              en: {
                budgetPlans: {
                  tiles: {
                    assigned: 'Assigned',
                    spent: 'Spent',
                    available: 'Available',
                    overspent: 'Overspent',
                    overspentLines: '{count} lines',
                  },
                },
              },
            },
          }),
        ],
      },
    });

    const rows = view.findAll('dl > div');
    expect(rows).toHaveLength(4);
    expect(rows.map((row) => row.get('dt').text().split('·')[0]!.trim())).toEqual([
      'Assigned',
      'Spent',
      'Available',
      'Overspent',
    ]);
    expect(rows.map((row) => row.get('dd').text())).toEqual(['Rp750', 'Rp500', 'Rp250', 'Rp-20']);
    expect(rows[2]!.get('dd').classes()).toContain('text-app-income-color');
    expect(rows[3]!.get('dd').classes()).toContain('text-app-expense-color');
    expect(rows[3]!.text()).toContain('2 lines');
    expect(view.findAll('button').length).toBe(0);
    expect(view.get('dl').classes()).toContain(placement === 'strip' ? 'max-w-130' : 'gap-3');
    view.unmount();
  },
);
