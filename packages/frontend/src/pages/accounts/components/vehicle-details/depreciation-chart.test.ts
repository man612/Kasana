import commonMessages from '@/i18n/locales/chunks/en/common.json';
import accountMessages from '@/i18n/locales/chunks/en/pages/account.json';
import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import DepreciationChart from './depreciation-chart.vue';

const { changeTheme } = vi.hoisted(() => ({ changeTheme: vi.fn<(theme: string) => void>() }));
vi.mock('@/common/utils/color-theme', async () => {
  const { ref } = await import('vue');
  const currentTheme = ref('test-dark');
  changeTheme.mockImplementation((theme) => {
    currentTheme.value = theme;
  });
  return { currentTheme };
});
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (amount: number, code: string) => `${code} ${amount}`,
  }),
}));

const purchase = new Date(2024, 0, 1);
const override = new Date(2025, 0, 1);
const today = new Date(2025, 1, 1);
const last = new Date(2026, 0, 1);
const timeline = [
  { date: purchase, value: 1200 },
  { date: override, value: 660 },
  { date: last, value: 340 },
];

function render() {
  const observations: Observer[] = [];
  class Observer implements ResizeObserver {
    observe = vi.fn();
    unobserve = vi.fn();
    disconnect = vi.fn();
    constructor(readonly callback: ResizeObserverCallback) {
      observations.push(this);
    }
  }
  vi.stubGlobal('ResizeObserver', Observer);
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': { ...accountMessages, ...commonMessages } },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(DepreciationChart, {
    attachTo: document.body,
    props: {
      timeline,
      purchaseDate: purchase,
      override: { value: 660, date: override },
      todayDate: today,
      salvageFloor: 200,
      currencyCode: 'USD',
    },
    global: { plugins: [i18n] },
  });
  const root = wrapper.get<HTMLDivElement>('[data-testid="financial-chart-input"]');
  const svg = wrapper.get<SVGSVGElement>('svg');
  let width = 600;
  Object.defineProperties(root.element, {
    clientWidth: { configurable: true, get: () => width },
    clientHeight: { configurable: true, value: 288 },
  });
  return {
    wrapper,
    root,
    svg,
    latestObserver: () => observations.at(-1),
    async resize(next: number) {
      width = next;
      await vi.waitFor(() =>
        expect(observations.at(-1)?.observe).toHaveBeenCalledWith(root.element, expect.anything()),
      );
      const observer = observations.at(-1);
      if (observer) observer.callback([], observer);
      await nextTick();
    },
    dispose() {
      wrapper.unmount();
      vi.unstubAllGlobals();
    },
  };
}

