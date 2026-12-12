// @vitest-environment jsdom
import german from '@/i18n/locales/chunks/de/pages/budget-plans.json';
import english from '@/i18n/locales/chunks/en/pages/budget-plans.json';
import type { BudgetSuggestionContext } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import SuggestionWizard from './suggestion-wizard.vue';

const { loadBudgetSuggestionContext } = vi.hoisted(() => ({
  loadBudgetSuggestionContext: vi.fn<(input: { accountIds: string[] }) => Promise<BudgetSuggestionContext>>(),
}));
vi.mock('@/api/budget-plans', () => ({ loadBudgetSuggestionContext }));
vi.mock('@/stores/categories/categories', async () => {
  const { reactive, ref } = await import('vue');
  return {
    useCategoriesStore: () =>
      reactive({
        categoriesMap: ref({ power: { name: 'Power' }, groceries: { name: 'Groceries' } }),
      }),
  };
});
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({ formatBaseCurrency: (amount: number) => `Rp ${amount}` }),
}));

const mountWizard = (context: BudgetSuggestionContext) => {
  loadBudgetSuggestionContext.mockResolvedValue(context);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: { en: english, de: german },
  });
  const view = mount(SuggestionWizard, {
    attachTo: document.body,
    props: { accountIds: ['synthetic-account'], submitLabel: 'Create starting lines', isSubmitting: false },
    global: {
      plugins: [i18n, [VueQueryPlugin, { queryClient: client }]],
      stubs: { ResponsiveTooltip: { template: '<slot />' }, CategoryCircle: true },
    },
  });
  const step = () => view.get('button[aria-current="step"]').attributes('aria-label');
  const stepLabels = () => view.findAll('fieldset button[aria-label]').map((button) => button.attributes('aria-label'));
  const button = (label: string) => {
    const match = view.findAll<HTMLButtonElement>('button').find((el) => el.text() === label);
    if (!match) throw new Error(`No native button labeled ${label}`);
    return match;
  };
  const nativeDialogButton = (label: string) => {
    const match = Array.from(document.querySelectorAll<HTMLButtonElement>('[role="alertdialog"] button')).find(
      (el) => el.textContent?.trim() === label,
    );
    if (!match) throw new Error(`No alert dialog button labeled ${label}`);
    return match;
  };
  return {
    view,
    i18n,
    step,
    stepLabels,
    button,
    nativeDialogButton,
    dispose() {
      view.unmount();
      client.clear();
    },
  };
};

beforeEach(() => loadBudgetSuggestionContext.mockReset());

