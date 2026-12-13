// @vitest-environment jsdom
import { getCurrentLocale, i18n, setLocale } from '@/i18n';
import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';

import Calendar from './Calendar.vue';

class FixtureResizeObserver implements ResizeObserver {
  observe = vi.fn<ResizeObserver['observe']>();
  unobserve = vi.fn<ResizeObserver['unobserve']>();
  disconnect = vi.fn<ResizeObserver['disconnect']>();
}

const pickerSelector = '[data-testid=calendar-month-picker]';
const getPicker = () => {
  const panel = document.querySelector<HTMLElement>(pickerSelector);
  expect(panel).not.toBeNull();
  return panel!;
};
const byButton = (scope: ParentNode, name: string) => {
  const matched = Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).find(
    (node) => (node.getAttribute('aria-label') || node.textContent?.trim()) === name,
  );
  expect(matched, name).toBeDefined();
  return matched!;
};
const indicator = (scope: ParentNode) => {
  const node = scope.querySelector<HTMLElement>('.calendar-picker-indicator')!;
  return {
    element: node,
    x: node.style.getPropertyValue('--pick-column'),
    y: node.style.getPropertyValue('--pick-row'),
  };
};

it('keeps the year window, indicator and bounded month selection inside the original reachable dialog', async () => {
  const savedLocale = getCurrentLocale();
  const savedScrollBy = Object.getOwnPropertyDescriptor(Element.prototype, 'scrollBy');
  // jsdom supplies DOM focus/event routing, not native scroll geometry.
  Object.defineProperty(Element.prototype, 'scrollBy', { configurable: true, value: vi.fn() });
  vi.stubGlobal('ResizeObserver', FixtureResizeObserver);
  await setLocale('id');
  const start = new Date(2026, 6, 10);
  const view = mount(Calendar, {
    attachTo: document.body,
    props: {
      modelValue: start,
      monthNavigation: true,
      minDate: new Date(1980, 3, 10),
      maxDate: new Date(2099, 1, 20),
    },
    global: { plugins: [i18n] },
  });
  try {
    const trigger = view.get<HTMLButtonElement>('[data-testid=calendar-month-trigger]');
    await vi.waitFor(() => expect(trigger.text()).toBe('Juli 2026'));
    trigger.element.focus();
    // Browsers synthesize click from Enter on a native button; jsdom only dispatches explicit events.
    await trigger.trigger('click');
    const panel = getPicker();
    const title = panel.querySelector('[data-calendar-picker-title]')!;
    expect(panel.getAttribute('role')).toBe('dialog');
    expect(panel.getAttribute('aria-labelledby')).toBe(title.id);
    await vi.waitFor(() => expect(document.activeElement).toBe(title));

    const labels = (name: string) => i18n.global.t(`common.dateSelector.${name}`);
    const yearControl = byButton(panel, labels('year'));
    expect(yearControl.getAttribute('aria-expanded')).toBe('false');
    yearControl.click();
    await nextTick();
    expect(yearControl.getAttribute('aria-expanded')).toBe('true');
    const yearGrid = panel.querySelector<HTMLElement>('[data-testid=calendar-year-grid]')!;
    expect(yearControl.getAttribute('aria-controls')).toBe(yearGrid.closest('[id]')?.id);
    expect(yearGrid.querySelectorAll('button')).toHaveLength(48);
    expect(byButton(yearGrid, '2026').getAttribute('aria-pressed')).toBe('true');
    expect(indicator(yearGrid)).toMatchObject({ x: '0', y: '6' });

    const advanceYearWindow = byButton(panel, labels('nextPage'));
    advanceYearWindow.click();
    await nextTick();
    expect(yearGrid.querySelector('button')?.textContent?.trim()).toBe('2050');
    expect(indicator(yearGrid).element.classList.contains('opacity-0')).toBe(true);
    advanceYearWindow.click();
    await nextTick();
    expect(yearGrid.querySelectorAll('button')).toHaveLength(2);
    expect(advanceYearWindow.disabled).toBe(true);
    byButton(yearGrid, '2099').click();
    await nextTick();
    expect(byButton(yearGrid, '2099').getAttribute('aria-pressed')).toBe('true');
    expect(indicator(yearGrid)).toMatchObject({ x: '1', y: '0' });

    const monthGrid = panel.querySelector<HTMLElement>('[data-testid=calendar-month-grid]')!;
    const save = byButton(panel, i18n.global.t('common.actions.save'));
    expect(byButton(monthGrid, 'Maret').disabled).toBe(true);
    expect(save.disabled).toBe(true);
    byButton(monthGrid, 'Februari').click();
    await nextTick();
    expect(byButton(monthGrid, 'Februari').getAttribute('aria-pressed')).toBe('true');
    expect(indicator(monthGrid)).toMatchObject({ x: '1', y: '0' });
    expect(save.disabled).toBe(false);
    expect(view.emitted('update:modelValue')).toBeUndefined();
    expect(trigger.text()).toBe('Juli 2026');
    save.click();
    await vi.waitFor(() => expect(document.querySelector(pickerSelector)).toBeNull());
    await vi.waitFor(() => expect(trigger.text()).toBe('Februari 2099'));
    expect(view.emitted('update:modelValue')).toBeUndefined();

    await trigger.trigger('click');
    const january = byButton(getPicker(), 'Januari');
    january.click();
    await nextTick();
    expect(january.getAttribute('aria-pressed')).toBe('true');
    january.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }));
    await vi.waitFor(() => expect(document.querySelector(pickerSelector)).toBeNull());
    await vi.waitFor(() => expect(document.activeElement).toBe(trigger.element));
    expect(trigger.text()).toBe('Februari 2099');
    expect(view.emitted('update:modelValue')).toBeUndefined();
  } finally {
    view.unmount();
    await nextTick();
    vi.unstubAllGlobals();
    if (savedScrollBy) Object.defineProperty(Element.prototype, 'scrollBy', savedScrollBy);
    else Reflect.deleteProperty(Element.prototype, 'scrollBy');
    await setLocale(savedLocale);
  }
});
