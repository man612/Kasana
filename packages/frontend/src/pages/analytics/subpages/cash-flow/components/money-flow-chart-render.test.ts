import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import { DEFICIT_NODE_ID, type MoneyFlow } from '../utils/build-money-flow';
import MoneyFlowChart from './money-flow-chart.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `IDR ${value}`,
    formatCompactAmount: (value: number) => String(value),
  }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { ref } = await import('vue');
  return { useDateLocale: () => ({ locale: ref('en-US') }) };
});
vi.mock('@/stores/currencies', async () => {
  const { reactive, ref } = await import('vue');
  return { useCurrenciesStore: () => reactive({ baseCurrency: ref({ currency: { code: 'IDR' } }) }) };
});

const food = {
  id: 'other',
  name: '',
  value: 50,
  share: 5 / 12,
  parentName: 'Food',
  children: [{ id: 'bread', name: 'Bread', value: 50, share: 5 / 12 }],
};
const bills = {
  id: 'other',
  name: '',
  value: 70,
  share: 7 / 12,
  parentName: 'Bills',
  children: [{ id: 'power', name: 'Power', value: 70, share: 7 / 12 }],
};

const flow: MoneyFlow = {
  income: 100,
  expenses: 120,
  taxes: 10,
  savings: 20,
  deficit: 50,
  net: -30,
  sources: [
    { id: 'salary', name: 'Salary', value: 100, share: 1 },
    { id: DEFICIT_NODE_ID, name: '', value: 50, share: 0.5 },
  ],
  expenseNodes: [food, bills],
  expenseGroups: [
    { id: 'food', name: 'Food', value: 50, share: 5 / 12, color: '#f00', leaves: [food] },
    { id: 'bills', name: 'Bills', value: 70, share: 7 / 12, color: '#00f', leaves: [bills] },
  ],
  taxNodes: [{ id: 'tax', name: 'Tax', value: 10, share: 1 }],
  savingsNodes: [{ id: 'fund', name: 'Fund', value: 20, share: 1 }],
};

beforeEach(() => vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null));
afterEach(() => {
  document.body.replaceChildren();
  vi.restoreAllMocks();
});

const mountChart = () =>
  mount(MoneyFlowChart, {
    attachTo: document.body,
    props: { flow },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            'en-US': {
              analytics: {
                cashFlow: {
                  expenses: 'Expenses',
                  composition: {
                    amount: 'Amount',
                    deficitBoth: 'Overspent {overspend}; invested {invested}.',
                    incomePlusDeficit: 'Income plus deficit',
                    savings: 'Savings',
                    taxes: 'Taxes',
                  },
                },
              },
            },
          },
        }),
      ],
    },
  });

describe('money-flow chart actual Sankey rendering', () => {
  it('retains grouped link ordering and scopes repeated leaves, including the original hover semantics', async () => {
    const view = mountChart();
    const original = JSON.stringify(flow);
    try {
      const svg = view.get('svg');
      Object.defineProperty(svg.element.parentElement, 'clientWidth', { value: 1000 });
      await view.setProps({ flow: { ...flow } });
      expect(svg.attributes('viewBox')).toBe('0 0 1000 400');
      expect(svg.element.children).toHaveLength(3);
      const paths = svg.findAll('path[data-ends]');
      const ends = paths.map((path) => path.attributes('data-ends'));
      expect(ends).toEqual([
        'source:salary hub',
        'source:deficit hub',
        'hub mid:taxes',
        'hub mid:expenses',
        'hub mid:savings',
        'mid:expenses group:food',
        'group:food group:food>other',
        'mid:expenses group:bills',
        'group:bills group:bills>other',
        'mid:savings mid:savings>fund',
      ]);
      expect(svg.element.children[1]?.children).toHaveLength(11);
      expect(paths.every((path) => path.attributes('d')?.startsWith('M'))).toBe(true);

      const tooltip = view.get('.pointer-events-none.absolute');
      const nodeLayer = svg.element.children[1]!;
      const deficit = nodeLayer.children[1]!;
      deficit.dispatchEvent(new MouseEvent('mouseenter'));
      await view.vm.$nextTick();
      expect(tooltip.isVisible()).toBe(true);
      expect(tooltip.text()).toContain('IDR 50');
      expect(tooltip.text()).toContain('Overspent IDR 30; invested IDR 20.');
      expect(paths.map((path) => path.attributes('fill-opacity'))).toEqual(
        ends.map((link) => (link === 'source:deficit hub' ? '0.45' : '0.06')),
      );

      deficit.dispatchEvent(new MouseEvent('mouseleave'));
      await view.vm.$nextTick();
      expect(tooltip.isVisible()).toBe(false);
      expect(paths.every((path) => path.attributes('fill-opacity') === path.attributes('data-opacity'))).toBe(true);

      const foodLink = paths[6]!;
      await foodLink.trigger('mouseenter');
      expect(tooltip.text()).toContain('Food → ');
      expect(tooltip.text()).toContain('IDR 50');
      expect(paths[8]!.attributes('fill-opacity')).toBe('0.06');
      expect(foodLink.attributes('fill-opacity')).toBe('0.45');
      await foodLink.trigger('click');
      expect(tooltip.isVisible()).toBe(true);
      expect(view.emitted('select-period')).toBeUndefined();
      await foodLink.trigger('mouseleave');
      expect(tooltip.isVisible()).toBe(false);
      expect(JSON.stringify(flow)).toBe(original);
    } finally {
      view.unmount();
    }
  });

  it('rebuilds one SVG frame when switching from grouped to flat labels', async () => {
    const view = mountChart();
    try {
      const svg = view.get('svg');
      Object.defineProperty(svg.element.parentElement, 'clientWidth', { value: 980 });
      await view.setProps({ flow: { ...flow } });
      const oldLink = svg.get('path[data-ends="group:food group:food>other"]').element;
      await view.setProps({
        flow: {
          ...flow,
          expenseGroups: [],
          expenseNodes: [
            { ...food, id: 'food', name: 'Food' },
            { ...bills, id: 'bills', name: 'Bills' },
          ],
        },
      });
      expect(oldLink.isConnected).toBe(false);
      expect(svg.element.children).toHaveLength(3);
      expect(svg.findAll('path[data-ends]')).toHaveLength(8);
      expect(svg.find('path[data-ends="mid:expenses mid:expenses>food"]').exists()).toBe(true);
      expect(svg.find('path[data-ends="mid:expenses mid:expenses>bills"]').exists()).toBe(true);
      expect(svg.findAll('path[data-ends*="group:"]')).toHaveLength(0);
    } finally {
      view.unmount();
    }
  });
});
