import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import ResponsiveAlertDialog from './responsive-alert-dialog.vue';

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

describe('responsive alert confirmation busy state', () => {
  it('announces pending confirmation and prevents another activation without changing the label', async () => {
    const host = document.createElement('div');
    document.body.append(host);
    const wrapper = mount(ResponsiveAlertDialog, {
      attachTo: host,
      props: {
        open: true,
        confirmLabel: 'Confirm synthetic action',
        cancelLabel: 'Cancel synthetic action',
        confirmLoading: false,
      },
      slots: { title: 'Synthetic action', description: 'Test confirmation' },
      global: { plugins: [createI18n({ legacy: false, locale: 'en', messages: { en: {} } })] },
    });
    cleanup.push(() => {
      wrapper.unmount();
      host.remove();
    });
    const confirm = () =>
      Array.from(document.querySelectorAll<HTMLButtonElement>('[role="alertdialog"] button')).find(
        (button) => button.textContent?.trim() === 'Confirm synthetic action',
      );
    await vi.waitFor(() => expect(confirm()).toBeDefined());
    expect(confirm()?.disabled).toBe(false);
    expect(confirm()?.getAttribute('aria-busy')).toBe('false');
    confirm()?.click();
    expect(wrapper.emitted('confirm')).toHaveLength(1);
    await wrapper.setProps({ confirmLoading: true });
    expect(confirm()?.getAttribute('aria-busy')).toBe('true');
    expect(confirm()?.disabled).toBe(true);
    expect(confirm()?.hasAttribute('loading')).toBe(false);
    confirm()?.click();
    expect(wrapper.emitted('confirm')).toHaveLength(1);
    await wrapper.setProps({ confirmLoading: false });
    expect(confirm()?.disabled).toBe(false);
    expect(confirm()?.getAttribute('aria-busy')).toBe('false');
  });
});
