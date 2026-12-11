// @vitest-environment jsdom
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';

import TransactionDialogFooter from './transaction-dialog-footer.vue';

const formKey = 'dialogs.manageTransaction.form.';
const i18n = () =>
  createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } });

it('supports advisory missing-fields validation, hard disabling, and host-owned confirmation order in the footer', async () => {
  const view = mount(TransactionDialogFooter, {
    props: {
      isMobileView: true,
      isMac: false,
      canDelete: true,
      isDeleteBlockedByPayment: false,
      isDuplicateVisible: true,
      isReadOnly: false,
      isFormFieldsDisabled: false,
      isFormCreation: true,
      isEditUnchanged: false,
      isSubmitDisabled: false,
      hasRequiredMissing: true,
      isLoading: false,
      isCreateMoreAvailable: false,
    },
    slots: { default: () => h('div', { 'data-confirmation-owner': '' }) },
    global: {
      plugins: [i18n()],
      stubs: {
        DesktopOnlyTooltip: defineComponent({
          setup(_, { slots }) {
            return () => slots.default?.();
          },
        }),
      },
    },
  });
  try {
    const submit = view.get(`button[aria-label="${formKey}createAriaLabel"]`);
    expect(submit.attributes('aria-disabled')).toBe('true');
    expect(submit.attributes('disabled')).toBeUndefined();
    expect(submit.attributes('title')).toBe(formKey + 'requiredSubmitHelp');
    await submit.trigger('click');
    expect(view.emitted('submit')).toEqual([[]]);
    const deleteButton = view.get(`button[aria-label="${formKey}deleteAriaLabel"]`);
    expect(view.get('[data-confirmation-owner]').element.previousElementSibling).toBe(deleteButton.element);
    await deleteButton.trigger('click');
    expect(view.emitted('open-delete')).toEqual([[]]);
    const cancel = view.findAll('button').find((b) => b.text() === 'common.actions.cancel');
    await cancel!.trigger('click');
    expect(view.emitted('request-close')).toEqual([[]]);
    expect(view.emitted('close-modal')).toBeUndefined();
    await view.setProps({ isSubmitDisabled: true, hasRequiredMissing: false });
    expect(submit.attributes('disabled')).toBeDefined();
    await submit.trigger('click');
    expect(view.emitted('submit')).toHaveLength(1);
    await view.setProps({ isCreateMoreAvailable: true, createMore: false });
    const toggle = view.get('[role="switch"]');
    expect(toggle.attributes('aria-checked')).toBe('false');
    await toggle.trigger('click');
    expect(view.emitted('update:create-more')).toEqual([[true]]);
    expect(toggle.attributes('aria-checked')).toBe('false'); // Host owns the value.
    await view.setProps({ isReadOnly: true });
    expect(view.find(`button[aria-label="${formKey}createAriaLabel"]`).exists()).toBe(false);
    expect(view.find(`button[aria-label="${formKey}deleteAriaLabel"]`).exists()).toBe(true);
  } finally {
    view.unmount();
  }
});
