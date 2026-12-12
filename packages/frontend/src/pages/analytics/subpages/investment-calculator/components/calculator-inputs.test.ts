import SelectField from '@/components/fields/select-field.vue';
import analyticsMessages from '@/i18n/locales/chunks/en/pages/analytics.json';
import { CUSTOM_INDICATOR_ID } from '@/pages/analytics/utils/market-indicators';
import { makePortfolioIndicatorId } from '@bt/shared/types';
import type { PortfolioAnnualizedReturnModel } from '@bt/shared/types/investments/portfolio-annualized-return.model';
import { type DOMWrapper, mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import CalculatorInputs from './calculator-inputs.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount.toFixed(2)}`,
    getCurrencySymbol: () => 'Rp',
  }),
}));

const portfolio = (portfolioId: string, annualizedReturn: number | null): PortfolioAnnualizedReturnModel => ({
  portfolioId,
  portfolioName: `Synthetic ${portfolioId}`,
  annualizedReturn,
  hasEnoughHistory: annualizedReturn !== null,
  startDate: annualizedReturn !== null ? '2024-01-01' : null,
  periodDays: annualizedReturn !== null ? 400 : 0,
  currencyCode: 'IDR',
});

class SyntheticResizeObserver implements ResizeObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
}
beforeEach(() => {
  vi.stubGlobal('ResizeObserver', SyntheticResizeObserver);
});
afterEach(() => {
  vi.unstubAllGlobals();
});

function render() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': analyticsMessages },
    missingWarn: false,
    fallbackWarn: false,
  });
  return mount(CalculatorInputs, {
    attachTo: document.body,
    props: {
      initialBalance: 15_000,
      monthlyContribution: 12_000,
      timeHorizonYears: 24,
      annualReturnRate: 10,
      annualInflationRate: 4,
      selectedPeriod: null,
      selectedIndicatorId: 'sp500',
      currentTotalBalance: 2500,
      portfolioReturns: [portfolio('waiting', null), portfolio('qualified', 12.125)],
    },
    global: {
      plugins: [i18n],
      stubs: {
        SelectField: true,
        Slider: {
          props: ['modelValue', 'min', 'max', 'step'],
          template:
            '<span data-synthetic-slider :data-value="modelValue" :data-min="min" :data-max="max" :data-step="step" />',
        },
      },
    },
  });
}

const popup = (): HTMLElement | null => document.querySelector('[data-state="open"][role="dialog"]');
const inputs = () => [...(popup()?.querySelectorAll<HTMLInputElement>('input[type="number"]') ?? [])];
const change = async (which: number, value: string) => {
  const input = inputs()[which]!;
  input.value = value;
  input.dispatchEvent(new Event('change', { bubbles: true }));
  await nextTick();
};

