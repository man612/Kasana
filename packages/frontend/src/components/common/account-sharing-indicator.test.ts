import { mount } from '@vue/test-utils';
import { describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import { createI18n } from 'vue-i18n';

import AccountSharingIndicator from './account-sharing-indicator.vue';

vi.mock('@lucide/vue', async () => {
  const { defineComponent, h } = await import('vue');
  return {
    HomeIcon: defineComponent(() => () => h('svg', { 'data-role-icon': 'household' })),
    UsersIcon: defineComponent(() => () => h('svg', { 'data-role-icon': 'direct' })),
  };
});

const i18n = createI18n({
  legacy: false,
  locale: 'en',
  messages: {
    en: {
      sidebar: { accountsView: { viaHousehold: 'Household via {handle}', sharedBy: 'Shared by {handle}' } },
    },
  },
});
const tooltip = defineComponent({ props: ['content'], template: '<span :data-tip="content"><slot /></span>' });
const options = { global: { plugins: [i18n], stubs: { DesktopOnlyTooltip: tooltip } } };

describe('shared account indicator', () => {
  it('shows the same household tooltip, icon and dimensions without adding its own wrapper', () => {
    const wrapper = mount(AccountSharingIndicator, {
      ...options,
      props: { isSharedWithCaller: true, isHouseholdGranted: true, ownerHandle: 'owner' },
    });
    expect(wrapper.attributes('data-tip')).toBe('Household via @owner');
    expect(wrapper.get('svg[data-role-icon=household]').classes()).toContain('size-3.5');
    wrapper.unmount();
  });

  it('updates direct sharing copy and hides the icon for an owned account', async () => {
    const wrapper = mount(AccountSharingIndicator, {
      ...options,
      props: { isSharedWithCaller: true, isHouseholdGranted: false, ownerHandle: 'owner' },
    });
    expect(wrapper.attributes('data-tip')).toBe('Shared by @owner');
    expect(wrapper.find('svg[data-role-icon=direct]').exists()).toBe(true);
    await wrapper.setProps({ isSharedWithCaller: false, isHouseholdGranted: false, ownerHandle: null });
    expect(wrapper.find('svg').exists()).toBe(false);
    wrapper.unmount();
  });
});
