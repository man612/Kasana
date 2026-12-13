// @vitest-environment jsdom
import { USER_CATEGORIES } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { expect, it, vi } from 'vitest';
import { defineComponent, h, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import TransactionCategorySection from './transaction-category-section.vue';

it('forwards exact effective choices and error, exposes the same focus target, and emits typed category/split intent only', async () => {
  const selected = USER_CATEGORIES[0]!;
  const next = USER_CATEGORIES[1]!;
  const unlisted = new Set([next.id]);
  const scopedCategories = { [selected.id]: selected, [next.id]: next };
  const capture = vi.fn();
  const CategorySelectField = defineComponent({
    props: ['modelValue', 'values', 'categoriesMap', 'sharedOwnerUsername', 'unlistedIds', 'errorMessage'],
    emits: ['update:model-value'],
    setup(props, { expose, slots, emit }) {
      capture(props);
      const opener = ref<HTMLButtonElement>();
      expose({ focus: () => opener.value?.focus() });
      return () =>
        h('div', {}, [
          h('button', {
            ref: opener,
            'aria-label': 'Choose fixture category',
            onClick: () => emit('update:model-value', next),
          }),
          slots['field-right']?.(),
        ]);
    },
  });
  const host = document.createElement('div');
  document.body.append(host);
  const view = mount(TransactionCategorySection, {
    attachTo: host,
    props: {
      category: selected,
      categories: [selected, next],
      categoriesMap: scopedCategories,
      sharedOwnerUsername: 'fixture-owner',
      unlistedCategoryIds: unlisted,
      categoryErrorMessage: 'Required',
      isFormFieldsDisabled: false,
      hasSplits: true,
      isMultiAccount: false,
      isCategoryDeleted: false,
      splitsTotal: 5600,
      splitCount: 3,
      currencyCode: 'IDR',
    },
    global: {
      stubs: { CategorySelectField },
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              dialogs: { manageTransaction: { form: { splitInfo: '{count} split shares' } } },
            },
          },
        }),
      ],
    },
  });
  try {
    expect(capture).toHaveBeenCalledWith(
      expect.objectContaining({
        modelValue: selected,
        values: [selected, next],
        categoriesMap: scopedCategories,
        sharedOwnerUsername: 'fixture-owner',
        unlistedIds: unlisted,
        errorMessage: 'Required',
      }),
    );
    const trigger = view.get('[aria-label="Choose fixture category"]');
    view.vm.focus();
    expect(document.activeElement).toBe(trigger.element);
    expect(view.emitted('pick-category')).toBeUndefined();
    expect(view.emitted('open-split')).toBeUndefined();
    await trigger.trigger('click');
    expect(view.emitted('pick-category')).toEqual([[next]]);
    await view.get('[data-test="split-toggle"]').trigger('click');
    expect(view.emitted('open-split')).toEqual([[]]);
    expect(view.get('[data-test="split-toggle"]').attributes('aria-haspopup')).toBe('dialog');
    expect(view.text()).toContain('3 split shares');
    await view.setProps({ isMultiAccount: true });
    expect(view.get('[data-test="split-toggle"]').attributes('disabled')).toBeDefined();
    await view.get('[data-test="split-toggle"]').trigger('click');
    expect(view.emitted('open-split')).toHaveLength(1);
  } finally {
    view.unmount();
    host.remove();
  }
});
