import { buildFirePlan } from '@/composable/fire/build-fire-plan';
import { resolveFireSettings } from '@/composable/fire/resolve-fire-settings';
import analyticsMessages from '@/i18n/locales/chunks/en/pages/analytics.json';
import { CUSTOM_INDICATOR_ID } from '@/pages/analytics/utils/market-indicators';
import { FIRE_DEFAULTS, FIRE_LIMITS, type FireSettings } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { defineComponent } from 'vue';
import { createI18n } from 'vue-i18n';

import FireAssumptions from './fire-assumptions.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `IDR ${value}`,
    getCurrencySymbol: () => 'Rp',
  }),
}));
vi.mock('@/stores/accounts', async () => {
  const { reactive, ref } = await import('vue');
  return { useAccountsStore: () => reactive({ accounts: ref([]) }) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { reactive, ref } = await import('vue');
  return { useCategoriesStore: () => reactive({ formattedCategories: ref([]) }) };
});

const periods = ['03', '04', '05'].map((month, i) => ({
  periodStart: `2026-${month}-01`,
  periodEnd: `2026-${month}-28`,
  income: 100 + i,
  expenses: 50 + i,
  netFlow: 50,
}));
const createSettings = (fire: FireSettings) => resolveFireSettings({ fire, portfolioReturns: [] });
const createPlan = (settings: ReturnType<typeof createSettings>) =>
  buildFirePlan({
    settings,
    history: undefined,
    cashFlowPeriods: periods,
    filteredCashFlowPeriods: periods,
    ventureContributions: [],
    hasOwnedAccounts: true,
    isLoading: false,
    now: new Date(2026, 5, 20),
  });

// A representative two-event child. Numeric input and tabs use their actual implementations.
const ReturnControls = defineComponent({
  inheritAttrs: false,
  emits: {
    'update:indicator-id': (id: string) => Boolean(id),
    'update:rate': (rate: number) => Number.isFinite(rate),
  },
  setup(_props, { emit }) {
    return {
      chooseCustom() {
        emit('update:indicator-id', CUSTOM_INDICATOR_ID);
        emit('update:rate', 99);
      },
      choosePreset() {
        emit('update:indicator-id', FIRE_DEFAULTS.returnIndicatorId);
        emit('update:rate', 7);
      },
    };
  },
  template: '<button @click="chooseCustom">Choose custom</button><button @click="choosePreset">Choose preset</button>',
});

const panelKey = 'fire:assumptions-open-sections';

function render(initial: FireSettings = {}) {
  const localSections = localStorage.getItem(panelKey);
  localStorage.setItem(panelKey, JSON.stringify({ more: true }));
  const settings = createSettings(initial);
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': analyticsMessages },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(FireAssumptions, {
    props: { modelValue: initial, settings, plan: createPlan(settings) },
    global: {
      plugins: [i18n],
      stubs: {
        AnnualReturnField: ReturnControls,
        RouterLink: { template: '<a><slot /></a>' },
        CategoryMultiSelectField: true,
        HintIcon: true,
        ResponsiveTooltip: { template: '<span><slot /></span>' },
      },
    },
  });
  const number = (label: string) =>
    wrapper.get<HTMLInputElement>(`.input-field[aria-label="${label}"] input, input[placeholder="${label}"]`);
  const commits = () => wrapper.emitted<[FireSettings]>('update:modelValue') ?? [];
  return {
    wrapper,
    number,
    commits,
    async readBack(modelValue: FireSettings) {
      const nextSettings = createSettings(modelValue);
      await wrapper.setProps({ modelValue, settings: nextSettings, plan: createPlan(nextSettings) });
    },
    cleanup() {
      wrapper.unmount();
      if (localSections === null) localStorage.removeItem(panelKey);
      else localStorage.setItem(panelKey, localSections);
    },
  };
}

