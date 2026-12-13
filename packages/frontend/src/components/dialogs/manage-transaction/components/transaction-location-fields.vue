<script setup lang="ts">
import FieldLabel from '@/components/fields/components/field-label.vue';
import InputField from '@/components/fields/input-field.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { LocateIcon, MapIcon, MapPinIcon, XIcon } from '@lucide/vue';

import FormRow from './form-row.vue';
import LocationPickerDialog from './location-picker-dialog.vue';
import OptionalRemoveButton from './optional-remove-button.vue';

defineProps<{
  showLocation: boolean;
  isFormFieldsDisabled: boolean;
  isLocating: boolean;
  isLocationFilled: boolean;
  locationMapUrl: string | null;
  locationLabel: string | null;
  latitudeErrorMessage?: string;
  longitudeErrorMessage?: string;
  removeLabelKey: string;
}>();

const latitude = defineModel<number | null | undefined>('latitude', { required: true });
const longitude = defineModel<number | null | undefined>('longitude', { required: true });
const isLocationPickerOpen = defineModel<boolean>('open', { required: true });
const emit = defineEmits<{
  'after-enter': [element: Element];
  'touch-latitude': [];
  'touch-longitude': [];
  'remove-location': [];
  'use-current-location': [];
  'clear-location': [];
  'select-location': [location: { latitude: number; longitude: number; label: string | null }];
}>();
</script>

<template>
  <Transition name="lajur-flow-row" @after-enter="emit('after-enter', $event)">
    <div v-if="showLocation" class="lajur-flow-row">
      <div>
        <FormRow data-optional-field="location">
          <FieldLabel :label="$t('dialogs.manageTransaction.form.location.label')" only-template>
            <template v-if="locationMapUrl" #label-after>
              <DesktopOnlyTooltip :content="$t('common.transactions.record.locationTooltip')">
                <a
                  :href="locationMapUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                  :aria-label="$t('common.transactions.record.locationTooltip')"
                  class="hover:text-foreground flex size-5 items-center justify-center"
                >
                  <MapPinIcon class="size-3.5" />
                </a>
              </DesktopOnlyTooltip>
            </template>
            <template #label-right>
              <div class="flex items-center gap-1">
                <OptionalRemoveButton
                  :label="$t(removeLabelKey)"
                  :disabled="isFormFieldsDisabled"
                  @remove="emit('remove-location')"
                />
                <Button
                  type="button"
                  variant="ghost-primary"
                  size="sm"
                  class="h-6 px-2 text-xs"
                  :disabled="isFormFieldsDisabled || isLocating"
                  @click="emit('use-current-location')"
                >
                  <LocateIcon class="size-3.5" />
                  {{ $t('dialogs.manageTransaction.form.location.useCurrent') }}
                </Button>
                <DesktopOnlyTooltip
                  v-if="isLocationFilled"
                  :content="$t('dialogs.manageTransaction.form.location.clear')"
                >
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-sm"
                    class="size-6"
                    :disabled="isFormFieldsDisabled"
                    :aria-label="$t('dialogs.manageTransaction.form.location.clear')"
                    @click="emit('clear-location')"
                  >
                    <XIcon class="size-3.5" />
                  </Button>
                </DesktopOnlyTooltip>
              </div>
            </template>
            <div class="grid grid-cols-[1fr_1fr_auto] gap-2">
              <InputField
                v-model="latitude"
                type="number"
                :placeholder="$t('dialogs.manageTransaction.form.location.latitudePlaceholder')"
                :aria-label="$t('dialogs.manageTransaction.form.location.latitudePlaceholder')"
                :disabled="isFormFieldsDisabled"
                error-placement="animated"
                :error-message="latitudeErrorMessage"
                @blur="emit('touch-latitude')"
              />
              <InputField
                v-model="longitude"
                type="number"
                :placeholder="$t('dialogs.manageTransaction.form.location.longitudePlaceholder')"
                :aria-label="$t('dialogs.manageTransaction.form.location.longitudePlaceholder')"
                :disabled="isFormFieldsDisabled"
                error-placement="animated"
                :error-message="longitudeErrorMessage"
                @blur="emit('touch-longitude')"
              />
              <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.location.pickOnMap')">
                <Button
                  type="button"
                  variant="secondary"
                  size="icon"
                  class="size-10 shrink-0 md:size-9"
                  :disabled="isFormFieldsDisabled"
                  :aria-label="$t('dialogs.manageTransaction.form.location.pickOnMap')"
                  @click="isLocationPickerOpen = true"
                >
                  <MapIcon class="size-4" />
                </Button>
              </DesktopOnlyTooltip>
            </div>
            <div v-if="locationLabel" class="text-muted-foreground mt-1.5 flex items-center gap-1 text-xs">
              <MapPinIcon class="size-3 shrink-0" />
              <span class="truncate">{{ locationLabel }}</span>
            </div>
          </FieldLabel>
        </FormRow>
      </div>
    </div>
  </Transition>
  <LocationPickerDialog
    v-if="showLocation"
    v-model:open="isLocationPickerOpen"
    :latitude="latitude"
    :longitude="longitude"
    @select="emit('select-location', $event)"
  />
</template>
