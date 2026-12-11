<script setup lang="ts">
import type { TransactionsView } from '@/api/user-settings';
import Button from '@/components/lib/ui/button/Button.vue';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ListIcon, Table2Icon } from '@lucide/vue';

defineProps<{ view: TransactionsView; sidebar?: boolean }>();
const emit = defineEmits<{ select: [view: TransactionsView] }>();
</script>

<template>
  <div
    :class="
      sidebar
        ? 'bg-card flex shrink-0 items-center gap-0.5 rounded-md border p-0.5'
        : 'bg-card flex h-10 items-center gap-0.5 rounded-md border p-0.5'
    "
  >
    <DesktopOnlyTooltip :content="$t('transactions.table.viewToggle.list')">
      <Button
        :variant="view === 'list' ? 'secondary' : 'ghost'"
        size="icon-sm"
        :aria-label="$t('transactions.table.viewToggle.list')"
        @click="emit('select', 'list')"
      >
        <ListIcon class="size-4" />
      </Button>
    </DesktopOnlyTooltip>
    <DesktopOnlyTooltip :content="$t('transactions.table.viewToggle.table')">
      <Button
        :variant="view === 'table' ? 'secondary' : 'ghost'"
        size="icon-sm"
        :aria-label="$t('transactions.table.viewToggle.table')"
        @click="emit('select', 'table')"
      >
        <Table2Icon class="size-4" />
      </Button>
    </DesktopOnlyTooltip>
  </div>
</template>
