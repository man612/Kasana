<script setup lang="ts">
import type { bulkUploadPrices } from '@/api/securities';
import Button from '@/components/lib/ui/button/Button.vue';
import { Callout } from '@/components/lib/ui/callout';

defineProps<{
  step: 'options' | 'result';
  isUploading: boolean;
  uploadResult: Awaited<ReturnType<typeof bulkUploadPrices>>['summary'] | null;
}>();

const autoFilter = defineModel<boolean>('autoFilter', { required: true });
const override = defineModel<boolean>('override', { required: true });
const emit = defineEmits<{
  back: [];
  submit: [];
  close: [];
  restart: [];
}>();
</script>

<template>
  <!-- Step 5: Upload Options -->
  <div v-if="step === 'options'" class="space-y-4">
    <h3 class="text-sm font-medium">{{ $t('settings.admin.priceUpload.options.title') }}</h3>

    <label class="flex items-start gap-3">
      <input v-model="autoFilter" type="checkbox" class="mt-1" />
      <div>
        <div class="text-sm font-medium">{{ $t('settings.admin.priceUpload.options.autoFilter.title') }}</div>
        <div class="text-muted-foreground text-xs">
          {{ $t('settings.admin.priceUpload.options.autoFilter.description') }}
        </div>
      </div>
    </label>

    <label class="flex items-start gap-3">
      <input v-model="override" type="checkbox" class="mt-1" />
      <div>
        <div class="text-sm font-medium">{{ $t('settings.admin.priceUpload.options.override.title') }}</div>
        <div class="text-muted-foreground text-xs">
          {{ $t('settings.admin.priceUpload.options.override.description') }}
        </div>
      </div>
    </label>

    <div class="mt-6 flex justify-end gap-2">
      <Button variant="outline" :disabled="isUploading" @click="emit('back')">{{
        $t('settings.admin.priceUpload.options.backButton')
      }}</Button>
      <Button :disabled="isUploading" @click="emit('submit')">
        {{
          isUploading
            ? $t('settings.admin.priceUpload.options.uploadingButton')
            : $t('settings.admin.priceUpload.options.uploadButton')
        }}
      </Button>
    </div>
  </div>

  <!-- Step 6: Result -->
  <div v-else class="space-y-4">
    <Callout variant="success" :title="$t('settings.admin.priceUpload.result.title')">
      <div class="space-y-1 text-sm">
        <div>
          {{
            $t('settings.admin.priceUpload.result.inserted', {
              count: uploadResult!.inserted,
            })
          }}
        </div>
        <div v-if="uploadResult!.duplicates > 0">
          {{
            $t('settings.admin.priceUpload.result.duplicates', {
              count: uploadResult!.duplicates,
              action: override
                ? $t('settings.admin.priceUpload.result.duplicatesUpdated')
                : $t('settings.admin.priceUpload.result.duplicatesSkipped'),
            })
          }}
        </div>
        <div v-if="uploadResult!.filtered > 0">
          {{
            $t('settings.admin.priceUpload.result.filtered', {
              count: uploadResult!.filtered,
            })
          }}
        </div>
      </div>
    </Callout>

    <div class="flex justify-end gap-2">
      <Button variant="outline" @click="emit('close')">{{
        $t('settings.admin.priceUpload.result.closeButton')
      }}</Button>
      <Button @click="emit('restart')">{{ $t('settings.admin.priceUpload.result.uploadMoreButton') }}</Button>
    </div>
  </div>
</template>
