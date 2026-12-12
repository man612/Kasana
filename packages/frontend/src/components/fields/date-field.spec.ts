import { i18n } from '@/i18n';
import { mount } from '@vue/test-utils';

import DateField from './date-field.vue';

const pointer = vi.hoisted(() => ({ coarse: false }));

vi.mock('@vueuse/core', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@vueuse/core')>();
  const { computed } = await import('vue');
  return {
    ...actual,
    useMediaQuery: ((query, options) =>
      query === '(pointer: coarse)'
        ? computed(() => pointer.coarse)
        : actual.useMediaQuery(query, options)) satisfies typeof actual.useMediaQuery,
  };
});

const CalendarStub = {
  name: 'CalendarStub',
  props: { modelValue: { type: Date, default: undefined } },
  emits: ['update:modelValue'],
  template: '<div data-testid="calendar-stub" />',
};
const SlotStub = { template: '<div><slot /></div>' };
const DialogStub = { name: 'DialogStub', props: { open: Boolean }, template: '<div><slot /></div>' };
const mountField = (
  props: {
    modelValue: Date;
    mode?: 'date' | 'dateTime';
    calendarOptions?: { minDate?: Date; maxDate?: Date };
    hideInputTime?: boolean;
    showWeekday?: boolean;
    clearable?: boolean;
  },
  attachTo?: HTMLElement,
) =>
  mount(DateField, {
    attachTo,
    props,
    global: {
      plugins: [i18n],
      stubs: {
        Dialog: DialogStub,
        DialogTrigger: SlotStub,
        DialogContent: SlotStub,
        DialogTitle: SlotStub,
        DialogDescription: SlotStub,
        Calendar: CalendarStub,
      },
    },
  });

