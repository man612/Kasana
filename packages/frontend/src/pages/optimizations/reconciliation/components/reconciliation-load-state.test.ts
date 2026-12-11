import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { defineComponent, h } from 'vue';

import ReconciliationLoadState from './reconciliation-load-state.vue';

const CardStub = defineComponent({
  setup:
    (_, { slots }) =>
    () =>
      h('section', slots.default?.()),
});
const ButtonStub = defineComponent({
  setup:
    (_, { slots }) =>
    () =>
      h('button', slots.default?.()),
});

describe('reconciliation load state', () => {
  it.each(['h-12', 'h-24'] as const)('preserves the %s placeholder and error retry handoff', async (skeletonHeight) => {
    const wrapper = mount(ReconciliationLoadState, {
      props: { isError: true, errorMessage: 'synthetic failure', skeletonHeight },
      global: {
        mocks: { $t: (key: string) => key },
        stubs: { Card: CardStub, Button: ButtonStub },
      },
    });
    expect(wrapper.text()).toContain('synthetic failure');
    expect(wrapper.findAll('.animate-pulse')).toHaveLength(0);
    await wrapper.get('button').trigger('click');
    expect(wrapper.emitted('retry')).toEqual([[]]);
    await wrapper.setProps({ isError: false });
    expect(wrapper.find('button').exists()).toBe(false);
    expect(wrapper.findAll(`.${skeletonHeight}.animate-pulse`)).toHaveLength(4);
    expect(wrapper.emitted('retry')).toEqual([[]]);
    await wrapper.setProps({ isError: true, errorMessage: 'second failure' });
    expect(wrapper.text()).toContain('second failure');
    await wrapper.get('button').trigger('click');
    expect(wrapper.emitted('retry')).toEqual([[], []]);
    wrapper.unmount();
  });
});
