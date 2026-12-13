// @vitest-environment jsdom
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import { headerStats } from '../helpers';
import BudgetOverviewStats from './budget-overview-stats.vue';

it.each([
  { placement: 'strip', hasPool: true, layout: 'with pool' },
  { placement: 'strip', hasPool: false, layout: 'without pool' },
  { placement: 'drawer', hasPool: false, layout: 'mobile' },
] as const)(
  'renders signed IDR, stable order and the original count placement in $placement ($layout)',
  async ({ placement, hasPool }) => {
    const overviewStats = headerStats({
      view: {
        header: { totalAssigned: 750, totalActivity: -500, totalAvailable: 250 },
        lines: [{ available: -13 }, { available: 250 }, { available: -7 }],
      } as Parameters<typeof headerStats>[0]['view'],
    });
    const formatBaseCurrency = (amount: number) => `Rp${amount}`;
    const view = mount(BudgetOverviewStats, {
      props: { placement, hasPool, overviewStats, formatBaseCurrency },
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
    try {
      const list = view.get('dl');
      expect(list.classes()).toContain(placement === 'strip' ? (hasPool ? 'max-w-130' : 'divide-x') : 'gap-3');
      const overspentRow = rows[3]!;
      expect(overspentRow.get('dt').text().includes('2 lines')).toBe(placement === 'strip');
      expect(overspentRow.findAll('dd').map((value) => value.text())).toEqual(
        placement === 'strip' ? ['Rp-20'] : ['Rp-20', '2 lines'],
      );
      expect(rows[0]!.get('dd').classes()).toContain(placement === 'strip' && hasPool ? 'text-sm' : 'text-lg');
      expect(view.findAll('button')).toHaveLength(0);

      const originalList = list.element;
      if (placement === 'strip') {
        await view.setProps({ hasPool: !hasPool });
        expect(view.get('dl').element).toBe(originalList);
      }
      await view.setProps({ placement: placement === 'strip' ? 'drawer' : 'strip' });
      expect(view.get('dl').element).not.toBe(originalList);
      expect(view.findAll('dl > div > dd').at(0)?.text()).toBe('Rp750');
    } finally {
      view.unmount();
    }
  },
);
