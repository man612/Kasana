import { ChartTooltipRow } from '@/components/common/charts/chart-tooltip';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ref as vueRef } from 'vue';
import { createI18n } from 'vue-i18n';

import { DEFICIT_NODE_ID, type MoneyFlow } from '../utils/build-money-flow';
import MoneyFlowChart from './money-flow-chart.vue';

const chartCurrency = vueRef('IDR');

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `${chartCurrency.value} ${value}`,
    formatCompactAmount: (value: number, code: string) => (code === 'IDR' ? String(value) : `${code} ${value}`),
  }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { ref } = await import('vue');
  return { useDateLocale: () => ({ locale: ref('en-US') }) };
});
vi.mock('@/stores/currencies', async () => {
  const { reactive, computed } = await import('vue');
  return {
    useCurrenciesStore: () => reactive({ baseCurrency: computed(() => ({ currency: { code: chartCurrency.value } })) }),
  };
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

beforeEach(() => {
  chartCurrency.value = 'IDR';
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);
});
afterEach(() => {
  document.body.replaceChildren();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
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
                    andMore: 'Another {count}',
                    other: 'Other',
                    shareOfExpenses: 'Share of expenses',
                    shareOfIncome: 'Share of income',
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

  it('retains exact Sankey positions and link order on observer resize and the currency watcher', async () => {
    class ChartObserver {
      static instances: ChartObserver[] = [];
      readonly observe = vi.fn<ResizeObserver['observe']>();
      readonly unobserve = vi.fn<ResizeObserver['unobserve']>();
      readonly disconnect = vi.fn<ResizeObserver['disconnect']>();
      constructor(private readonly callback: ResizeObserverCallback) {
        ChartObserver.instances.push(this);
      }
      redraw() {
        this.callback([], this);
      }
    }
    vi.stubGlobal('ResizeObserver', ChartObserver);
    const view = mountChart();
    let observer: ChartObserver | undefined;
    try {
      const svg = view.get('svg');
      const container = svg.element.parentElement;
      if (!container) throw new Error('Missing actual chart container');
      const size = { width: 1074 };
      Object.defineProperty(container, 'clientWidth', { get: () => size.width });
      await vi.waitFor(() => {
        observer = ChartObserver.instances.find((candidate) =>
          candidate.observe.mock.calls.some(([target]) => target === container),
        );
        expect(observer).toBeDefined();
      });
      if (!observer) throw new Error('No chart observer');
      observer.redraw();

      const link = () => svg.get('[data-ends="source:salary hub"]');
      const nodeRects = () => [...svg.element.children[1]!.children];
      const linkOrder = () => svg.findAll('path[data-ends]').map((item) => item.attributes('data-ends'));
      expect(svg.attributes('viewBox')).toBe('0 0 1074 400');
      expect(nodeRects().map((node) => Number(node.getAttribute('x')))).toEqual([
        0, 0, 240, 384, 384, 384, 614, 812, 614, 812, 812,
      ]);
      // Four ordered slots leave 364 plot pixels. Salary is 100/150 of the hub.
      const salaryHeight = 100 * (364 / 150);
      expect(link().attributes('d')).toBe(
        `M12 0 C 126 0, 126 0, 240 0 L 240 ${salaryHeight} C 126 ${salaryHeight}, 126 ${salaryHeight}, 12 ${salaryHeight} Z`,
      );
      expect(Number(nodeRects()[6]?.getAttribute('y'))).toBeCloseTo(Number(nodeRects()[7]?.getAttribute('y')));
      const originalLink = link().element;
      const order = linkOrder();

      size.width = 390;
      observer.redraw();
      expect(originalLink.isConnected).toBe(false);
      expect(svg.attributes('viewBox')).toBe('0 0 390 400');
      expect(linkOrder()).toEqual(order);
      expect(Number(nodeRects()[2]?.getAttribute('x'))).toBeCloseTo(73.8);
      expect(Number(nodeRects()[7]?.getAttribute('x'))).toBe(258);
      expect(Number(nodeRects()[6]?.getAttribute('y'))).toBeCloseTo(Number(nodeRects()[7]?.getAttribute('y')));
      const narrowLink = link().element;
      const narrowPath = link().attributes('d');

      chartCurrency.value = 'USD';
      await view.vm.$nextTick();
      expect(narrowLink.isConnected).toBe(false);
      expect(link().attributes('d')).toBe(narrowPath);
      expect(linkOrder()).toEqual(order);
      expect(svg.text()).toContain('USD 10');
      await link().trigger('mouseenter');
      expect(view.get('.pointer-events-none.absolute').text()).toContain('USD 100');
      await link().trigger('mouseleave');
      expect(view.get('.pointer-events-none.absolute').isVisible()).toBe(false);
      expect(observer.disconnect).not.toHaveBeenCalled();
    } finally {
      view.unmount();
      if (observer) expect(observer.disconnect).toHaveBeenCalledTimes(1);
    }
  });

  it('centers a root over its two distinct leaf slots without absorbing their gap or changing layer order', async () => {
    const view = mountChart();
    try {
      const svg = view.get('svg');
      Object.defineProperty(svg.element.parentElement, 'clientWidth', { value: 1074 });
      const bread = { id: 'bread', name: 'Bread', parentName: 'Food', value: 30, share: 1 / 4 };
      const pastry = { id: 'pastry', name: 'Pastry', parentName: 'Food', value: 20, share: 1 / 6 };
      await view.setProps({
        flow: {
          ...flow,
          expenseNodes: [bread, pastry, bills],
          expenseGroups: [{ ...flow.expenseGroups[0]!, leaves: [bread, pastry] }, flow.expenseGroups[1]!],
        },
      });
      const nodeLayer = svg.element.children[1]!;
      const group = nodeLayer.children[6]!;
      const first = nodeLayer.children[7]!;
      const last = nodeLayer.children[8]!;
      const attr = (element: Element, name: string) => Number(element.getAttribute(name));
      expect(attr(last, 'y') - attr(first, 'y') - attr(first, 'height')).toBeCloseTo(12);
      expect(attr(group, 'height')).toBeCloseTo(attr(first, 'height') + attr(last, 'height'));
      expect(attr(group, 'y') + attr(group, 'height') / 2).toBeCloseTo(
        (attr(first, 'y') + attr(last, 'y') + attr(last, 'height')) / 2,
      );
      expect(svg.findAll('path[data-ends^="group:food"]').map((link) => link.attributes('data-ends'))).toEqual([
        'group:food group:food>bread',
        'group:food group:food>pastry',
      ]);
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

it('preserves grouped tooltip cap, inherited dots, and tax split row order without changing geometry', async () => {
  const view = mountChart();
  try {
    const svg = view.get('svg');
    Object.defineProperty(svg.element.parentElement, 'clientWidth', { value: 1000 });
    const taxNodes = [
      { id: 'local-tax', name: 'Local tax', value: 6, share: 0.6, color: '#123456' },
      { id: 'regional-tax', name: 'Regional tax', value: 4, share: 0.4 },
    ];
    const breakdown = Array.from({ length: 22 }, (_, index) => ({
      id: 'child-' + (index + 1),
      name: 'Child ' + (index + 1),
      value: index === 0 ? 29 : 1,
      share: (index === 0 ? 29 : 1) / 120,
      ...(index === 0 ? { color: '#010203' } : {}),
    }));
    const other = { ...food, children: breakdown };
    await view.setProps({
      flow: {
        ...flow,
        taxNodes,
        expenseNodes: [other, bills],
        expenseGroups: [{ ...flow.expenseGroups[0]!, leaves: [other] }, flow.expenseGroups[1]!],
      },
    });
    const svgNodes = svg.element.children[1]!;
    const tooltip = view.get('.pointer-events-none.absolute');
    const rows = () =>
      view.findAllComponents(ChartTooltipRow).map((row) => ({
        label: row.props('label'),
        value: row.props('value'),
        color: row.props('color'),
      }));
    const paths = svg.findAll('path[data-ends]').map((path) => path.attributes('d'));

    svgNodes.children[7]!.dispatchEvent(new MouseEvent('mouseenter'));
    await view.vm.$nextTick();
    expect(tooltip.isVisible()).toBe(true);
    expect(tooltip.text()).toContain('Food › Other');
    const items = rows();
    expect(items.map((item) => item.label)).toEqual([
      'Amount',
      'Share of expenses',
      ...breakdown.slice(0, 20).map((child) => child.name),
      'Another 2',
    ]);
    expect(items[0]?.value).toBe('IDR 50');
    expect(items[1]?.value).toBe('42%');
    expect(items[2]).toEqual({ label: 'Child 1', value: 'IDR 29', color: '#010203' });
    expect(items[3]).toEqual({ label: 'Child 2', value: 'IDR 1', color: items[0]?.color });
    expect(items.at(-1)?.value).toBe('');
    svgNodes.children[7]!.dispatchEvent(new MouseEvent('mouseleave'));
    await view.vm.$nextTick();
    expect(tooltip.isVisible()).toBe(false);

    svgNodes.children[3]!.dispatchEvent(new MouseEvent('mouseenter'));
    await view.vm.$nextTick();
    expect(tooltip.text()).toContain('Taxes');
    expect(rows().map(({ label, value }) => [label, value])).toEqual([
      ['Amount', 'IDR 10'],
      ['Share of income', '10%'],
      ['Local tax', 'IDR 6'],
      ['Regional tax', 'IDR 4'],
    ]);
    expect(rows()[2]?.color).toBe('#123456');
    expect(rows()[3]?.color).toBeUndefined();
    expect(svg.findAll('path[data-ends]').map((path) => path.attributes('d'))).toEqual(paths);
  } finally {
    view.unmount();
  }
});