describe('investment calculator range settings', () => {
  it('retains the independent popovers, balance watch precedence and exact raw numeric intents', async () => {
    const f = render();
    try {
      const sliders: DOMWrapper<Element>[] = f.findAll('[data-synthetic-slider]');
      expect(sliders.map((slider) => slider.attributes('data-max'))).toEqual(['20000', '12000', '24', '15']);
      const triggers: DOMWrapper<HTMLButtonElement>[] = f.findAll<HTMLButtonElement>('button[aria-haspopup="dialog"]');
      expect(triggers).toHaveLength(3);
      const settings = async (trigger: DOMWrapper<HTMLButtonElement>) => {
        trigger.element.focus();
        trigger.element.click();
        await vi.waitFor(() => expect(inputs()).toHaveLength(2));
      };
      const dismiss = async (trigger: DOMWrapper<HTMLButtonElement>) => {
        popup()?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
        await vi.waitFor(() => expect(trigger.attributes('data-state')).toBe('closed'));
      };

      await settings(triggers[0]!);
      expect(inputs().map(({ step, min, value }) => [step, min, value])).toEqual([
        ['any', '0', '0'],
        ['any', '0', '20000'],
      ]);
      await change(0, '18000.5');
      expect(f.emitted('update:initialBalance')).toEqual([[18000.5]]);
      await f.setProps({ initialBalance: 18000.5 });
      const maximum = inputs()[1]!;
      maximum.focus();
      await change(1, '9000.75');
      expect(f.emitted('update:initialBalance')).toEqual([[18000.5], [9000.75]]);
      expect(inputs().map(({ value }) => value)).toEqual(['9000.75', '9000.75']);
      await f.setProps({ initialBalance: 9000.75, currentTotalBalance: 50_000 });
      expect(inputs()[1]).toBe(maximum);
      expect(document.activeElement).toBe(maximum);
      expect(inputs()[1]?.value).toBe('9000.75');
      expect(sliders[0]?.attributes('data-max')).toBe('9000.75');
      await dismiss(triggers[0]!);
      await vi.waitFor(() => expect(document.activeElement).toBe(triggers[0]?.element));

      await settings(triggers[1]!);
      expect(inputs().map(({ step, min, value }) => [step, min, value])).toEqual([
        ['any', '0', '0'],
        ['any', '0', '10000'],
      ]);
      await change(0, '-12');
      expect(f.emitted('update:monthlyContribution')).toBeUndefined();
      await change(1, '500.25');
      expect(f.emitted('update:monthlyContribution')).toEqual([[500.25]]);
      expect(f.emitted('update:initialBalance')).toHaveLength(2);
      await f.setProps({ monthlyContribution: 500.25 });
      expect(f.text()).toContain('IDR 500.25');
      expect(sliders[1]?.attributes('data-max')).toBe('500.25');
      await dismiss(triggers[1]!);

      await settings(triggers[2]!);
      expect(inputs().map(({ step, min, value }) => [step, min, value])).toEqual([
        ['1', '0', '0'],
        ['1', '1', '20'],
      ]);
      await change(0, '4');
      expect(f.emitted('update:timeHorizonYears')).toBeUndefined();
      await change(1, '0');
      expect(f.emitted('update:timeHorizonYears')).toEqual([[1]]);
      expect(inputs().map(({ value }) => value)).toEqual(['1', '1']);
      await f.setProps({ timeHorizonYears: 1 });
      expect(f.get('[data-testid="horizon-value"]').text()).toBe('1yr');
      expect(sliders[2]?.attributes('data-max')).toBe('1');
      await dismiss(triggers[2]!);

      const balance = f.get<HTMLInputElement>('input[type="number"]');
      balance.element.value = '';
      await balance.trigger('change');
      expect(f.emitted('update:initialBalance')).toEqual([[18000.5], [9000.75], [0]]);
      expect(f.emitted('update:annualReturnRate')).toBeUndefined();
    } finally {
      f.unmount();
    }
  });

  it('retains disabled history, precise portfolio and custom return intent ordering', async () => {
    const f = render();
    try {
      const select = f.getComponent(SelectField);
      const waiting = makePortfolioIndicatorId({ portfolioId: 'waiting' });
      const available = makePortfolioIndicatorId({ portfolioId: 'qualified' });
      expect(select.props()).toEqual(
        expect.objectContaining({
          values: expect.arrayContaining([
            expect.objectContaining({ id: waiting, disabled: true }),
            expect.objectContaining({ id: available }),
          ]),
        }),
      );
      select.vm.$emit('update:modelValue', { id: waiting, label: 'Pending', disabled: true });
      await nextTick();
      expect(f.emitted('update:selectedIndicatorId')).toBeUndefined();
      expect(f.emitted('update:annualReturnRate')).toBeUndefined();
      select.vm.$emit('update:modelValue', { id: available, label: 'Qualified' });
      expect(f.emitted('update:selectedIndicatorId')).toEqual([[available]]);
      expect(f.emitted('update:annualReturnRate')).toEqual([[12.125]]);
      select.vm.$emit('update:modelValue', { id: CUSTOM_INDICATOR_ID, label: 'Custom' });
      await f.setProps({ selectedIndicatorId: CUSTOM_INDICATOR_ID, annualReturnRate: 12.125 });
      expect(f.emitted('update:selectedIndicatorId')).toEqual([[available], [CUSTOM_INDICATOR_ID]]);
      expect(f.emitted('update:annualReturnRate')).toEqual([[12.125]]);
    } finally {
      f.unmount();
    }
  });
});
