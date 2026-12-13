// @vitest-environment jsdom
import { mount } from '@vue/test-utils';
import { expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import BalanceTrendHeadline from './balance-trend-headline.vue';

vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `Rp${value}`,
    formatCompactBaseCurrency: ({ amount }: { amount: number }) => `Rp${amount}`,
  }),
}));

it('keeps the visible headline, resize probes, and missing/zero/signed comparisons distinct', async () => {
  const view = mount(BalanceTrendHeadline, {
    props: {
      animatedBalance: 90,
      balanceTarget: 100,
      periodLabel: 'As of 12 December',
      balancesDiffAbsolute: null,
      balancesDiff: null,
      comparisonTone: 0,
    },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          messages: {
            en: { dashboard: { widgets: { balanceTrend: { vsPreviousPeriod: 'vs prior period' } } } },
          },
        }),
      ],
    },
  });

  expect(view.get('[data-testid="balance-trend-as-of"]').text()).toBe('As of 12 December');
  expect(view.html()).toContain('Rp90');
  expect(view.findAll('[aria-hidden="true"]').map((node) => node.text())).toEqual(['Rp100', 'Rp100']);
  expect(view.html()).not.toContain('vs prior period');

  await view.setProps({ balancesDiffAbsolute: 0 });
  expect(view.text()).toContain('vs prior period');
  expect(view.get('.text-muted-foreground.sm\\:text-right').text()).toContain('Rp0');
  expect(view.text()).not.toContain('%');

  await view.setProps({ balancesDiffAbsolute: 5, balancesDiff: 12, comparisonTone: -1 });
  expect(view.get('.text-app-expense-color.sm\\:text-right').text()).toContain('+Rp5');
  expect(view.get('.bg-app-expense-color\\/15').text()).toBe('+12%');
  view.unmount();
});
