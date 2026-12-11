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
  cleanup.push(() => {
    if (wrapper.exists()) wrapper.unmount();
  });
  return { form, disabled, error, success, details: result!, wrapper };
}
function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

function mockLocation() {
  const callbacks: { success: PositionCallback; failure: PositionErrorCallback | null | undefined }[] = [];
  const getCurrentPosition = vi.fn((success: PositionCallback, failure?: PositionErrorCallback | null) => {
    callbacks.push({ success, failure });
  });
  vi.stubGlobal('navigator', { geolocation: { getCurrentPosition } });
  const position = (latitude: number, longitude: number): GeolocationPosition => {
    const data = {
      latitude,
      longitude,
      accuracy: 1,
      altitude: null,
      altitudeAccuracy: null,
      heading: null,
      speed: null,
    };
    const coords = { ...data, toJSON: () => data };
    const result = { coords, timestamp: 0, toJSON: () => ({ coords: data, timestamp: 0 }) };
    return result;
  };
  return { callbacks, getCurrentPosition, position };
}

describe('transaction details boundary', () => {
  it('ignores an older paste after a newer paste and after a manual edit', async () => {
    const s = setup();
    const first = deferred<string>();
    const second = deferred<string>();
    const third = deferred<string>();
    const readText = vi
      .fn()
      .mockReturnValueOnce(first.promise)
      .mockReturnValueOnce(second.promise)
      .mockReturnValueOnce(third.promise);
    vi.stubGlobal('navigator', { clipboard: { readText } });
    const pendingFirst = s.details.pasteExternalUrl();
    const pendingSecond = s.details.pasteExternalUrl();
    second.resolve('https://example.com/new');
    await pendingSecond;
    first.resolve('https://example.com/old');
    await pendingFirst;
    expect(s.form.value.externalUrl).toBe('https://example.com/new');
    const pendingThird = s.details.pasteExternalUrl();
    s.form.value.externalUrl = 'https://example.com/manual';
    third.resolve('https://example.com/late');
    await pendingThird;
    expect(s.form.value.externalUrl).toBe('https://example.com/manual');
  });

  it('ignores paste results and errors after disable, clear or disposal', async () => {
    const s = setup();
    const a = deferred<string>();
    const b = deferred<string>();
    const c = deferred<string>();
    const readText = vi
      .fn()
      .mockReturnValueOnce(a.promise)
      .mockReturnValueOnce(b.promise)
      .mockReturnValueOnce(c.promise);
    vi.stubGlobal('navigator', { clipboard: { readText } });
    const first = s.details.pasteExternalUrl();
    s.disabled.value = true;
    s.disabled.value = false;
    a.resolve('https://example.com/stale');
    await first;
    const second = s.details.pasteExternalUrl();
    s.details.clearExternalUrl();
    b.resolve('https://example.com/cleared');
    await second;
    const third = s.details.pasteExternalUrl();
    s.wrapper.unmount();
    c.reject(new Error('stale permission error'));
    await third;
    expect(s.form.value.externalUrl).toBeUndefined();
    expect(s.error).not.toHaveBeenCalled();
  });

  it('ignores superseded location callbacks while preserving the active request and zero coordinates', () => {
    const s = setup();
    const geo = mockLocation();
    s.details.useCurrentLocation();
    s.details.useCurrentLocation();
    expect(s.details.isLocating.value).toBe(true);
    geo.callbacks[0]!.success(geo.position(1, 2));
    expect(s.form.value.latitude).toBeUndefined();
    expect(s.details.isLocating.value).toBe(true);
    geo.callbacks[1]!.success(geo.position(0, 0));
    expect(s.form.value).toMatchObject({ latitude: 0, longitude: 0 });
    expect(s.details.isLocating.value).toBe(false);
  });

  it('keeps cleared or explicitly picked locations when older permission callbacks arrive', () => {
    const s = setup();
    const geo = mockLocation();
    s.details.useCurrentLocation();
    s.details.clearLocation();
    geo.callbacks[0]!.success(geo.position(1, 2));
    expect(s.form.value).toMatchObject({ latitude: null, longitude: null });
    expect(s.details.isLocating.value).toBe(false);
    s.details.useCurrentLocation();
    s.details.applyPickedLocation({ latitude: 0, longitude: 0, label: 'Picked' });
    geo.callbacks[1]!.success(geo.position(3, 4));
    expect(s.form.value).toMatchObject({ latitude: 0, longitude: 0 });
    expect(s.details.isLocating.value).toBe(false);
    expect(setKnownLabel).toHaveBeenCalledExactlyOnceWith({ latitude: 0, longitude: 0, label: 'Picked' });
  });

  it('reports an active location error, but not an error from a superseded request', () => {
    const s = setup();
    const geo = mockLocation();
    const error: GeolocationPositionError = {
      code: 1,
      message: 'Denied',
      PERMISSION_DENIED: 1,
      POSITION_UNAVAILABLE: 2,
      TIMEOUT: 3,
    };
    s.details.useCurrentLocation();
    s.details.useCurrentLocation();
    geo.callbacks[0]!.failure?.(error);
    expect(s.error).not.toHaveBeenCalled();
    expect(s.details.isLocating.value).toBe(true);
    geo.callbacks[1]!.failure?.(error);
    expect(s.error).toHaveBeenCalledExactlyOnceWith('dialogs.manageTransaction.form.location.denied');
    expect(s.details.isLocating.value).toBe(false);
  });

  it('does not request location for a disabled form and ignores callbacks after disposal', () => {
    const s = setup();
    const geo = mockLocation();
    s.disabled.value = true;
    s.details.useCurrentLocation();
    expect(geo.getCurrentPosition).not.toHaveBeenCalled();
    s.disabled.value = false;
    s.details.useCurrentLocation();
    s.wrapper.unmount();
    geo.callbacks[0]!.success(geo.position(1, 2));
    expect(s.form.value.latitude).toBeUndefined();
    expect(s.details.isLocating.value).toBe(false);
  });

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
