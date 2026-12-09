import { mount } from '@vue/test-utils';
import { DialogClose, DialogContent, DialogDescription, DialogRoot, DialogTitle } from 'reka-ui';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h, ref } from 'vue';

import PickerDialogTrigger from './picker-dialog-trigger.vue';

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup({ iconOnly = false, disabled = false } = {}) {
  const open = ref(false);
  const label = ref('Payment method');
  const errorMessage = ref('Required');
  const wrapper = mount(
    defineComponent({
      setup: () => () =>
        h(
          DialogRoot,
          { open: open.value, 'onUpdate:open': (value: boolean) => (open.value = value) },
          {
            default: () => [
              h(
                PickerDialogTrigger,
                {
                  label: label.value,
                  iconOnly,
                  disabled,
                  required: true,
                  errorMessage: errorMessage.value,
                  fieldClass: 'h-11 flex-1',
                  fieldTestId: 'field-trigger',
                },
                { default: () => h('span', 'Cash') },
              ),
              h(
                DialogContent,
                {},
                {
                  default: () => [
                    h(DialogTitle, {}, { default: () => 'Choose' }),
                    h(DialogDescription, {}, { default: () => 'Choose a value' }),
                    h(DialogClose, {}, { default: () => 'Cancel' }),
                  ],
                },
              ),
            ],
          },
        ),
    }),
    { attachTo: document.body },
  );
  cleanup.push(() => wrapper.unmount());
  return { wrapper, open, label, errorMessage };
}

describe('shared picker dialog trigger', () => {
  it('preserves field slot, dimensions, required/error semantics, test ID and translated label updates', async () => {
    const { wrapper, label, errorMessage } = setup();
    const trigger = wrapper.get('button[data-testid="field-trigger"]');
    expect(trigger.text()).toBe('Cash');
    expect(trigger.classes()).toContain('h-11');
    expect(trigger.classes()).toContain('border-destructive');
    expect(trigger.attributes('aria-invalid')).toBe('true');
    expect(trigger.attributes('aria-required')).toBe('true');
    expect(trigger.attributes('aria-label')).toBe('Payment method');
    label.value = 'Metode pembayaran';
    errorMessage.value = '';
    await vi.waitFor(() => {
      expect(trigger.attributes('aria-label')).toBe('Metode pembayaran');
      expect(trigger.attributes('aria-invalid')).toBe('false');
      expect(trigger.classes()).not.toContain('border-destructive');
    });
  });

  it.each([false, true])('uses a native trigger and returns focus on cancellation (iconOnly=%s)', async (iconOnly) => {
    const { wrapper, open } = setup({ iconOnly });
    const trigger = wrapper.get('button[aria-label="Payment method"]');
    expect(trigger.attributes('type')).toBe('button');
    if (iconOnly) {
      expect(trigger.attributes('title')).toBe('Payment method');
      expect(trigger.attributes('data-testid')).toBeUndefined();
      expect(trigger.text()).toBe('');
    }
    (trigger.element as HTMLButtonElement).focus();
    await trigger.trigger('click');
    await vi.waitFor(() => expect(open.value).toBe(true));
    await wrapper.get('[role="dialog"] button').trigger('click');
    await vi.waitFor(() => {
      expect(open.value).toBe(false);
      expect(document.activeElement).toBe(trigger.element);
    });
  });

  it.each([false, true])('does not open from a disabled native button (iconOnly=%s)', async (iconOnly) => {
    const { wrapper, open } = setup({ iconOnly, disabled: true });
    const trigger = wrapper.get('button[aria-label="Payment method"]');
    expect((trigger.element as HTMLButtonElement).disabled).toBe(true);
    (trigger.element as HTMLButtonElement).click();
    expect(open.value).toBe(false);
  });
});
