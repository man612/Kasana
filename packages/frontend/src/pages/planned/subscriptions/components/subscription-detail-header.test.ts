import { flushPromises, mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import { buildSubscription } from '../subscription-fixtures';
import SubscriptionDetailHeader from './subscription-detail-header.vue';

it('keeps the same native compact opener and emits close before the compact delete intent', async () => {
  const subscription = buildSubscription({ name: 'Synthetic installment', notes: 'Retained notes' });
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: { en: {} },
    missingWarn: false,
    fallbackWarn: false,
  });
  const order: Array<string | boolean> = [];
  const wrapper = mount(SubscriptionDetailHeader, {
    attachTo: document.body,
    props: {
      subscription,
      isCompleted: false,
      isToggling: true,
      actionsOpen: false,
      'onUpdate:actionsOpen': (open) => {
        order.push(open);
        void wrapper.setProps({ actionsOpen: open });
      },
      onDelete: () => order.push('delete'),
    },
    global: { plugins: [i18n] },
  });
  try {
    const compact = wrapper.get('button[aria-label="planned.subscriptions.actions.more"]');
    expect(compact.element).toBeInstanceOf(HTMLButtonElement);
    expect(compact.attributes('aria-expanded')).toBe('false');
    expect(wrapper.get('.lg\\:flex button').attributes('disabled')).toBeDefined();
    expect(wrapper.text()).toContain('Synthetic installment');
    expect(wrapper.text()).toContain('Retained notes');
    expect(wrapper.emitted()).toEqual({});

    await compact.trigger('click');
    await flushPromises();
    expect(compact.attributes('aria-expanded')).toBe('true');
    expect(wrapper.get('button[aria-label="planned.subscriptions.actions.more"]').element).toBe(compact.element);
    const openContent = document.querySelector('[role="dialog"][data-state="open"]')!;
    expect(openContent).not.toBeNull();
    const deleteButton = Array.from(openContent.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('planned.subscriptions.deleteSubscription'),
    );
    deleteButton!.click();
    await flushPromises();
    expect(order).toEqual([true, false, 'delete']);
    expect(compact.attributes('aria-expanded')).toBe('false');
  } finally {
    wrapper.unmount();
  }
});

it('keeps completed distinct from paused and shows only the existing desktop delete intent after completion', async () => {
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: { en: {} },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(SubscriptionDetailHeader, {
    props: {
      subscription: buildSubscription({ isActive: false }),
      isCompleted: true,
      isToggling: false,
      actionsOpen: false,
    },
    global: { plugins: [i18n] },
  });
  try {
    expect(wrapper.text()).toContain('planned.subscriptions.completed');
    expect(wrapper.text()).not.toContain('planned.subscriptions.paused');
    const [deleteButton] = wrapper.findAll('.lg\\:flex button');
    expect(wrapper.findAll('.lg\\:flex button')).toHaveLength(1);
    await deleteButton!.trigger('click');
    expect(wrapper.emitted('delete')).toEqual([[]]);
    expect(wrapper.emitted('toggle-active')).toBeUndefined();
  } finally {
    wrapper.unmount();
  }
});