describe('DateField with explicit calendar confirmation and 24-hour time input', () => {
  const initial = new Date(2026, 10, 12, 10, 2);

  it('keeps new calendar date as draft until Save, retaining the original clock time', async () => {
    const wrapper = mountField({ modelValue: initial });
    (wrapper.vm as unknown as { open: () => void }).open();
    await wrapper.vm.$nextTick();
    const calendar = wrapper.findComponent({ name: 'CalendarStub' });
    calendar.vm.$emit('update:modelValue', new Date(2026, 10, 11));
    await wrapper.vm.$nextTick();
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
    expect(wrapper.findComponent({ name: 'DialogStub' }).props('open')).toBe(true);
    await wrapper.get('[data-testid="date-dialog-save"]').trigger('click');
    expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([new Date(2026, 10, 11, 10, 2)]);
    expect(wrapper.findComponent({ name: 'DialogStub' }).props('open')).toBe(false);
  });

  it('retains saved seconds when choosing another date and uses 00 for a changed minute', async () => {
    const wrapper = mountField({ modelValue: new Date(2026, 10, 12, 10, 2, 35) });
    const { open } = wrapper.vm as unknown as { open: () => void };
    open();
    await wrapper.vm.$nextTick();
    wrapper.findComponent({ name: 'CalendarStub' }).vm.$emit('update:modelValue', new Date(2024, 1, 29));
    await wrapper.vm.$nextTick();
    await wrapper.get('[data-testid="date-dialog-save"]').trigger('click');
    expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([new Date(2024, 1, 29, 10, 2, 35)]);

    open();
    await wrapper.vm.$nextTick();
    await wrapper.get('[data-testid="date-dialog-time-input"]').setValue('0941');
    await wrapper.get('[data-testid="date-dialog-save"]').trigger('click');
    expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([new Date(2026, 10, 12, 9, 41)]);
  });

  it('can cancel a picked date without modifying the saved field', async () => {
    const wrapper = mountField({ modelValue: initial });
    (wrapper.vm as unknown as { open: () => void }).open();
    await wrapper.vm.$nextTick();
    wrapper.findComponent({ name: 'CalendarStub' }).vm.$emit('update:modelValue', new Date(2026, 9, 1));
    await wrapper.vm.$nextTick();
    await wrapper
      .findAll('button')
      .find((el) => el.text().includes('Batal') || el.text().includes('Cancel'))
      ?.trigger('click');
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
  });

  it('refreshes committed inputs without replacing the active calendar draft or writing on blur', async () => {
    const wrapper = mountField({ modelValue: initial });
    try {
      const { open } = wrapper.vm as unknown as { open: () => void };
      const calendar = () => wrapper.findComponent({ name: 'CalendarStub' });
      const dialog = () => wrapper.findComponent({ name: 'DialogStub' });
      const inlineTime = () => wrapper.get('[data-testid="date-field-time-input"]');
      const draftTime = () => wrapper.get('[data-testid="date-dialog-time-input"]');

      open();
      await wrapper.vm.$nextTick();
      const drafted = new Date(2026, 10, 14);
      calendar().vm.$emit('update:modelValue', drafted);
      await draftTime().setValue('0919');

      const external = new Date(2026, 10, 16, 14, 58, 22);
      await wrapper.setProps({ modelValue: external });
      expect(getInput(wrapper.get('input[type="date"]')).value).toBe('2026-11-16');
      expect(getInput(inlineTime()).value).toBe('14:58');
      expect(calendar().props('modelValue')).toEqual(drafted);
      expect(getInput(draftTime()).value).toBe('09:19');
      expect(dialog().props('open')).toBe(true);

      await inlineTime().setValue('0820');
      await inlineTime().trigger('blur');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();
      await wrapper.get('[data-testid="date-dialog-save"]').trigger('click');
      expect(wrapper.emitted('update:modelValue')).toEqual([[new Date(2026, 10, 14, 9, 19)]]);
      expect(dialog().props('open')).toBe(false);

      // The parent has not accepted the emitted change, so reopen uses its latest model, not either draft.
      open();
      await wrapper.vm.$nextTick();
      expect(calendar().props('modelValue')).toEqual(external);
      expect(getInput(draftTime()).value).toBe('14:58');
      expect(wrapper.get('[data-testid="date-dialog-save"]').attributes('disabled')).toBeDefined();
      expect(wrapper.emitted('update:modelValue')).toHaveLength(1);
    } finally {
      wrapper.unmount();
    }
  });

  it('does not reset saved seconds when the unchanged direct time field loses focus', async () => {
    const wrapper = mountField({ modelValue: new Date(2026, 10, 12, 10, 2, 35) });
    await wrapper.get('[data-testid="date-field-time-input"]').trigger('blur');
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
  });

  it('keeps Now visible and only changes the draft until Save', async () => {
    const wrapper = mountField({ modelValue: initial });
    (wrapper.vm as unknown as { open: () => void }).open();
    await wrapper.vm.$nextTick();
    const now = wrapper.get('[data-testid="date-dialog-now"]');
    await now.trigger('click');
    expect(wrapper.find('[data-testid="date-dialog-now"]').exists()).toBe(true);
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
  });

  it('displays a manual HH:mm field rather than a native AM/PM dropdown', async () => {
    const wrapper = mountField({ modelValue: initial });
    expect(wrapper.find('input[type="datetime-local"]').exists()).toBe(false);
    const input = wrapper.get('[data-testid="date-field-time-input"]');
    expect((input.element as HTMLInputElement).value).toBe('10:02');
    await input.setValue('17:45');
    await input.trigger('blur');
    expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([new Date(2026, 10, 12, 17, 45)]);
  });

  it('refuses invalid HH:mm and disables saving until fixed', async () => {
    const wrapper = mountField({ modelValue: initial });
    const input = wrapper.get('[data-testid="date-field-time-input"]');
    await input.setValue('26:90');
    await input.trigger('blur');
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
    expect((input.element as HTMLInputElement).value).toBe('10:02');
    (wrapper.vm as unknown as { open: () => void }).open();
    await wrapper.vm.$nextTick();
    await wrapper.get('[data-testid="date-dialog-time-input"]').setValue('25:60');
    expect(wrapper.get('[data-testid="date-dialog-save"]').attributes('disabled')).toBeDefined();
  });

  it('preserves time for direct date edits and rejects years before 2000', async () => {
    const wrapper = mountField({ modelValue: initial });
    const input = wrapper.get('input[type="date"]');
    await input.setValue('0026-11-12');
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
    await input.setValue('2026-11-09');
    expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([new Date(2026, 10, 9, 10, 2)]);
  });

  it('respects date-only mode and calendar date bounds', () => {
    const wrapper = mountField({
      modelValue: initial,
      mode: 'date',
      calendarOptions: { minDate: new Date(2026, 0, 5), maxDate: new Date(2026, 11, 24) },
    });
    expect(wrapper.find('[data-testid="date-field-time-input"]').exists()).toBe(false);
    const input = wrapper.get('input[type="date"]');
    expect(input.attributes('min')).toBe('2026-01-05');
    expect(input.attributes('max')).toBe('2026-12-24');
    expect(wrapper.findComponent({ name: 'CalendarStub' }).attributes('mode')).toBe('date');
  });

  it('ignores calendar deselection rather than clearing transaction time', async () => {
    const wrapper = mountField({ modelValue: initial });
    wrapper.findComponent({ name: 'CalendarStub' }).vm.$emit('update:modelValue', null);
    await wrapper.vm.$nextTick();
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
    expect(wrapper.findComponent({ name: 'CalendarStub' }).props('modelValue')).toEqual(initial);
  });

  it('keeps a directly editable dd/MM/yyyy field with localized weekday and separate calendar icon', async () => {
    const wrapper = mountField({ modelValue: initial, showWeekday: true });
    const input = wrapper.get('[data-testid="date-field-numeric-input"]');
    expect((input.element as HTMLInputElement).value).toBe('12/11/2026');
    expect(wrapper.find('[data-testid="date-field-weekday-trigger"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="date-field-calendar-trigger"]').exists()).toBe(true);
    await input.setValue('13/11/2026');
    expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([new Date(2026, 10, 13, 10, 2)]);
  });
});

