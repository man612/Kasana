// @vitest-environment jsdom
import InputField from '@/components/fields/input-field.vue';
import { mount } from '@vue/test-utils';
import { expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import { createI18n } from 'vue-i18n';

import LocationPickerDialog from './location-picker-dialog.vue';
import TransactionLocationFields from './transaction-location-fields.vue';
import TransactionOptionalFieldsMenu from './transaction-optional-fields-menu.vue';
import TransactionReferenceFields from './transaction-reference-fields.vue';

const formKey = 'dialogs.manageTransaction.form.';
const i18n = () =>
  createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } });

it('keeps reference and URL control order, conditional clipboard buttons, safe-link attrs and exact field events', async () => {
  const view = mount(TransactionReferenceFields, {
    props: {
      url: undefined,
      reference: 'REF-19',
      showUrl: true,
      showReference: true,
      canUseClipboard: true,
      isFormFieldsDisabled: false,
      externalUrlHref: null,
      urlRemoveLabelKey: formKey + 'externalUrlLabel',
      referenceRemoveLabelKey: formKey + 'externalReferenceLabel',
      externalReferenceErrorMessage: 'Reference invalid',
    },
    global: { plugins: [i18n()] },
  });
  try {
    expect(view.findAll('[data-optional-field]').map((x) => x.attributes('data-optional-field'))).toEqual([
      'externalUrl',
      'externalReference',
    ]);
    expect(view.find('a').exists()).toBe(false);
    const [urlInput, referenceInput] = view.findAllComponents(InputField);
    expect(urlInput!.props('type')).toBe('url');
    expect(referenceInput!.props('modelValue')).toBe('REF-19');
    expect(referenceInput!.props('errorMessage')).toBe('Reference invalid');
    await view.get(`button[aria-label="${formKey}externalUrlPaste"]`).trigger('click');
    expect(view.emitted('paste-url')).toEqual([[]]);
    urlInput!.vm.$emit('update:modelValue', 'https://example.invalid/receipt');
    referenceInput!.vm.$emit('update:modelValue', 'REF-20');
    await urlInput!.get('input').trigger('blur');
    await referenceInput!.get('input').trigger('blur');
    expect(view.emitted('update:url')).toEqual([['https://example.invalid/receipt']]);
    expect(view.emitted('update:reference')).toEqual([['REF-20']]);
    expect(view.emitted('touch-url')).toEqual([[]]);
    expect(view.emitted('touch-reference')).toEqual([[]]);
    await view.setProps({ url: 'https://example.invalid/receipt', externalUrlHref: 'https://example.invalid/receipt' });
    const anchor = view.get('a');
    expect(anchor.attributes('href')).toBe('https://example.invalid/receipt');
    expect(anchor.attributes('target')).toBe('_blank');
    expect(anchor.attributes('rel')).toBe('noopener noreferrer');
    await view.get(`button[aria-label="${formKey}externalUrlCopy"]`).trigger('click');
    expect(view.emitted('copy-url')).toEqual([[]]);
    await view.get(`button[aria-label="${formKey}externalUrlClear"]`).trigger('click');
    expect(view.emitted('clear-url')).toEqual([[]]);
    expect(view.emitted('update:url')).toHaveLength(1); // Clipboard/clear policy remains outside this leaf.
    await view.setProps({ showUrl: false });
    expect(view.findAll('[data-optional-field]').map((x) => x.attributes('data-optional-field'))).toEqual([
      'externalReference',
    ]);
  } finally {
    view.unmount();
  }
});

it('passes the identical entering field DOM element back to the dialog reveal owner', async () => {
  const view = mount(TransactionReferenceFields, {
    props: {
      url: undefined,
      reference: undefined,
      showUrl: false,
      showReference: false,
      canUseClipboard: false,
      isFormFieldsDisabled: false,
      externalUrlHref: null,
      urlRemoveLabelKey: formKey + 'externalUrlLabel',
      referenceRemoveLabelKey: formKey + 'externalReferenceLabel',
    },
    global: { plugins: [i18n()], stubs: { transition: false } },
  });
  try {
    await view.setProps({ showReference: true });
    const field = view.get('[data-optional-field="externalReference"]');
    await vi.waitFor(() =>
      expect(view.emitted('after-enter')?.[0]?.[0]).toBe(field.element.closest('.lajur-flow-row')),
    );
  } finally {
    view.unmount();
  }
});

it('keeps the optional location dialog mounted only with its field and forwards zero/null/model and picker intent', async () => {
  const view = mount(TransactionLocationFields, {
    props: {
      latitude: 0,
      longitude: null,
      open: false,
      showLocation: true,
      isFormFieldsDisabled: false,
      isLocating: false,
      isLocationFilled: true,
      locationMapUrl: null,
      locationLabel: 'Synthetic location',
      removeLabelKey: formKey + 'location.label',
    },
    global: { plugins: [i18n()], stubs: { LocationPickerDialog: true } },
  });
  try {
    const dialog = view.getComponent(LocationPickerDialog);
    expect(dialog.props()).toMatchObject({ latitude: 0, longitude: null, open: false });
    expect(view.text()).toContain('Synthetic location');
    const [lat, lng] = view.findAllComponents(InputField);
    lat!.vm.$emit('update:modelValue', null);
    lng!.vm.$emit('update:modelValue', 0);
    expect(view.emitted('update:latitude')).toEqual([[null]]);
    expect(view.emitted('update:longitude')).toEqual([[0]]);
    await view.get(`button[aria-label="${formKey}location.pickOnMap"]`).trigger('click');
    expect(view.emitted('update:open')).toEqual([[true]]);
    const selected = { latitude: 2.5, longitude: -4, label: null };
    dialog.vm.$emit('select', selected);
    dialog.vm.$emit('update:open', false);
    expect(view.emitted('select-location')).toEqual([[selected]]);
    expect(view.emitted('update:open')).toEqual([[true], [false]]);
    expect(view.emitted('update:latitude')).toHaveLength(1); // Network/location authority stays outside this leaf.
    await view.setProps({ showLocation: false });
    expect(view.findComponent(LocationPickerDialog).exists()).toBe(false);
  } finally {
    view.unmount();
  }
});

it('forwards chip callback and exact close autofocus event rather than opening the field itself', async () => {
  const Icon = defineComponent({ render: () => null });
  const select = vi.fn();
  const PopoverContent = defineComponent({
    name: 'PopoverContent',
    emits: ['close-auto-focus'],
    setup(_, { slots }) {
      return () => slots.default?.();
    },
  });
  const pass = defineComponent({
    setup(_, { slots }) {
      return () => slots.default?.();
    },
  });
  const view = mount(TransactionOptionalFieldsMenu, {
    props: {
      open: true,
      chips: [{ key: 'location', icon: Icon, labelKey: 'Test chip', onClick: select }],
      visibleExtraFields: 1,
      isFormFieldsDisabled: false,
    },
    global: { plugins: [i18n()], stubs: { Popover: pass, PopoverTrigger: pass, PopoverContent } },
  });
  try {
    const chip = view.findAll('button').find((b) => b.text() === 'Test chip');
    expect(chip).toBeDefined();
    await chip!.trigger('click');
    expect(view.emitted('select')).toEqual([[select]]);
    expect(select).not.toHaveBeenCalled();
    const closeEvent = new Event('focus', { cancelable: true });
    view.getComponent(PopoverContent).vm.$emit('close-auto-focus', closeEvent);
    expect(view.emitted('close-auto-focus')).toEqual([[closeEvent]]);
    expect(closeEvent.defaultPrevented).toBe(false);
  } finally {
    view.unmount();
  }
});
