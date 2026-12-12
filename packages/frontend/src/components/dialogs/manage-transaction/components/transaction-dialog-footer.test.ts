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

it('keeps the desktop edit action and name stable through pending and recovery, separately from the delete restriction', async () => {
  const view = mount(TransactionDialogFooter, {
    attachTo: document.body,
    props: {
      isMobileView: false,
      isMac: false,
      canDelete: false,
      isDeleteBlockedByPayment: true,
      isDuplicateVisible: false,
      isReadOnly: false,
      isFormFieldsDisabled: false,
      isFormCreation: false,
      isEditUnchanged: true,
      isSubmitDisabled: true,
      hasRequiredMissing: false,
      isLoading: false,
      isCreateMoreAvailable: false,
    },
    global: { plugins: [i18n()] },
  });
  try {
    const save = () => view.get<HTMLButtonElement>(`button[aria-label="${formKey}editAriaLabel"]`);
    const initial = save().element;
    const deleteSelector = `button[aria-label="${formKey}deleteAriaLabel"]`;

    expect(view.text()).toContain(formKey + 'deleteBlockedByPayment');
    expect(view.find(deleteSelector).exists()).toBe(false);
    expect(view.text()).not.toContain('common.actions.cancel');
    expect(save().text()).toContain(formKey + 'editButton');
    expect(save().element.disabled).toBe(true);
    expect(save().attributes('aria-disabled')).toBeUndefined();
    expect(save().get('kbd').attributes('aria-hidden')).toBe('true');
    expect(save().get('kbd').text()).toContain('Ctrl');
    save().element.click();
    expect(view.emitted('submit')).toBeUndefined();

    await view.setProps({ isEditUnchanged: false, isSubmitDisabled: false });
    expect(save().element).toBe(initial);
    save().element.click();
    expect(view.emitted('submit')).toEqual([[]]);

    await view.setProps({ isLoading: true, isSubmitDisabled: true, isFormFieldsDisabled: true });
    expect(save().element).toBe(initial);
    expect(save().text()).toContain(formKey + 'loadingButton');
    expect(save().text()).not.toContain(formKey + 'editButton');
    expect(save().attributes('aria-label')).toBe(formKey + 'editAriaLabel');
    expect(save().element.disabled).toBe(true);
    expect(view.find(deleteSelector).exists()).toBe(false);
    save().element.click();
    expect(view.emitted('submit')).toEqual([[]]);
    expect(view.emitted('open-delete')).toBeUndefined();

    await view.setProps({ isLoading: false, isSubmitDisabled: false, isFormFieldsDisabled: false });
    expect(save().element).toBe(initial);
    expect(save().element.disabled).toBe(false);
    expect(save().text()).toContain(formKey + 'editButton');
    expect(save().text()).not.toContain(formKey + 'loadingButton');
    expect(view.text()).toContain(formKey + 'deleteBlockedByPayment');
    save().element.click();
    expect(view.emitted('submit')).toEqual([[], []]);
    expect(view.emitted('request-close')).toBeUndefined();
  } finally {
    view.unmount();
  }
});
