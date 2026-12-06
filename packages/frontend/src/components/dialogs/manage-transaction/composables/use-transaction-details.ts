import { roundCoordinate } from '@/common/utils/coordinates';
import { isHttpUrl } from '@/common/utils/external-url';
import { buildMapUrl } from '@/common/utils/map-url';
import type { useNotificationCenter } from '@/components/notification-center';
import { computed, onScopeDispose, ref, watch, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import type { UI_FORM_STRUCT } from '../types';
import { resolveFormLocation } from '../utils/resolve-form-location';
import { useMapPickerSetting } from './use-map-picker-setting';
import { useReverseGeocodedLabel } from './use-reverse-geocoded-label';

export function useTransactionDetails({
  form,
  isFormFieldsDisabled,
  t,
  addErrorNotification,
  addSuccessNotification,
}: {
  form: Ref<UI_FORM_STRUCT>;
  isFormFieldsDisabled: Readonly<Ref<boolean>>;
  t: ReturnType<typeof useI18n>['t'];
  addErrorNotification: ReturnType<typeof useNotificationCenter>['addErrorNotification'];
  addSuccessNotification: ReturnType<typeof useNotificationCenter>['addSuccessNotification'];
}) {
  let disposed = false;
  let pasteVersion = 0;
  let locationVersion = 0;
  const isLocating = ref(false);
  const cancelLocation = () => {
    locationVersion += 1;
    isLocating.value = false;
  };
  // Invalidate immediately, even if the user changes a value back before the
  // browser permission prompt resolves. A replaced form is a different draft.
  watch(
    [form, () => form.value.externalUrl, isFormFieldsDisabled],
    () => {
      pasteVersion += 1;
    },
    { flush: 'sync' },
  );
  watch([form, () => form.value.latitude, () => form.value.longitude, isFormFieldsDisabled], cancelLocation, {
    flush: 'sync',
  });
  onScopeDispose(() => {
    disposed = true;
    pasteVersion += 1;
    cancelLocation();
  });

  const canUseClipboard = computed(() => typeof navigator !== 'undefined' && Boolean(navigator.clipboard));
  const pasteExternalUrl = async () => {
    if (disposed || isFormFieldsDisabled.value || !navigator.clipboard?.readText) return;
    const version = ++pasteVersion;
    try {
      const text = (await navigator.clipboard.readText()).trim();
      if (!disposed && version === pasteVersion && !isFormFieldsDisabled.value && text) form.value.externalUrl = text;
    } catch {
      if (!disposed && version === pasteVersion) {
        addErrorNotification(t('dialogs.manageTransaction.form.externalUrlClipboardFailed'));
      }
    }
  };
  const copyExternalUrl = async () => {
    const value = form.value.externalUrl?.trim();
    if (disposed || !value || !navigator.clipboard?.writeText) return;
    try {
      await navigator.clipboard.writeText(value);
      if (!disposed) addSuccessNotification(t('dialogs.manageTransaction.form.externalUrlCopied'));
    } catch {
      if (!disposed) addErrorNotification(t('dialogs.manageTransaction.form.externalUrlClipboardFailed'));
    }
  };
  const clearExternalUrl = () => {
    pasteVersion += 1;
    form.value.externalUrl = undefined;
  };
  const externalUrlHref = computed(() => {
    const value = form.value.externalUrl?.trim();
    return value && isHttpUrl(value) ? value : null;
  });

  const locationMapUrl = computed(() => {
    const location = resolveFormLocation(form.value);
    return location ? buildMapUrl(location) : null;
  });

  const useCurrentLocation = () => {
    if (disposed || isFormFieldsDisabled.value) return;
    if (!navigator.geolocation) {
      addErrorNotification(t('dialogs.manageTransaction.form.location.unsupported'));
      return;
    }
    const version = ++locationVersion;
    isLocating.value = true;
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        if (disposed || version !== locationVersion || isFormFieldsDisabled.value) return;
        form.value.latitude = roundCoordinate({ value: coords.latitude });
        form.value.longitude = roundCoordinate({ value: coords.longitude });
        isLocating.value = false;
      },
      (error) => {
        if (disposed || version !== locationVersion || isFormFieldsDisabled.value) return;
        const key = error.code === error.PERMISSION_DENIED ? 'denied' : 'unavailable';
        addErrorNotification(t(`dialogs.manageTransaction.form.location.${key}`));
        isLocating.value = false;
      },
      { enableHighAccuracy: true, timeout: 10_000 },
    );
  };
  const clearLocation = () => {
    cancelLocation();
    form.value.latitude = null;
    form.value.longitude = null;
  };

  const { enabled: isMapPickerEnabled } = useMapPickerSetting();
  const isLocationPickerOpen = ref(false);

  const { label: locationLabel, setKnownLabel: setKnownLocationLabel } = useReverseGeocodedLabel({
    latitude: computed(() => form.value.latitude),
    longitude: computed(() => form.value.longitude),
    enabled: isMapPickerEnabled,
  });

  const applyPickedLocation = ({
    latitude,
    longitude,
    label,
  }: {
    latitude: number;
    longitude: number;
    label: string | null;
  }) => {
    cancelLocation();
    const rounded = {
      latitude: roundCoordinate({ value: latitude }),
      longitude: roundCoordinate({ value: longitude }),
    };
    form.value.latitude = rounded.latitude;
    form.value.longitude = rounded.longitude;
    setKnownLocationLabel({ ...rounded, label });
  };

  return {
    canUseClipboard,
    pasteExternalUrl,
    copyExternalUrl,
    clearExternalUrl,
    externalUrlHref,
    locationMapUrl,
    isLocating,
    useCurrentLocation,
    clearLocation,
    isMapPickerEnabled,
    isLocationPickerOpen,
    locationLabel,
    applyPickedLocation,
  };
}
