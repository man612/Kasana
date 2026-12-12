<script setup lang="ts">
import type { TransactionsView } from '@/api/user-settings';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/common/dropdown-menu';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { EllipsisIcon, ListIcon, Maximize2Icon, SettingsIcon, Table2Icon, Trash2Icon } from '@lucide/vue';
import { useTemplateRef } from 'vue';

defineProps<{ activeView: TransactionsView; isTrashEmpty: boolean }>();
const emit = defineEmits<{
  'select-view': [view: TransactionsView];
  'request-table-settings': [];
  'close-auto-focus': [event: Event];
  'enter-fullscreen': [];
  'open-trash': [];
}>();
defineSlots<{ 'table-settings': (props: { anchor: HTMLElement }) => unknown }>();

const moreMenuAnchor = useTemplateRef<HTMLElement>('moreMenuAnchor');
</script>

<template>
  <span ref="moreMenuAnchor" class="inline-flex shrink-0">
    <DropdownMenu>
      <DropdownMenuTrigger as-child>
        <span class="inline-flex">
          <DesktopOnlyTooltip :content="$t('common.actions.more')">
            <Button variant="secondary" size="icon" :aria-label="$t('common.actions.more')">
              <EllipsisIcon class="size-4" />
            </Button>
          </DesktopOnlyTooltip>
        </span>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" @close-auto-focus="(event) => emit('close-auto-focus', event)">
        <DropdownMenuRadioGroup
          :model-value="activeView"
          @update:model-value="(view) => emit('select-view', view as TransactionsView)"
        >
          <DropdownMenuRadioItem value="list">
            <ListIcon class="size-4" />
            {{ $t('transactions.table.viewToggle.list') }}
          </DropdownMenuRadioItem>
          <DropdownMenuRadioItem value="table">
            <Table2Icon class="size-4" />
            {{ $t('transactions.table.viewToggle.table') }}
          </DropdownMenuRadioItem>
        </DropdownMenuRadioGroup>
        <DropdownMenuSeparator />
        <DropdownMenuItem v-if="activeView === 'table'" @select="emit('request-table-settings')">
          <SettingsIcon class="size-4" />
          {{ $t('transactions.table.columnConfig.title') }}
        </DropdownMenuItem>
        <DropdownMenuItem @select="emit('enter-fullscreen')">
          <Maximize2Icon class="size-4" />
          {{ $t('transactions.table.fullscreen.enter') }}
        </DropdownMenuItem>
        <DropdownMenuItem
          :data-trash-empty="isTrashEmpty ? 'true' : undefined"
          :class="isTrashEmpty && 'opacity-55'"
          @select="emit('open-trash')"
        >
          <Trash2Icon class="size-4" />
          {{ $t('navigation.trash') }}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
    <slot v-if="activeView === 'table' && moreMenuAnchor" name="table-settings" :anchor="moreMenuAnchor" />
  </span>
</template>
