// @vitest-environment jsdom
import { buildFirePlan } from '@/composable/fire/build-fire-plan';
import { resolveFireSettings } from '@/composable/fire/resolve-fire-settings';
import analyticsMessages from '@/i18n/locales/chunks/en/pages/analytics.json';
import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import FireHero from './fire-hero.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatWholeBaseCurrency: (value: number) =>
      new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 }).format(value),
  }),
}));
vi.mock('@/composable/use-date-locale', () => ({
  useDateLocale: () => ({ format: (_date: Date, _pattern: string) => 'Test month' }),
}));

const settings = resolveFireSettings({
  fire: { annualSpendingOverride: 25_000, includeVentures: true, includeVehicles: false, includeLoans: false },
  portfolioReturns: [],
});
const seed = buildFirePlan({
  settings,
  history: undefined,
  cashFlowPeriods: [],
  filteredCashFlowPeriods: [],
  ventureContributions: [],
  hasOwnedAccounts: true,
  isLoading: false,
  now: new Date(2026, 5, 20),
});
const plan = {
  ...seed,
  status: 'ready' as const,
  eta: { months: 36, date: new Date(2029, 5, 20), ageAtDate: null },
  inputs: { ...seed.inputs, spending: 25_000, spendingIsAuto: true, contribution: -250, contributionIsAuto: false },
};
const render = () =>
  mount(FireHero, {
    props: { plan, settings, targetName: 'FIRE' },
    attachTo: document.body,
    slots: { pace: '<span>Unchanged pace slot</span>' },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          messages: { 'en-US': analyticsMessages },
          fallbackWarn: false,
          missingWarn: false,
        }),
      ],
      stubs: { DesktopOnlyTooltip: { props: ['content'], template: '<span :data-tip="content"><slot /></span>' } },
    },
  });

describe('FIRE hero plan basis', () => {
  it('preserves source order, toggle vs fixed accessibility, and exact native intents without local settings changes', async () => {
    const view = render();
    try {
      expect(view.get('[data-testid="fire-eta"]').text()).toContain('3');
      expect(view.text()).toContain('Unchanged pace slot');
      expect(view.text()).toContain('Spending: $25,000');
      expect(view.text()).toContain('Saving: -$250');
      expect(view.text().match(/Auto/g)).toHaveLength(1);
      const labels = () =>
        view.findAll('[aria-pressed], [role="img"]').map((el) => [el.element.tagName, el.attributes('aria-label')]);
      expect(labels()).toEqual([
        ['BUTTON', 'Ventures'],
        ['BUTTON', 'Vehicles'],
        ['BUTTON', 'Loans'],
        ['SPAN', 'Cash & bank accounts'],
        ['SPAN', 'Investment portfolios'],
      ]);
      expect(view.get('[role="img"][aria-label="Cash & bank accounts"]').element.parentElement?.dataset.tip).toBe(
        'Cash & bank accounts · Always counted',
      );

      const [spending, saving] = view.findAll('button:not([aria-pressed])');
      expect(spending?.text()).toContain('$25,000');
      expect(saving?.text()).toContain('-$250');
      await spending!.trigger('click');
      await saving!.trigger('click');
      expect(view.emitted('focusField')).toEqual([['spending'], ['contribution']]);

      const vehicles = view.get<HTMLButtonElement>('button[aria-label="Vehicles"]');
      expect(vehicles.attributes('aria-pressed')).toBe('false');
      vehicles.element.focus();
      await vehicles.trigger('click');
      expect(view.emitted('toggleSource')).toEqual([['includeVehicles']]);
      expect(vehicles.attributes('aria-pressed')).toBe('false');
      expect(document.activeElement).toBe(vehicles.element);

      await view.setProps({
        settings: { ...settings, includeVehicles: true },
        plan: {
          ...plan,
          status: 'reached',
          reached: { monthlyIncome: 875, pctOfSpending: null },
          inputs: { ...plan.inputs, spending: null, spendingIsAuto: false, contribution: 0, contributionIsAuto: true },
        },
      });
      expect(view.get('button[aria-label="Vehicles"]').element).toBe(vehicles.element);
      expect(document.activeElement).toBe(vehicles.element);
      expect(vehicles.attributes('aria-pressed')).toBe('true');
      expect(view.text()).toContain('Spending: —');
      expect(view.text()).toContain('Saving: $0');
      expect(view.text().match(/Auto/g)).toHaveLength(1);
      expect(view.find('[data-testid="fire-eta"]').exists()).toBe(false);
      expect(view.text()).not.toContain('Unchanged pace slot');
      expect(view.emitted('toggleSource')).toEqual([['includeVehicles']]);
    } finally {
      view.unmount();
    }
  });
});
