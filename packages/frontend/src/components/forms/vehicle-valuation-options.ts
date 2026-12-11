import { DEPRECIATION_PRESET_TRANSLATION_KEYS } from '@/common/const/vehicle-classes-verbose';
import { DEPRECIATION_PRESET, VEHICLE_TYPES, type VehicleType } from '@bt/shared/types';
import { computed } from 'vue';

function allowedVehiclePresets(type: VehicleType | null): DEPRECIATION_PRESET[] {
  const info = type ? VEHICLE_TYPES[type] : null;
  if (info?.group === 'fictional') return [DEPRECIATION_PRESET.manual];
  if (info?.vehicleClass === null) return [DEPRECIATION_PRESET.manual, DEPRECIATION_PRESET.straightLine];
  return Object.values(DEPRECIATION_PRESET);
}

function hasVehicleAnnualRate(preset: DEPRECIATION_PRESET) {
  return preset === DEPRECIATION_PRESET.custom || preset === DEPRECIATION_PRESET.straightLine;
}

export function useVehicleDepreciationOptions({
  form,
  translate,
}: {
  form: { readonly vehicleType: VehicleType | null; readonly depreciationPreset: DEPRECIATION_PRESET };
  translate: (key: string) => string;
}) {
  const allowedPresets = computed(() => allowedVehiclePresets(form.vehicleType));
  const effectivePreset = computed(() =>
    allowedPresets.value.includes(form.depreciationPreset) ? form.depreciationPreset : DEPRECIATION_PRESET.manual,
  );
  const depreciationPresetOptions = computed(() =>
    allowedPresets.value.map((value) => ({ label: translate(DEPRECIATION_PRESET_TRANSLATION_KEYS[value]), value })),
  );
  const selectedDepreciationPreset = computed(
    () => depreciationPresetOptions.value.find(({ value }) => effectivePreset.value === value) ?? null,
  );
  const showCustomRate = computed(() => hasVehicleAnnualRate(effectivePreset.value));
  const isManual = computed(() => effectivePreset.value === DEPRECIATION_PRESET.manual);
  const depreciationHintKey = computed(() =>
    isManual.value
      ? 'forms.createVehicle.manualHint'
      : effectivePreset.value === DEPRECIATION_PRESET.straightLine
        ? 'forms.createVehicle.accountingHint'
        : 'forms.createVehicle.estimateHint',
  );

  return {
    depreciationHintKey,
    depreciationPresetOptions,
    effectivePreset,
    isManual,
    selectedDepreciationPreset,
    showCustomRate,
  };
}