const getInput = (field: { element: unknown }) => {
  const element = field.element;
  if (!(element instanceof HTMLInputElement)) throw new Error('Expected a native date/time input');
  return element;
};

describe('DateField local-day boundaries and picker fallback', () => {
  const original = new Date(2026, 10, 12, 20, 59, 35, 549);
  const bounds = { minDate: new Date(2026, 10, 11, 23, 50), maxDate: new Date(2026, 10, 13, 0, 5) };

  it('separates partial direct drafts, authoritative hydration and the empty-date time base', async () => {
    const now = new Date(2026, 10, 12, 22, 30, 19, 818);
    vi.setSystemTime(now);
    const wrapper = mountField({ modelValue: original, clearable: true, showWeekday: true });
    try {
      const date = () => wrapper.get('[data-testid="date-field-numeric-input"]');
      const time = () => wrapper.get('[data-testid="date-field-time-input"]');
      await date().setValue('31/02/');
      expect(getInput(date()).value).toBe('31/02/');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();
      await date().trigger('blur');
      expect(getInput(date()).value).toBe('12/11/2026');
      await date().setValue('31/02/2026');
      await date().trigger('keydown', { key: 'Enter' });
      expect(getInput(date()).value).toBe('12/11/2026');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();

      await time().setValue('2x');
      expect(getInput(time()).value).toBe('2');
      const restored = new Date(2024, 1, 29, 9, 51, 45, 371);
      await wrapper.setProps({ modelValue: restored });
      expect(getInput(date()).value).toBe('29/02/2024');
      expect(getInput(time()).value).toBe('09:51');
      await time().trigger('blur');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();

      await wrapper.setProps({ modelValue: undefined });
      expect(getInput(date()).value).toBe('');
      expect(getInput(time()).value).toBe('');
      await date().trigger('blur');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();
      await time().setValue('0846');
      expect(getInput(time()).value).toBe('08:46');
      await time().trigger('keydown', { key: 'Enter' });
      expect(wrapper.emitted('update:modelValue')).toEqual([[new Date(2026, 10, 12, 8, 46, 0, 0)]]);
    } finally {
      wrapper.unmount();
      vi.useRealTimers();
    }
  });

  it('accepts both local-day bounds despite the min/max clock and preserves exact direct-edit seconds/millis', async () => {
    const wrapper = mountField({ modelValue: original, calendarOptions: bounds, showWeekday: true });
    try {
      const input = wrapper.get('[data-testid="date-field-numeric-input"]');
      await input.setValue('10/11/2026');
      await input.trigger('blur');
      expect(getInput(input).value).toBe('12/11/2026');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();

      await input.setValue('11/11/2026');
      await input.setValue('13/11/2026');
      await input.setValue('14/11/2026');
      await input.trigger('blur');
      expect(getInput(input).value).toBe('12/11/2026');
      expect(wrapper.emitted('update:modelValue')).toEqual([
        [new Date(2026, 10, 11, 20, 59, 35, 549)],
        [new Date(2026, 10, 13, 20, 59, 35, 549)],
      ]);
    } finally {
      wrapper.unmount();
    }
  });

  it('uses bounded local midnight for date-only confirmation and never saves an out-of-window draft', async () => {
    const wrapper = mountField({ modelValue: original, calendarOptions: bounds, mode: 'date' });
    try {
      const open = (wrapper.vm as unknown as { open: () => void }).open;
      open();
      await wrapper.vm.$nextTick();
      const calendar = wrapper.findComponent({ name: 'CalendarStub' });
      const save = () => wrapper.get('[data-testid="date-dialog-save"]');
      calendar.vm.$emit('update:modelValue', new Date(2026, 10, 14));
      await wrapper.vm.$nextTick();
      expect(save().attributes('disabled')).toBeDefined();
      await save().trigger('click');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();
      calendar.vm.$emit('update:modelValue', new Date(2026, 10, 11, 14));
      await wrapper.vm.$nextTick();
      expect(save().attributes('disabled')).toBeUndefined();
      await save().trigger('click');
      expect(wrapper.emitted('update:modelValue')).toEqual([[new Date(2026, 10, 11)]]);
    } finally {
      wrapper.unmount();
    }
  });

  it('focuses the typed fallback when a coarse native picker throws; cancelling resets the draft, not capability', async () => {
    const nativeDescriptor = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'showPicker');
    const showPicker = vi.fn(() => {
      throw new DOMException('Synthetic embedded picker denied', 'NotAllowedError');
    });
    Object.defineProperty(HTMLInputElement.prototype, 'showPicker', { configurable: true, value: showPicker });
    pointer.coarse = true;
    const wrapper = mountField({ modelValue: original, hideInputTime: true }, document.body);
    try {
      const { open } = wrapper.vm as unknown as { open: () => void };
      const control = () => wrapper.get('[data-testid="date-dialog-time-input"]');
      open();
      await wrapper.vm.$nextTick();
      expect(control().element.tagName).toBe('BUTTON');
      expect(wrapper.get('input[type="time"]').attributes('tabindex')).toBe('-1');
      await control().trigger('click');
      await wrapper.vm.$nextTick();
      const input = getInput(control());
      expect(showPicker).toHaveBeenCalledTimes(1);
      expect(showPicker.mock.contexts[0]).toBeInstanceOf(HTMLInputElement);
      expect(document.activeElement).toBe(input);
      expect(input.value).toBe('20:59');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();

      await control().setValue('11x30');
      expect(input.value).toBe('11:30');
      const cancel = wrapper.findAll('button').find((el) => ['Batal', 'Cancel'].includes(el.text()));
      if (!cancel) throw new Error('Expected the calendar Cancel button');
      await cancel.trigger('click');
      expect(wrapper.emitted('update:modelValue')).toBeUndefined();
      open();
      await wrapper.vm.$nextTick();
      expect(getInput(control()).value).toBe('20:59');
      expect(showPicker).toHaveBeenCalledTimes(1);
      expect(wrapper.get('[data-testid="date-dialog-save"]').attributes('disabled')).toBeDefined();
    } finally {
      wrapper.unmount();
      pointer.coarse = false;
      if (nativeDescriptor) Object.defineProperty(HTMLInputElement.prototype, 'showPicker', nativeDescriptor);
      else Reflect.deleteProperty(HTMLInputElement.prototype, 'showPicker');
    }
  });
});
