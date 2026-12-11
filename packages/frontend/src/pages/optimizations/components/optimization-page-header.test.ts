import { ROUTES_NAMES } from '@/routes';
import { RouterLinkStub, mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { defineComponent, h } from 'vue';

import OptimizationHelp from './optimization-help.vue';
import OptimizationPageHeader from './optimization-page-header.vue';

describe('optimization page header', () => {
  it.each(['aiCategorization', 'reconciliation'] as const)('keeps the back link and %s help distinct', (feature) => {
    const slotStub = defineComponent({
      setup:
        (_, { slots }) =>
        () =>
          h('div', slots.default?.()),
    });
    const wrapper = mount(OptimizationPageHeader, {
      props: { title: `synthetic ${feature}`, feature },
      global: {
        mocks: { $t: (key: string) => key },
        stubs: { Button: slotStub, DesktopOnlyTooltip: slotStub, RouterLink: RouterLinkStub, OptimizationHelp: true },
      },
    });
    expect(wrapper.get('h1').text()).toBe(`synthetic ${feature}`);
    expect(wrapper.getComponent(RouterLinkStub).props('to')).toEqual({ name: ROUTES_NAMES.optimizations });
    expect(wrapper.get('a').attributes('aria-label')).toBe('optimizations.backToOptimizations');
    expect(wrapper.getComponent(OptimizationHelp).props('feature')).toBe(feature);
    wrapper.unmount();
  });
});
