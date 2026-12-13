<script setup lang="ts">
import HintIcon from '@/components/common/hint-icon.vue';
import { Button } from '@/components/lib/ui/button';
import { Switch } from '@/components/lib/ui/switch';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { cn } from '@/lib/utils';
import { CommandIcon, CopyIcon, CornerDownLeftIcon, Trash2Icon } from '@lucide/vue';

defineProps<{
  isMobileView: boolean;
  isMac: boolean;
  canDelete: boolean;
  isDeleteBlockedByPayment: boolean;
  isDuplicateVisible: boolean;
  isReadOnly: boolean;
  isFormFieldsDisabled: boolean;
  isFormCreation: boolean;
  isEditUnchanged: boolean;
  isSubmitDisabled: boolean;
  hasRequiredMissing: boolean;
  isLoading: boolean;
  isCreateMoreAvailable: boolean;
  createMore?: boolean;
}>();

const emit = defineEmits<{
  'request-close': [];
  'open-delete': [];
  'open-duplicate': [];
  'update:create-more': [value: boolean];
  submit: [];
}>();
</script>

<template>
  <div class="border-border bg-dialog flex shrink-0 flex-wrap items-center gap-2 border-t px-4 py-3 md:gap-3 md:px-6">
    <Button v-if="isMobileView" type="button" variant="ghost" class="min-h-11" @click="emit('request-close')">
      {{ $t('common.actions.cancel') }}
    </Button>
    <Button
      v-if="canDelete"
      class="min-w-25"
      :disabled="isFormFieldsDisabled"
      :aria-label="$t('dialogs.manageTransaction.form.deleteAriaLabel')"
      variant="destructive"
      @click="emit('open-delete')"
    >
      <Trash2Icon class="size-4" />
      {{ $t('dialogs.manageTransaction.form.deleteButton') }}
    </Button>
    <p v-else-if="isDeleteBlockedByPayment" class="text-muted-foreground text-sm">
      {{ $t('dialogs.manageTransaction.form.deleteBlockedByPayment') }}
    </p>
    <slot />

    <div class="ml-auto flex flex-wrap items-center justify-end gap-2">
      <DesktopOnlyTooltip
        v-if="isDuplicateVisible"
        :content="$t('dialogs.manageTransaction.form.duplicateButton')"
        :disabled="!isMobileView"
      >
        <Button
          variant="outline"
          :size="isMobileView ? 'icon' : 'default'"
          :aria-label="$t('dialogs.manageTransaction.form.duplicateButton')"
          :disabled="isFormFieldsDisabled"
          @click="emit('open-duplicate')"
        >
          <CopyIcon class="size-4" />
          <template v-if="!isMobileView">
            {{ $t('dialogs.manageTransaction.form.duplicateButton') }}
            <kbd aria-hidden="true" class="text-muted-foreground inline-flex items-center gap-0.5 text-xs font-medium">
              <CommandIcon v-if="isMac" class="size-3" />
              <template v-else>Ctrl</template>
              D
            </kbd>
          </template>
        </Button>
      </DesktopOnlyTooltip>
      <div v-if="isCreateMoreAvailable" class="flex items-center gap-1">
        <label
          :class="cn('flex items-center gap-2 text-sm whitespace-nowrap', !isFormFieldsDisabled && 'cursor-pointer')"
        >
          <Switch
            :model-value="createMore"
            :disabled="isFormFieldsDisabled"
            @update:model-value="(value: boolean) => emit('update:create-more', value)"
          />
          <span class="leading-none">{{ $t('dialogs.manageTransaction.form.createMore.label') }}</span>
        </label>
        <HintIcon
          :title="$t('dialogs.manageTransaction.form.createMore.label')"
          :content="$t('dialogs.manageTransaction.form.createMoreHint')"
        />
      </div>
      <Button
        v-if="!isReadOnly"
        class="min-h-11 min-w-19 md:min-w-30"
        :aria-label="
          isFormCreation
            ? $t('dialogs.manageTransaction.form.createAriaLabel')
            : $t('dialogs.manageTransaction.form.editAriaLabel')
        "
        :disabled="isSubmitDisabled"
        :aria-disabled="hasRequiredMissing ? 'true' : undefined"
        :class="(hasRequiredMissing || isEditUnchanged) && 'opacity-55 saturate-40 hover:opacity-80'"
        :title="hasRequiredMissing ? $t('dialogs.manageTransaction.form.requiredSubmitHelp') : undefined"
        @click="emit('submit')"
      >
        {{
          isLoading
            ? $t('dialogs.manageTransaction.form.loadingButton')
            : isFormCreation
              ? $t('dialogs.manageTransaction.form.createButton')
              : $t('dialogs.manageTransaction.form.editButton')
        }}
        <kbd
          v-if="!isMobileView"
          aria-hidden="true"
          class="text-primary-foreground/70 inline-flex items-center gap-0.5 text-xs font-medium"
        >
          <CommandIcon v-if="isMac" class="size-3" />
          <template v-else>Ctrl</template>
          <CornerDownLeftIcon class="size-3" />
        </kbd>
      </Button>
    </div>
  </div>
</template>
