import { mount } from '@vue/test-utils';
import { format } from 'date-fns';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import type { Period } from '../types';
import PeriodSelector from './period-selector.vue';

const mocks = vi.hoisted(() => ({ earliest: vi.fn() }));
vi.mock('@/composable/data-queries/earliest-transaction-date', () => ({ useEarliestTransactionDate: mocks.earliest }));
vi.mock('@/composable/use-date-locale', async () => {
  const { format: dateLocaleFormat } = await import('date-fns');
  return { useDateLocale: () => ({ format: dateLocaleFormat }) };
});
vi.mock('@/components/lib/ui/date-selector/date-selector-content.vue', () => ({
  default: {
    props: ['period', 'presets', 'earliestDate', 'hideHeader', 'hideCancel', 'allowedFilterModes'],
    emits: ['cancel', 'presetApply'],
    template: `<div :data-oldest="earliestDate?.getFullYear()">
       <button @click="$emit('cancel')">Fixture cancel</button>
       <button @click="$emit('presetApply', presets[1].getValue())">Fixture apply</button>
       <span>{{ presets[1].shortLabel }}</span>
     </div>`,
  },
}));

const widthUpdates = new Map<Element, (width: number) => void>();
class SyntheticObserver {
  readonly elements = new Set<Element>();
  constructor(readonly callback: (entries: { contentRect: { width: number } }[]) => void) {}

  observe(element: Element) {
    this.elements.add(element);
    widthUpdates.set(element, (width) => this.callback([{ contentRect: { width } }]));
  }

  unobserve(element: Element) {
    widthUpdates.delete(element);
    this.elements.delete(element);
  }

  disconnect() {
    for (const element of this.elements) widthUpdates.delete(element);
    this.elements.clear();
  }
}

const cleanup: Array<() => void> = [];
const initialUrl = window.location.href;
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 5, 18, 12));
  vi.stubGlobal('ResizeObserver', SyntheticObserver);
  vi.stubGlobal('matchMedia', (query: string) => ({
    media: query,
    matches: query.includes('prefers-reduced-motion'),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
  }));
  window.history.replaceState({ fixture: true }, '', '/dashboard?untouched=fixture#synthetic');
});
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  widthUpdates.clear();
  window.history.replaceState(null, '', initialUrl);
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

const current: Period = { from: new Date(2026, 5, 12), to: new Date(2026, 6, 11, 23, 59, 59, 999) };
const previous: Period = { from: new Date(2026, 4, 12), to: new Date(2026, 5, 11, 23, 59, 59, 999) };
const applied: Period = { from: new Date(2026, 3, 12), to: current.to };
const labelFor = ({ from, to }: Period) => `${format(from, 'dd MMM')} – ${format(to, 'dd MMM yyyy')}`;

function fixture() {
  const update = vi.fn();
  const model = ref<Period>(current);
  mocks.earliest.mockReturnValue({ earliestDate: ref(new Date(2020, 0, 1)) });
  const Harness = defineComponent({
    setup: () => () =>
      h(PeriodSelector, {
        modelValue: model.value,
        payday: 12,
        'onUpdate:modelValue': (value) => {
          update(value);
          model.value = value;
        },
      }),
  });
  const host = document.createElement('div');
  document.body.append(host);
  const view = mount(Harness, {
    attachTo: host,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            'en-US': {
              dashboard: {
                periodSelector: {
                  presetsShort: { last3Months: 'Fixture three' },
                },
              },
            },
          },
        }),
      ],
    },
  });
  cleanup.push(() => {
    view.unmount();
    host.remove();
  });
  const button = (name: string) => view.get<HTMLButtonElement>(`button[aria-label="${name}"]`);
  const captionMeasure = () => view.get<HTMLElement>('.invisible').element;
  return { view, model, update, button, captionMeasure };
}

it('preserves measured and accessible trigger state, exact pay-period direction and URL without writes on cancel', async () => {
  const { view, model, update, button, captionMeasure } = fixture();
  const strip = view.get<HTMLElement>('[data-no-nav-swipe]');
  const opener = button(labelFor(current));
  const measure = captionMeasure();
  expect(measure.textContent).toBe(labelFor(current));
  expect(measure.parentElement?.getAttribute('aria-hidden')).toBe('true');
  expect(widthUpdates.has(measure)).toBe(true);
  widthUpdates.get(measure)?.(103.2);
  await nextTick();
  expect(measure.parentElement?.style.width).toBe('104px');

  opener.element.focus();
  expect(document.activeElement).toBe(opener.element);
  await opener.trigger('click');
  expect(opener.attributes('aria-expanded')).toBe('true');
  await vi.waitFor(() => expect(document.querySelector('[data-oldest="2020"]')).not.toBeNull());
  const modal = document.querySelector('[role="dialog"]');
  expect(modal?.textContent).toContain('Fixture three');
  const cancel = Array.from(modal?.querySelectorAll('button') ?? []).find((b) => b.textContent === 'Fixture cancel');
  if (!cancel) throw new Error('Expected fixture cancel control');
  cancel.click();
  await vi.waitFor(() => expect(opener.attributes('aria-expanded')).toBe('false'));
  await vi.waitFor(() => expect(document.activeElement).toBe(opener.element));
  expect(update).not.toHaveBeenCalled();
  expect(model.value).toEqual(current);
  expect(mocks.earliest).toHaveBeenCalledTimes(1);

  await button('dashboard.periodSelector.previousPeriod').trigger('click');
  expect(model.value).toEqual(previous);
  expect(strip.element.style.getPropertyValue('--period-direction')).toBe('-1');
  expect(new URL(window.location.href).searchParams.get('from')).toBe('2026-05-12');
  expect(new URL(window.location.href).searchParams.get('to')).toBe('2026-06-11');
  const reduced = button(labelFor(previous));
  expect(reduced.element).toBe(opener.element);
  expect(captionMeasure()).toBe(measure);
  expect(measure.textContent).toBe(labelFor(previous));
  expect(widthUpdates.has(measure)).toBe(true);

  await reduced.trigger('click');
  await vi.waitFor(() => expect(reduced.attributes('aria-expanded')).toBe('true'));
  const apply = Array.from(document.querySelectorAll('[role="dialog"] button')).find(
    (b) => b.textContent === 'Fixture apply',
  );
  if (!(apply instanceof HTMLButtonElement)) throw new Error('Expected fixture apply control');
  apply.click();
  await vi.waitFor(() => expect(model.value).toEqual(applied));
  expect(update.mock.calls).toEqual([[previous], [applied]]);
  expect(button(labelFor(applied)).element).toBe(opener.element);
  expect(new URL(window.location.href).searchParams.get('from')).toBe('2026-04-12');
  expect(new URL(window.location.href).searchParams.get('to')).toBe('2026-07-11');

  await button('dashboard.periodSelector.backToCurrent').trigger('click');
  expect(model.value).toEqual(current);
  expect(button('dashboard.periodSelector.nextPeriod').attributes('disabled')).toBeDefined();
  expect(button(labelFor(current)).element).toBe(opener.element);
  const url = new URL(window.location.href);
  expect(url.searchParams.has('from')).toBe(false);
  expect(url.searchParams.has('to')).toBe(false);
  expect(url.searchParams.get('untouched')).toBe('fixture');
  expect(url.hash).toBe('#synthetic');
  expect(window.history.state).toEqual({ fixture: true });
});
