import { api } from '@/api/_api';
import type { VehicleModel } from '@/api/vehicles';
import CreateVehicleDialog from '@/components/dialogs/create-vehicle-dialog.vue';
import EditVehicleDialog from '@/components/dialogs/edit-vehicle-dialog.vue';
import DateField from '@/components/fields/date-field.vue';
import InputField from '@/components/fields/input-field.vue';
import OptionPickerDialog from '@/components/fields/option-picker-dialog.vue';
import SelectField from '@/components/fields/select-field.vue';
import * as Select from '@/components/lib/ui/select';
import commonEn from '@/i18n/locales/chunks/en/common.json';
import formsEn from '@/i18n/locales/chunks/en/forms.json';
import commonId from '@/i18n/locales/chunks/id/common.json';
import formsId from '@/i18n/locales/chunks/id/forms.json';
import { DEPRECIATION_PRESET, type RecordId, VEHICLE_CLASS, type VehicleType } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { enableAutoUnmount, flushPromises, mount, type MountingOptions, type VueWrapper } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { type ComponentPublicInstance, nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

vi.mock('@/api/_api', () => ({ api: { post: vi.fn(), patch: vi.fn() } }));

vi.mock('@/components/notification-center', (importOriginal) =>
  importOriginal<typeof import('@/components/notification-center')>().then((original) => ({
    ...original,
    useNotificationCenter: () => ({ addNotification: vi.fn() }),
  })),
);

const vehicle: VehicleModel = {
  id: '68990d5c-0aa6-4605-82df-e0faeea136bc' as RecordId,
  accountId: '4cb37ed7-098f-4678-a642-122b4cfaca3d' as RecordId,
  userId: 1,
  account: null,
  make: 'Test Make',
  model: 'Test Model',
  trim: null,
  year: 2020,
  vehicleClass: VEHICLE_CLASS.sedan,
  vehicleType: null,
  purchaseDate: '2020-05-12',
  purchasePrice: 75_000_000,
  valueAnchor: 50_000_000,
  valueAnchorDate: '2023-09-07',
  depreciationPreset: DEPRECIATION_PRESET.straightLine,
  customAnnualRatePct: 12.5,
  salvageFloorPct: 10,
  currentMileage: null,
  valueLastComputedAt: null,
  createdAt: '2020-05-12T00:00:00Z',
  updatedAt: '2023-09-07T00:00:00Z',
};

function dialogOptions() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    missingWarn: false,
    fallbackWarn: false,
    messages: { en: { ...commonEn, ...formsEn }, id: { ...commonId, ...formsId } },
  });
  const queryClient = new QueryClient();
  const global: MountingOptions<unknown>['global'] = {
    plugins: [i18n, [VueQueryPlugin, { queryClient }]],
    renderStubDefaultSlot: true,
    stubs: { teleport: true },
  };
  return { i18n, global };
}

const labels = formsEn.forms.createVehicle;
type PresetOption = { value: DEPRECIATION_PRESET; label: string };
type PresetSelect = ComponentPublicInstance<{ values: PresetOption[]; modelValue: PresetOption | null }>;
const depreciationSelect = (wrapper: VueWrapper) => wrapper.getComponent<PresetSelect>(SelectField);
const presetValues = (wrapper: VueWrapper) =>
  depreciationSelect(wrapper)
    .props('values')
    .map(({ value }) => value);
const selectedPreset = (wrapper: VueWrapper) => depreciationSelect(wrapper).props('modelValue')?.value;
const setVehicleType = async (wrapper: VueWrapper, type: VehicleType | 'legacy') => {
  wrapper.getComponent(OptionPickerDialog).vm.$emit('update:modelValue', type);
  await nextTick();
};
const setPreset = async (wrapper: VueWrapper, preset: DEPRECIATION_PRESET) => {
  depreciationSelect(wrapper).getComponent(Select.Select).vm.$emit('update:modelValue', preset);
  await nextTick();
};
const field = (wrapper: VueWrapper, label: string) =>
  wrapper.findAllComponents(InputField).find((input) => input.props('label') === label);
const submitButton = (wrapper: VueWrapper) => wrapper.get<HTMLButtonElement>('button[type="submit"]');

enableAutoUnmount(afterEach);

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.post).mockResolvedValue(vehicle);
  vi.mocked(api.patch).mockResolvedValue(vehicle);
});

