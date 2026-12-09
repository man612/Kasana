import { Popover } from '@/components/lib/ui/popover';
import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { defineComponent } from 'vue';

import WidgetSettingsPopover from './widget-settings-popover.vue';

// Isolate the shared presentation contract from Reka's portal/focus behavior, which is covered in browser tests.
const RootStub = defineComponent({
  props: { open: { type: Boolean, default: undefined } },
  emits: ['update:open'],
  template: '<div><slot /></div>',
});
const mountSettings = (props: { open?: boolean; triggerTestId?: string } = {}) =>
  mount(WidgetSettingsPopover, {
    props,
    slots: { default: '<button data-testid="custom-row">Custom row</button>' },
    global: {
      mocks: { $t: (key: string) => key },
      stubs: {
        Popover: RootStub,
        PopoverTrigger: { template: '<div><slot /></div>' },
        PopoverContent: { template: '<div><slot /></div>' },
        Button: { template: '<button><slot /></button>' },
      },
    },
  });

describe('widget settings presentation', () => {
  it('keeps a controlled open state, forwards close, and preserves namespaced trigger and slot', async () => {
    const wrapper = mountSettings({ open: true, triggerTestId: 'cash-flow-settings-btn' });
    try {
      const root = wrapper.getComponent(Popover);
      expect(root.props('open')).toBe(true);
      expect(wrapper.get('[data-testid="cash-flow-settings-btn"]').attributes('aria-label')).toBe(
        'common.actions.settings',
      );
      expect(wrapper.get('header').text()).toBe('common.actions.settings');
      expect(wrapper.get('[data-testid="custom-row"]').text()).toBe('Custom row');
      root.vm.$emit('update:open', false);
      expect(wrapper.emitted('update:open')).toEqual([[false]]);
      await wrapper.setProps({ open: false });
      expect(root.props('open')).toBe(false);
    } finally {
      wrapper.unmount();
    }
  });

  it('does not force a standalone goals popover into controlled mode or add a test ID', () => {
    const wrapper = mountSettings();
    try {
      const root = wrapper.getComponent(Popover);
      expect(root.props('open')).toBeUndefined();
      expect(wrapper.get('[aria-label="common.actions.settings"]').attributes('data-testid')).toBeUndefined();
      root.vm.$emit('update:open', true);
      expect(wrapper.emitted('update:open')).toEqual([[true]]);
      expect(root.props('open')).toBeUndefined();
    } finally {
      wrapper.unmount();
    }
  });
});