describe('Budget suggestion wizard presentation and submit contract', () => {
  it('keeps fresh-start step order and already-entered answers through back-navigation and locale changes', async () => {
    const w = mountWizard({
      hasHistory: false,
      categories: [
        { id: 'power', monthlyAvg: null },
        { id: 'missing', monthlyAvg: null },
        { id: 'groceries', monthlyAvg: null },
      ],
    });
    try {
      await vi.waitFor(() => expect(w.step()).toBe('Home'));
      expect(w.stepLabels()).toEqual(['Home', 'Lifestyle', 'Focus', 'Detail']);
      expect(w.view.get('button[aria-label="Detail"]').attributes('disabled')).toBeDefined();
      expect(loadBudgetSuggestionContext).toHaveBeenCalledExactlyOnceWith({ accountIds: ['synthetic-account'] });
      const rent = w.button('Renting');
      expect(rent.find('svg.lucide-key-round').exists()).toBe(true);
      rent.element.focus();
      await rent.trigger('click');
      w.i18n.global.locale.value = 'de';
      await nextTick();
      expect(w.button('Zur Miete').element).toBe(rent.element);
      expect(w.button('Zur Miete').attributes('aria-pressed')).toBe('true');
      expect(document.activeElement).toBe(rent.element);
      w.i18n.global.locale.value = 'en';
      await nextTick();

      await w.button('Bike or walk').trigger('click');
      await w.button('Next').trigger('click');
      expect(w.step()).toBe('Lifestyle');
      expect(w.view.find('button[role="switch"]').attributes('aria-checked')).toBe('false');
      expect(w.view.findAll('button').some((b) => b.text() === 'Dog')).toBe(false);
      await w.view.get('button[role="switch"]').trigger('click');
      await w.button('Cat').trigger('click');
      await w.button('Often').trigger('click');
      await w.button('A few').trigger('click');
      await w.view.get('button[aria-label="Home"]').trigger('click');
      expect(w.button('Renting').attributes('aria-pressed')).toBe('true');
      expect(w.button('Bike or walk').attributes('aria-pressed')).toBe('true');
      await w.button('Next').trigger('click');
      expect(w.button('Cat').attributes('aria-pressed')).toBe('true');
      expect(w.button('Often').attributes('aria-pressed')).toBe('true');
      expect(w.button('A few').attributes('aria-pressed')).toBe('true');

      await w.button('Next').trigger('click');
      expect(w.step()).toBe('Focus');
      expect(w.view.findAll('button[aria-pressed]').map((tile) => tile.text())).toEqual(['Power', 'Groceries']);
      await w.button('Groceries').trigger('click');
      await w.button('Power').trigger('click');
      await w.button('Next').trigger('click');
      expect(w.step()).toBe('Detail');
      expect(w.button('Balanced10–12 lines').attributes('aria-pressed')).toBe('true');
      await w.button('DetailedUp to 20 lines').trigger('click');
      expect(w.view.emitted('submit')).toBeUndefined();
      await w.button('Create starting lines').trigger('click');
      expect(w.view.emitted('submit')).toStrictEqual([
        [
          {
            detail: 'detailed',
            focusCategoryIds: ['groceries', 'power'],
            housing: 'rent',
            transport: 'bikeWalk',
            pets: 'cat',
            eatsOut: 'often',
            subscriptions: 'few',
          },
        ],
      ]);
      expect(loadBudgetSuggestionContext).toHaveBeenCalledTimes(1);
    } finally {
      w.dispose();
    }
  });

  it('starts at focus with history, preserves zero and absent spending hints, and skips an unavailable focus step', async () => {
    const w = mountWizard({
      hasHistory: true,
      categories: [
        { id: 'power', monthlyAvg: 0 },
        { id: 'missing', monthlyAvg: 75 },
        { id: 'groceries', monthlyAvg: null },
      ],
    });
    try {
      await vi.waitFor(() => expect(w.step()).toBe('Focus'));
      expect(w.stepLabels()).toEqual(['Focus', 'Detail']);
      expect(w.view.findAll('button[aria-pressed]').map((tile) => tile.text())).toEqual(['PowerRp 0/mo', 'Groceries']);
      await w.button('Back').trigger('click');
      expect(w.view.emitted('back')).toStrictEqual([[]]);
      expect(w.view.emitted('submit')).toBeUndefined();

      loadBudgetSuggestionContext.mockResolvedValue({
        hasHistory: true,
        categories: [{ id: 'missing', monthlyAvg: 1 }],
      });
      await w.view.setProps({ accountIds: ['another-synthetic'] });
      await vi.waitFor(() => expect(w.step()).toBe('Detail'));
      expect(w.stepLabels()).toEqual(['Detail']);
      expect(w.button('Balanced10–12 lines').attributes('aria-pressed')).toBe('true');
      await w.button('Create starting lines').trigger('click');
      expect(w.view.emitted('submit')).toStrictEqual([
        [
          {
            detail: 'balanced',
            focusCategoryIds: [],
            housing: undefined,
            transport: undefined,
            pets: undefined,
            eatsOut: undefined,
            subscriptions: undefined,
          },
        ],
      ]);
      expect(loadBudgetSuggestionContext.mock.calls).toEqual([
        [{ accountIds: ['synthetic-account'] }],
        [{ accountIds: ['another-synthetic'] }],
      ]);
    } finally {
      w.dispose();
    }
  });

  it('never submits default lines until explicit real alert confirmation, then sends no answers', async () => {
    const w = mountWizard({ hasHistory: false, categories: [] });
    try {
      await vi.waitFor(() => expect(w.step()).toBe('Home'));
      await w.button('Renting').trigger('click');
      await w.button('Use defaults').trigger('click');
      await vi.waitFor(() => expect(w.nativeDialogButton('Keep answering')).toBeInstanceOf(HTMLButtonElement));
      expect(w.view.emitted('submit')).toBeUndefined();
      w.nativeDialogButton('Keep answering').click();
      await vi.waitFor(() => expect(document.querySelector('[role="alertdialog"]')).toBeNull());
      expect(w.button('Renting').attributes('aria-pressed')).toBe('true');
      expect(w.view.emitted('submit')).toBeUndefined();
      await w.button('Use defaults').trigger('click');
      await vi.waitFor(() => expect(w.nativeDialogButton('Use defaults')).toBeInstanceOf(HTMLButtonElement));
      w.nativeDialogButton('Use defaults').click();
      await vi.waitFor(() => expect(w.view.emitted('submit')).toStrictEqual([[]]));
      expect(loadBudgetSuggestionContext).toHaveBeenCalledTimes(1);
    } finally {
      w.dispose();
    }
  });
});
