import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useTransactionDetails } from './use-transaction-details';

const { setKnownLabel } = vi.hoisted(() => ({ setKnownLabel: vi.fn() }));
vi.mock('./use-map-picker-setting', () => ({ useMapPickerSetting: () => ({ enabled: ref(false) }) }));
vi.mock('./use-reverse-geocoded-label', () => ({
  useReverseGeocodedLabel: () => ({ label: ref(null), setKnownLabel }),
}));

const cleanup: Array<() => void> = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
  vi.clearAllMocks();
});
function setup() {
  const form = ref<UI_FORM_STRUCT>({
    amount: 10,
    account: null,
    category: null,
    time: new Date(2025, 0, 1),
    paymentType: null,
    type: FORM_TYPES.expense,
    refundedByTxs: undefined,
    refundsTx: undefined,
    originalCurrency: null,
  });
  const disabled = ref(false);
  const error = vi.fn();
  const success = vi.fn();
  let result: ReturnType<typeof useTransactionDetails> | undefined;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        result = useTransactionDetails({
          form,
          isFormFieldsDisabled: disabled,
          t,
          addErrorNotification: error,
          addSuccessNotification: success,
        });
        return () => null;
      },
    }),
    {
      global: {
        plugins: [
          createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
        ],
      },
    },
  );
  cleanup.push(() => wrapper.unmount());
  return { form, disabled, error, success, details: result! };
}
describe('transaction details boundary', () => {
  it('pastes and copies a trimmed URL, respects disabled input, and rejects unsafe preview links', async () => {
    const { form, disabled, details, success } = setup();
    const readText = vi.fn().mockResolvedValue(' https://example.com/receipt ');
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { clipboard: { readText, writeText } });
    disabled.value = true;
    await details.pasteExternalUrl();
    expect(readText).not.toHaveBeenCalled();
    disabled.value = false;
    await details.pasteExternalUrl();
    expect(form.value.externalUrl).toBe('https://example.com/receipt');
    expect(details.externalUrlHref.value).toBe('https://example.com/receipt');
    await details.copyExternalUrl();
    expect(writeText).toHaveBeenCalledExactlyOnceWith('https://example.com/receipt');
    expect(success).toHaveBeenCalledTimes(1);
    form.value.externalUrl = 'javascript:alert(1)';
    expect(details.externalUrlHref.value).toBeNull();
    details.clearExternalUrl();
    expect(form.value.externalUrl).toBeUndefined();
  });

  it('retains existing URL when clipboard access rejects', async () => {
    const { form, details, error } = setup();
    form.value.externalUrl = 'https://example.com';
    vi.stubGlobal('navigator', { clipboard: { readText: vi.fn().mockRejectedValue(new Error('Denied')) } });
    await details.pasteExternalUrl();
    expect(form.value.externalUrl).toBe('https://example.com');
    expect(error).toHaveBeenCalledExactlyOnceWith('dialogs.manageTransaction.form.externalUrlClipboardFailed');
  });

  it('sets a picked coordinate pair and label without requesting the device location', () => {
    const { form, details } = setup();
    expect(details.isMapPickerEnabled.value).toBe(false);
    details.applyPickedLocation({ latitude: 0, longitude: 0, label: 'Synthetic location' });
    expect(form.value).toMatchObject({ latitude: 0, longitude: 0 });
    expect(setKnownLabel).toHaveBeenCalledExactlyOnceWith({ latitude: 0, longitude: 0, label: 'Synthetic location' });
    expect(details.locationMapUrl.value).not.toBeNull();
    details.clearLocation();
    expect(form.value).toMatchObject({ latitude: null, longitude: null });
    expect(details.locationMapUrl.value).toBeNull();
  });
});