describe('vehicle depreciation marks and interactive chart lifecycle', () => {
  it('preserves plot order and snapped readout through viewport and theme redraws', async () => {
    const style = document.documentElement.style;
    const originalPrimary = style.getPropertyValue('--primary');
    const originalIncome = style.getPropertyValue('--app-income-color');
    style.setProperty('--primary', 'rgb(20, 40, 60)');
    style.setProperty('--app-income-color', 'rgb(10, 120, 30)');
    const f = render();
    try {
      await f.resize(600);
      const svg = f.svg.element;
      const g = () => svg.firstElementChild!;
      expect(g().getAttribute('transform')).toBe('translate(64,16)');
      expect([...g().children].map(({ tagName }) => tagName)).toEqual([
        'g',
        'g',
        'g',
        'line',
        'text',
        'line',
        'path',
        'path',
        'circle',
        'rect',
        'circle',
        'rect',
        'circle',
      ]);
      expect(svg.lastElementChild?.tagName).toBe('defs');
      expect(svg.querySelector('linearGradient')?.getAttribute('id')).toBe('dep-grad-512');
      expect(svg.querySelector('linearGradient stop')?.getAttribute('stop-color')).toBe('rgb(20, 40, 60)');
      expect(g().children[3]?.getAttribute('x2')).toBe('512');
      expect(g().children[3]?.getAttribute('stroke-dasharray')).toBe('4,4');
      expect(g().children[4]?.textContent).toContain('Salvage floor');
      expect(g().children[5]?.getAttribute('stroke-dasharray')).toBe('3,3');
      expect(Number(g().children[5]?.getAttribute('x1'))).toBeCloseTo(512 * (397 / 731));
      expect(g().children[6]?.getAttribute('fill')).toBe('url(#dep-grad-512)');
      expect(g().children[7]?.getAttribute('d')).toMatch(/^M0,.*C.*512,/);
      expect(g().children[8]?.getAttribute('cx')).toBe('0');
      expect(g().children[9]?.getAttribute('transform')).toMatch(/^rotate\(45, /);
      expect(g().children[9]?.getAttribute('fill')).toBe('rgb(10, 120, 30)');
      const anchorX = 512 * (366 / 731);
      expect(Number(g().children[9]?.getAttribute('x'))).toBeCloseTo(anchorX - 5);
      expect(Number(g().children[10]?.getAttribute('cx'))).toBeCloseTo(anchorX);
      expect(g().children[11]?.getAttribute('fill')).toBe('transparent');
      expect(g().lastElementChild?.getAttribute('style')).toContain('display: none');

      const status = f.wrapper.get('[data-testid="financial-chart-status"]');
      const tooltip = f.wrapper.get('[data-testid="financial-chart-tooltip"]');
      expect(f.root.attributes('tabindex')).toBe('0');
      f.root.element.focus();
      await f.root.trigger('keydown', { key: 'ArrowRight' });
      expect(status.text()).toContain('Jan 2025; USD 660');
      expect(tooltip.text()).toContain('USD 660');
      expect(tooltip.attributes('aria-hidden')).toBe('true');
      expect(Number(g().lastElementChild?.getAttribute('cx'))).toBeCloseTo(anchorX);

      await f.resize(390);
      expect(g().getAttribute('transform')).toBe('translate(52,16)');
      expect(svg.querySelector('linearGradient')?.getAttribute('id')).toBe('dep-grad-326');
      expect(g().children[11]?.getAttribute('width')).toBe('326');
      expect(Number(g().lastElementChild?.getAttribute('cx'))).toBeCloseTo(326 * (366 / 731));
      expect(status.text()).toContain('Jan 2025; USD 660');
      expect(document.activeElement).toBe(f.root.element);

      style.setProperty('--primary', 'rgb(95, 65, 35)');
      changeTheme('test-light');
      await nextTick();
      expect(g().children[7]?.getAttribute('stroke')).toBe('rgb(95, 65, 35)');
      expect(status.text()).toContain('Jan 2025; USD 660');
      await f.root.trigger('keydown', { key: 'Escape' });
      expect(status.text()).toBe('');
      expect(g().lastElementChild?.getAttribute('style')).toContain('display: none');

      g().children[11]?.dispatchEvent(new MouseEvent('mousemove', { clientX: 326, clientY: 100, bubbles: true }));
      await nextTick();
      expect(tooltip.text()).toContain('USD 340');
      expect(status.text()).toBe('');
      await f.resize(600);
      expect(tooltip.attributes('style')).toContain('display: none');
      expect(document.activeElement).toBe(f.root.element);

      await f.wrapper.setProps({ override: null, salvageFloor: 1200, todayDate: new Date(2030, 0, 1) });
      expect(g().querySelector('line[stroke-dasharray="4,4"]')).toBeNull();
      expect(g().querySelector('line[stroke-dasharray="3,3"]')).toBeNull();
      expect(g().querySelector('rect[transform]')).toBeNull();
      await f.wrapper.setProps({ timeline: [timeline[0]!] });
      expect(svg.children).toHaveLength(0);
      expect(f.root.attributes('tabindex')).toBeUndefined();
      expect(status.text()).toBe('');
    } finally {
      const observer = f.latestObserver();
      f.dispose();
      expect(observer?.disconnect).toHaveBeenCalled();
      changeTheme('test-dark');
      if (originalPrimary) style.setProperty('--primary', originalPrimary);
      else style.removeProperty('--primary');
      if (originalIncome) style.setProperty('--app-income-color', originalIncome);
      else style.removeProperty('--app-income-color');
    }
  });
});
