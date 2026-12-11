import type { FormattedCategory } from '@/common/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { computed, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import CategorySelectField from './category-select-field.vue';

const viewport = vi.hoisted(() => ({ mobile: false }));
vi.mock('@/composable/window-breakpoints', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/composable/window-breakpoints')>()),
  useWindowBreakpoints: () => computed(() => viewport.mobile),
}));
vi.mock('@/composable/use-keyboard-viewport', () => ({ useKeyboardViewport: () => ref(undefined) }));
vi.mock('@/components/common/category-circle.vue', () => ({
  default: { props: ['category', 'categoriesMap'], template: '<span data-circle />' },
}));

const category = { id: 'a', name: 'Food', subCategories: [] } as unknown as FormattedCategory;
const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup(mobile: boolean) {
  viewport.mobile = mobile;
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: {
      en: {
        fields: { categorySelect: { selectCategoryLabel: 'Select category', clearSelectionLabel: 'Clear category' } },
      },
      id: {
        fields: { categorySelect: { selectCategoryLabel: 'Pilih kategori', clearSelectionLabel: 'Hapus kategori' } },
      },
    },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(CategorySelectField, {
    props: { values: [category], modelValue: category, clearable: true, placeholder: 'Choose' },
    global: { plugins: [i18n] },
  });
  cleanup.push(() => wrapper.unmount());
  return { wrapper, i18n };
}

describe('category select shared trigger presentation', () => {
  it.each([false, true])('keeps clear outside the trigger and emits only null (mobile=%s)', async (mobile) => {
    const { wrapper, i18n } = setup(mobile);
    const trigger = wrapper.get('button[aria-label="Select category"]');
    const clear = wrapper.get('button[aria-label="Clear category"]');
    expect(trigger.text()).toContain('Food');
    expect(trigger.element.contains(clear.element)).toBe(false);
    expect(trigger.attributes('aria-expanded')).toBe('false');
    i18n.global.locale.value = 'id';
    await vi.waitFor(() => expect(trigger.attributes('aria-label')).toBe('Pilih kategori'));
    await wrapper.get('button[aria-label="Hapus kategori"]').trigger('click');
    expect(wrapper.emitted('update:model-value')).toEqual([[null]]);
    expect(trigger.attributes('aria-expanded')).toBe('false');
    expect(trigger.text()).toContain('Choose');
  });

  it.each([false, true])('keeps native disabled state and hides clear (mobile=%s)', async (mobile) => {
    const { wrapper } = setup(mobile);
    await wrapper.setProps({ disabled: true });
    expect(wrapper.get('button[aria-label="Select category"]').attributes('disabled')).toBeDefined();
    expect(wrapper.find('button[aria-label="Clear category"]').exists()).toBe(false);
    expect(wrapper.emitted('update:model-value')).toBeUndefined();
  });
});