describe('FIRE assumptions authored numeric edits', () => {
  it('shows the derived seed, preserves explicit zero and signed contribution, and does not emit invalid values while typing', async () => {
    const f = render();
    try {
      const spending = f.number('Yearly spending in retirement');
      const contribution = f.number('Monthly contribution');
      expect(spending.element.value).toBe('612');
      expect(contribution.element.value).toBe('50');
      expect(f.commits()).toEqual([]);

      await spending.setValue('0');
      expect(f.commits()).toEqual([[{ annualSpendingOverride: 0 }]]);
      await f.readBack({ annualSpendingOverride: 0 });
      expect(spending.element.value).toBe('0');

      await contribution.setValue('-42.75');
      expect(f.commits().at(-1)).toEqual([{ annualSpendingOverride: 0, monthlyContributionOverride: -42.75 }]);
      await contribution.setValue('');
      expect(f.commits()).toHaveLength(2);
      await contribution.trigger('blur');
      expect(f.commits().at(-1)).toEqual([{ annualSpendingOverride: 0, monthlyContributionOverride: null }]);
    } finally {
      f.cleanup();
    }
  });

  it('preserves preset selection, custom limit clamp and clear-to-default semantics without premature autosave', async () => {
    const f = render({ withdrawalRatePct: FIRE_DEFAULTS.withdrawalRatePct });
    try {
      const custom = f.wrapper.findAll('button').find((button) => button.text() === 'Custom');
      if (!custom) throw new Error('Expected the custom withdrawal control');
      await custom.trigger('click');
      expect(f.commits()).toEqual([]);
      const withdrawal = f.number('Withdrawal rate');
      await withdrawal.setValue('12.25');
      expect(withdrawal.element.value).toBe('12.25');
      expect(f.commits()).toEqual([]);
      await withdrawal.trigger('blur');
      expect(f.commits()).toEqual([[{ withdrawalRatePct: FIRE_LIMITS.withdrawalRatePct.max }]]);
      await f.readBack({ withdrawalRatePct: FIRE_LIMITS.withdrawalRatePct.max });
      await withdrawal.setValue('');
      expect(f.commits()).toHaveLength(1);
      await withdrawal.trigger('blur');
      expect(f.commits().at(-1)).toEqual([{ withdrawalRatePct: FIRE_DEFAULTS.withdrawalRatePct }]);
      await f.readBack({ withdrawalRatePct: FIRE_DEFAULTS.withdrawalRatePct });
      const preset = f.wrapper.findAll('button').find((button) => button.text() === '3.5%');
      if (!preset) throw new Error('Expected the 3.5% preset');
      await preset.trigger('click');
      expect(f.commits().at(-1)).toEqual([{ withdrawalRatePct: 3.5 }]);
    } finally {
      f.cleanup();
    }
  });

  it('retains integer coercion on blur and merges same-tick indicator/rate intents through the owner', async () => {
    const f = render({ annualSpendingOverride: 177.25 });
    try {
      const birth = f.number('e.g. 1990');
      await birth.setValue('1985.6');
      expect(birth.element.value).toBe('1985.6');
      expect(f.commits()).toHaveLength(0);
      await birth.trigger('blur');
      expect(f.commits().at(-1)).toEqual([{ annualSpendingOverride: 177.25, birthYear: 1986 }]);
      const custom = f.wrapper.findAll('button').find((button) => button.text() === 'Choose custom');
      if (!custom) throw new Error('Expected the scripted same-tick return control');
      await custom.trigger('click');
      expect(f.commits()).toHaveLength(3);
      expect(f.commits().at(-1)).toEqual([
        {
          annualSpendingOverride: 177.25,
          birthYear: 1986,
          returnIndicatorId: CUSTOM_INDICATOR_ID,
          customReturnPct: FIRE_LIMITS.customReturnPct.max,
        },
      ]);
      const preset = f.wrapper.findAll('button').find((button) => button.text() === 'Choose preset');
      if (!preset) throw new Error('Expected the scripted return preset control');
      await preset.trigger('click');
      expect(f.commits()).toHaveLength(4);
      expect(f.commits().at(-1)?.[0]).toMatchObject({
        returnIndicatorId: FIRE_DEFAULTS.returnIndicatorId,
        customReturnPct: FIRE_LIMITS.customReturnPct.max,
      });
    } finally {
      f.cleanup();
    }
  });
});
