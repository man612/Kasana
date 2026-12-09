import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';

import BudgetGridAmountHeaders from './budget-grid-amount-headers.vue';

describe('budget grid amount headers', () => {
  it('renders four direct grid cells in order and updates localized labels without a wrapper', async () => {
    const i18n = createI18n({
      legacy: false,
      locale: 'en',
      messages: {
        en: { budgetPlans: { grid: { assigned: 'Assigned', activity: 'Activity', available: 'Available' } } },
        id: { budgetPlans: { grid: { assigned: 'Alokasi', activity: 'Aktivitas', available: 'Tersedia' } } },
      },
    });
    const wrapper = mount(defineComponent({ setup: () => () => h('div', [h(BudgetGridAmountHeaders)]) }), {
      global: { plugins: [i18n] },
    });
    try {
      const cells = () => [...wrapper.element.children];
      expect(cells().map((cell) => cell.tagName)).toEqual(['SPAN', 'SPAN', 'SPAN', 'SPAN']);
      expect(cells().map((cell) => cell.textContent)).toEqual(['Assigned', 'Activity', 'Available', '']);
      expect(cells().map((cell) => cell.className)).toEqual(['text-right', 'text-right', 'text-right', '']);
      i18n.global.locale.value = 'id';
      await wrapper.vm.$nextTick();
      expect(cells().map((cell) => cell.textContent)).toEqual(['Alokasi', 'Aktivitas', 'Tersedia', '']);
    } finally {
      wrapper.unmount();
    }
  });
});
