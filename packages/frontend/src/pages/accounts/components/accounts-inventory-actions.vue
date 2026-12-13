<template>
  <!-- Wide: both buttons inline. Narrow: collapse into a kebab menu so the actions
       never wrap onto their own row. Popover-with-dialog-trigger mirrors the sidebar. -->
  <div v-if="hasInventory" class="hidden flex-wrap gap-2 @[35rem]/accounts-page:flex">
    <AccountsSortMenu trigger-variant="labeled" />

    <CreateVehicleDialog>
      <UiButton variant="outline">{{ $t('accounts.createVehicle') }}</UiButton>
    </CreateVehicleDialog>

    <CreateAccountDialog>
      <UiButton>{{ $t('accounts.createAccount') }}</UiButton>
    </CreateAccountDialog>
  </div>

  <div v-if="hasInventory" class="flex items-center gap-2 @[35rem]/accounts-page:hidden">
    <AccountsSortMenu trigger-variant="icon" />

    <Popover.Popover v-model:open="isActionsMenuOpen">
      <Popover.PopoverTrigger as-child>
        <UiButton
          variant="outline"
          size="icon"
          :aria-label="$t('accounts.actionsMenu')"
          :aria-expanded="isActionsMenuOpen"
        >
          <PlusIcon
            :class="[
              'size-4 transition-transform duration-200 motion-reduce:transition-none',
              isActionsMenuOpen && 'rotate-45',
            ]"
          />
        </UiButton>
      </Popover.PopoverTrigger>
      <Popover.PopoverContent
        dim-backdrop
        align="end"
        :aria-label="$t('accounts.actionsMenu')"
        class="w-60 space-y-1 rounded-xl p-2"
      >
        <p class="text-muted-foreground px-3 py-1 text-xs font-medium">{{ $t('accounts.actionsMenu') }}</p>
        <UiButton
          variant="ghost"
          class="min-h-11 w-full justify-start gap-3"
          @click="openMobileCreateAction('account')"
        >
          <PlusIcon class="size-5" />
          {{ $t('accounts.createAccount') }}
        </UiButton>
        <UiButton
          variant="ghost"
          class="min-h-11 w-full justify-start gap-3"
          @click="openMobileCreateAction('vehicle')"
        >
          <CarIcon class="size-5" />
          {{ $t('accounts.createVehicle') }}
        </UiButton>
      </Popover.PopoverContent>
    </Popover.Popover>
    <CreateVehicleDialog v-model:open="isMobileCreateVehicleOpen" />
    <CreateAccountDialog v-model:open="isMobileCreateAccountOpen" />
  </div>
</template>

<script setup lang="ts">
import CreateAccountDialog from '@/components/dialogs/create-account-dialog.vue';
import CreateVehicleDialog from '@/components/dialogs/create-vehicle-dialog.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import * as Popover from '@/components/lib/ui/popover';
import { CarIcon, PlusIcon } from '@lucide/vue';
import { nextTick, ref } from 'vue';

import AccountsSortMenu from './accounts-sort-menu.vue';

defineProps<{ hasInventory: boolean }>();

const isActionsMenuOpen = ref(false);
const isMobileCreateAccountOpen = ref(false);
const isMobileCreateVehicleOpen = ref(false);
const openMobileCreateAction = async (kind: 'account' | 'vehicle') => {
  isActionsMenuOpen.value = false;
  // Dismiss and unmount the popover before opening the independent form.
  // Otherwise Reka's focus restoration closes the nested dialog.
  await nextTick();
  if (kind === 'account') isMobileCreateAccountOpen.value = true;
  else isMobileCreateVehicleOpen.value = true;
};
</script>
