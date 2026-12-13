<script setup lang="ts">
import DemoRestricted from '@/components/demo/demo-restricted.vue';
import { Button } from '@/components/lib/ui/button';
import { CopyIcon, MailIcon, RotateCwIcon, XIcon } from '@lucide/vue';

defineProps<{
  inviteeEmail: string;
  permissionLabel: string;
  emailConfigured: boolean;
  isDemo: boolean;
  isResendPending: boolean;
  isCancelPending: boolean;
}>();
const emit = defineEmits<{ 'copy-link': []; resend: []; 'request-cancel': [] }>();
</script>

<template>
  <li
    class="border-border bg-card flex flex-col gap-3 rounded-md border p-3 @sm/household:flex-row @sm/household:items-center"
  >
    <div class="flex min-w-0 flex-1 items-center gap-3">
      <div class="bg-muted text-muted-foreground flex size-9 shrink-0 items-center justify-center rounded-full">
        <MailIcon class="size-4" />
      </div>
      <div class="min-w-0">
        <p class="truncate text-sm font-medium">{{ inviteeEmail }}</p>
        <p class="text-muted-foreground text-xs">
          <span>{{ permissionLabel }}</span>
          <span
            class="bg-muted text-muted-foreground ml-2 rounded-full px-2 py-0.5 text-[10px] tracking-wide uppercase"
          >
            {{ $t('pages.household.pending.badge') }}
          </span>
        </p>
        <p v-if="!emailConfigured" class="text-warning text-xs">
          {{ $t('common.sharing.emailNotSent') }}
        </p>
      </div>
    </div>
    <div class="flex flex-wrap items-center gap-2">
      <Button size="sm" variant="outline" @click="emit('copy-link')">
        <CopyIcon class="size-4" />
        {{ $t('common.actions.copyInviteLink') }}
      </Button>
      <DemoRestricted v-if="emailConfigured" feature="household_resend_invite">
        <Button
          size="sm"
          variant="outline"
          :loading="isResendPending"
          :disabled="isResendPending || isDemo"
          @click="emit('resend')"
        >
          <RotateCwIcon class="mr-2 size-4" />
          {{ $t('pages.household.pending.resend') }}
        </Button>
      </DemoRestricted>
      <DemoRestricted feature="household_cancel_invite">
        <Button
          size="sm"
          variant="soft-destructive"
          :disabled="isCancelPending || isDemo"
          @click="emit('request-cancel')"
        >
          <XIcon class="mr-2 size-4" />
          {{ $t('pages.household.pending.cancel') }}
        </Button>
      </DemoRestricted>
    </div>
  </li>
</template>
