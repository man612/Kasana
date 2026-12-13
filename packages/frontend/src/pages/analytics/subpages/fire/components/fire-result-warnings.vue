<script setup lang="ts">
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import { Button } from '@/components/lib/ui/button';
import { Callout } from '@/components/lib/ui/callout';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { FireWarning } from '@/composable/fire/build-fire-plan';
import { XIcon } from '@lucide/vue';

defineProps<{
  warnings: { key: FireWarning; dismissible: boolean; variant: 'warning' | 'info'; text: string }[];
  isDismissOpen: boolean;
  canRememberDismissal: boolean;
}>();

const rememberDismissal = defineModel<boolean>('rememberDismissal', { required: true });
const emit = defineEmits<{
  'enter-contribution': [];
  'request-dismiss': [key: FireWarning];
  'close-dismiss': [];
  'confirm-dismiss': [];
}>();
</script>

<template>
  <Callout v-for="callout in warnings" :key="callout.key" :variant="callout.variant">
    <div class="flex items-start gap-2">
      <span class="flex-1">
        {{ callout.text }}
        <Button
          v-if="callout.key === 'contribution-clamped'"
          variant="link"
          size="sm"
          class="h-auto p-0"
          @click="emit('enter-contribution')"
        >
          {{ $t('analytics.fire.callouts.enterContribution') }}
        </Button>
      </span>
      <DesktopOnlyTooltip v-if="callout.dismissible" :content="$t('analytics.fire.callouts.hide')">
        <Button
          variant="ghost"
          size="icon-sm"
          class="-my-1.5 -mr-1.5 size-7"
          :aria-label="$t('analytics.fire.callouts.hide')"
          @click="emit('request-dismiss', callout.key)"
        >
          <XIcon class="size-4" />
        </Button>
      </DesktopOnlyTooltip>
    </div>
  </Callout>
  <ResponsiveAlertDialog
    :open="isDismissOpen"
    :confirm-label="$t('analytics.fire.callouts.hideConfirm')"
    @update:open="!$event && emit('close-dismiss')"
    @confirm="emit('confirm-dismiss')"
  >
    <template #title>{{ $t('analytics.fire.callouts.hideTitle') }}</template>
    <template #description>{{ $t('analytics.fire.callouts.hideDescription') }}</template>
    <label v-if="canRememberDismissal" class="flex cursor-pointer items-center gap-2">
      <Checkbox v-model="rememberDismissal" />
      <span class="text-sm">{{ $t('analytics.fire.callouts.dontShowAgain') }}</span>
    </label>
  </ResponsiveAlertDialog>
</template>
