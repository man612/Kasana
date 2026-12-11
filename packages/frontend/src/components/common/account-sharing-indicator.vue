<script setup lang="ts">
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { HomeIcon, UsersIcon } from '@lucide/vue';

defineProps<{
  isSharedWithCaller: boolean;
  isHouseholdGranted: boolean;
  ownerHandle: string | null;
}>();
</script>

<template>
  <DesktopOnlyTooltip
    v-if="isSharedWithCaller"
    :content="
      isHouseholdGranted
        ? $t('sidebar.accountsView.viaHousehold', { handle: `@${ownerHandle}` })
        : $t('sidebar.accountsView.sharedBy', { handle: `@${ownerHandle}` })
    "
  >
    <component :is="isHouseholdGranted ? HomeIcon : UsersIcon" class="text-muted-foreground size-3.5 shrink-0" />
  </DesktopOnlyTooltip>
</template>