describe('vehicle depreciation in the create and edit dialogs', () => {
  it('restores the requested preset as create types change and submits the effective manual preset', async () => {
    const options = dialogOptions();
    const wrapper = mount(CreateVehicleDialog, {
      props: { open: true },
      attachTo: document.body,
      global: options.global,
    });
    await flushPromises();

    expect(submitButton(wrapper).element.disabled).toBe(true);
    expect(presetValues(wrapper)).toEqual(Object.values(DEPRECIATION_PRESET));
    expect(selectedPreset(wrapper)).toBe(DEPRECIATION_PRESET.classDefault);
    expect(wrapper.text()).toContain(labels.estimateHint);

    await field(wrapper, labels.nameLabel)!.get('input').setValue('Test vehicle');
    await field(wrapper, labels.makeLabel)!.get('input').setValue('Test Make');
    await field(wrapper, labels.modelLabel)!.get('input').setValue('Test Model');
    await wrapper.get(`input[aria-label="${labels.purchasePriceLabel}"]`).setValue('75000000');
    wrapper.getComponent(DateField).vm.$emit('update:modelValue', new Date(2020, 4, 12));
    await setVehicleType(wrapper, 'sedan');
    await setPreset(wrapper, DEPRECIATION_PRESET.custom);
    expect(submitButton(wrapper).element.disabled).toBe(true);
    await field(wrapper, labels.customAnnualRatePctLabel)!.get('input').setValue('7.5');

    await setVehicleType(wrapper, 'classicCar');
    expect(presetValues(wrapper)).toEqual([DEPRECIATION_PRESET.manual, DEPRECIATION_PRESET.straightLine]);
    expect(selectedPreset(wrapper)).toBe(DEPRECIATION_PRESET.manual);
    expect(field(wrapper, labels.customAnnualRatePctLabel)).toBeUndefined();
    expect(field(wrapper, labels.salvageFloorPctLabel)).toBeUndefined();
    expect(wrapper.text()).toContain(labels.manualHint);

    await setVehicleType(wrapper, 'sedan');
    expect(selectedPreset(wrapper)).toBe(DEPRECIATION_PRESET.custom);
    expect(field(wrapper, labels.customAnnualRatePctLabel)?.props('modelValue')).toBe(7.5);

    await setVehicleType(wrapper, 'ufo');
    expect(presetValues(wrapper)).toEqual([DEPRECIATION_PRESET.manual]);
    options.i18n.global.locale.value = 'id';
    await nextTick();
    expect(depreciationSelect(wrapper).text()).toContain(commonId.common.depreciationPresets.manual);
    expect(wrapper.text()).toContain(formsId.forms.createVehicle.manualHint);

    expect(submitButton(wrapper).element.disabled).toBe(false);
    expect(submitButton(wrapper).attributes('form')).toBe(wrapper.get('form').attributes('id'));
    submitButton(wrapper).element.click();
    await flushPromises();

    expect(api.post).toHaveBeenCalledExactlyOnceWith('/vehicles', {
      name: 'Test vehicle',
      make: 'Test Make',
      model: 'Test Model',
      trim: null,
      year: new Date().getFullYear(),
      vehicleClass: VEHICLE_CLASS.other,
      vehicleType: 'ufo',
      licensePlate: null,
      currencyCode: 'IDR',
      purchasePrice: 75_000_000,
      purchaseDate: '2020-05-12',
      depreciationPreset: DEPRECIATION_PRESET.manual,
      customAnnualRatePct: null,
      salvageFloorPct: 10,
      currentMileage: null,
    });
    expect(wrapper.emitted('created')).toHaveLength(1);
  });

  it('keeps an unchanged legacy edit disabled and saves a valid straight-line rate through update', async () => {
    const { global } = dialogOptions();
    const wrapper = mount(EditVehicleDialog, { props: { open: true, vehicle }, attachTo: document.body, global });
    await flushPromises();

    expect(wrapper.getComponent(OptionPickerDialog).props('modelValue')).toBe('legacy');
    expect(presetValues(wrapper)).toEqual(Object.values(DEPRECIATION_PRESET));
    expect(selectedPreset(wrapper)).toBe(DEPRECIATION_PRESET.straightLine);
    expect(wrapper.text()).toContain(labels.accountingHint);
    expect(submitButton(wrapper).element.disabled).toBe(true);

    await setVehicleType(wrapper, 'ufo');
    expect(selectedPreset(wrapper)).toBe(DEPRECIATION_PRESET.manual);
    expect(field(wrapper, labels.customAnnualRatePctLabel)).toBeUndefined();
    expect(submitButton(wrapper).element.disabled).toBe(false);

    await setVehicleType(wrapper, 'legacy');
    expect(selectedPreset(wrapper)).toBe(DEPRECIATION_PRESET.straightLine);
    expect(submitButton(wrapper).element.disabled).toBe(true);
    const rate = field(wrapper, labels.customAnnualRatePctLabel)!.get('input');
    expect(rate.element.value).toBe('12.5');
    await rate.setValue('');
    expect(submitButton(wrapper).element.disabled).toBe(true);
    await rate.setValue('101');
    await rate.trigger('blur');
    expect(submitButton(wrapper).element.disabled).toBe(true);
    expect(wrapper.text()).toContain(labels.errors.percentRange);
    await rate.setValue('25');

    expect(submitButton(wrapper).element.disabled).toBe(false);
    submitButton(wrapper).element.click();
    await flushPromises();

    expect(api.patch).toHaveBeenCalledExactlyOnceWith(`/vehicles/${vehicle.id}`, {
      name: 'Test Make Test Model',
      make: 'Test Make',
      model: 'Test Model',
      trim: null,
      year: 2020,
      vehicleClass: VEHICLE_CLASS.sedan,
      vehicleType: null,
      licensePlate: null,
      depreciationPreset: DEPRECIATION_PRESET.straightLine,
      customAnnualRatePct: 25,
      salvageFloorPct: 10,
      currentMileage: null,
    });
    expect(wrapper.emitted('update:open')).toEqual([[false]]);
  });
});
