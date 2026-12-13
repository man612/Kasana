<script setup lang="ts">
import InputField from '@/components/fields/input-field.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ClipboardPasteIcon, CopyIcon, ExternalLinkIcon, XIcon } from '@lucide/vue';

import FormRow from './form-row.vue';
import OptionalRemoveButton from './optional-remove-button.vue';

defineProps<{
  showUrl: boolean;
  showReference: boolean;
  isFormFieldsDisabled: boolean;
  canUseClipboard: boolean;
  externalUrlHref: string | null;
  externalUrlErrorMessage?: string;
  externalReferenceErrorMessage?: string;
  urlRemoveLabelKey: string;
  referenceRemoveLabelKey: string;
}>();
const url = defineModel<string | undefined>('url', { required: true });
const reference = defineModel<string | undefined>('reference', { required: true });
const emit = defineEmits<{
  'after-enter': [element: Element];
  'touch-url': [];
  'touch-reference': [];
  'paste-url': [];
  'copy-url': [];
  'clear-url': [];
  'remove-url': [];
  'remove-reference': [];
}>();
</script>

<template>
  <Transition name="lajur-flow-row" @after-enter="emit('after-enter', $event)">
    <div v-if="showUrl" class="lajur-flow-row">
      <div>
        <FormRow data-optional-field="externalUrl">
          <InputField
            v-model="url"
            type="url"
            :placeholder="$t('dialogs.manageTransaction.form.externalUrlPlaceholder')"
            :disabled="isFormFieldsDisabled"
            :label="$t('dialogs.manageTransaction.form.externalUrlLabel')"
            error-placement="animated"
            :error-message="externalUrlErrorMessage"
            @blur="emit('touch-url')"
            non-label-wrapper
            trailing-icon-css-class="gap-0.5 px-1.5"
            class="w-full [&_input]:w-full [&_input]:pr-20"
          >
            <template #iconTrailing>
              <Transition mode="out-in" name="kasana-feedback">
                <div v-if="!url?.trim()" key="paste" class="flex items-center">
                  <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.externalUrlPaste')">
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-sm"
                      :disabled="isFormFieldsDisabled || !canUseClipboard"
                      :aria-label="$t('dialogs.manageTransaction.form.externalUrlPaste')"
                      @click="emit('paste-url')"
                    >
                      <ClipboardPasteIcon class="size-4" />
                    </Button>
                  </DesktopOnlyTooltip>
                </div>
                <div v-else key="actions" class="flex items-center gap-0.5">
                  <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.externalUrlCopy')">
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-sm"
                      :disabled="!canUseClipboard"
                      :aria-label="$t('dialogs.manageTransaction.form.externalUrlCopy')"
                      @click="emit('copy-url')"
                    >
                      <CopyIcon class="size-4" />
                    </Button>
                  </DesktopOnlyTooltip>
                  <DesktopOnlyTooltip :content="$t('dialogs.manageTransaction.form.externalUrlClear')">
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-sm"
                      :disabled="isFormFieldsDisabled"
                      :aria-label="$t('dialogs.manageTransaction.form.externalUrlClear')"
                      @click="emit('clear-url')"
                    >
                      <XIcon class="size-4" />
                    </Button>
                  </DesktopOnlyTooltip>
                </div>
              </Transition>
            </template>
            <template #label-right>
              <OptionalRemoveButton
                :label="$t(urlRemoveLabelKey)"
                :disabled="isFormFieldsDisabled"
                @remove="emit('remove-url')"
              />
            </template>
            <template v-if="externalUrlHref" #label-after>
              <DesktopOnlyTooltip :content="$t('common.transactions.record.externalLinkTooltip')">
                <a
                  :href="externalUrlHref"
                  target="_blank"
                  rel="noopener noreferrer"
                  :aria-label="$t('common.transactions.record.externalLinkTooltip')"
                  class="hover:text-foreground flex size-5 items-center justify-center"
                >
                  <ExternalLinkIcon class="size-3.5" />
                </a>
              </DesktopOnlyTooltip>
            </template>
          </InputField>
        </FormRow>
      </div>
    </div>
  </Transition>
  <Transition name="lajur-flow-row" @after-enter="emit('after-enter', $event)">
    <div v-if="showReference" class="lajur-flow-row">
      <div>
        <FormRow data-optional-field="externalReference">
          <InputField
            v-model="reference"
            :placeholder="$t('dialogs.manageTransaction.form.externalReferencePlaceholder')"
            :disabled="isFormFieldsDisabled"
            :label="$t('dialogs.manageTransaction.form.externalReferenceLabel')"
            error-placement="animated"
            :error-message="externalReferenceErrorMessage"
            @blur="emit('touch-reference')"
            non-label-wrapper
          >
            <template #label-right>
              <OptionalRemoveButton
                :label="$t(referenceRemoveLabelKey)"
                :disabled="isFormFieldsDisabled"
                @remove="emit('remove-reference')"
              />
            </template>
          </InputField>
        </FormRow>
      </div>
    </div>
  </Transition>
</template>
