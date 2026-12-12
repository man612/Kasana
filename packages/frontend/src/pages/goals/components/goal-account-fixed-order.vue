<script lang="ts">
import type { RecordId } from '@bt/shared/types';

export type FixedOrderItem = { id: RecordId | 'own'; name: string; fixedAmount: number };
</script>

<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { cn } from '@/lib/utils';
import { ChevronDownIcon, ChevronUpIcon, GripVerticalIcon } from '@lucide/vue';
import { VueDraggable } from 'vue-draggable-plus';

defineProps<{
  items: FixedOrderItem[];
  ownId: FixedOrderItem['id'];
  currencyCode: string;
  formatAmount: (amount: number, currencyCode: string) => string;
}>();

const emit = defineEmits<{
  reorder: [items: FixedOrderItem[]];
  move: [intent: { index: number; by: -1 | 1 }];
}>();
</script>

<template>
  <div class="bg-muted/40 grid gap-1 rounded-md p-2">
    <p class="text-muted-foreground px-1 text-xs">{{ $t('goals.accountsDialog.order.hint') }}</p>
    <VueDraggable
      :model-value="items"
      handle=".drag-handle"
      :animation="200"
      class="grid gap-0.5"
      @update:model-value="($event: FixedOrderItem[]) => emit('reorder', $event)"
    >
      <div
        v-for="(item, index) in items"
        :key="item.id"
        :class="
          cn(
            'grid grid-cols-[1rem_1rem_minmax(0,1fr)_auto_4rem] items-center gap-2 rounded-md px-1 py-1 text-sm',
            item.id === ownId && 'bg-background',
          )
        "
      >
        <GripVerticalIcon
          v-if="item.id === ownId"
          class="drag-handle text-muted-foreground size-4 cursor-grab"
          :aria-label="$t('goals.accountsDialog.order.dragLabel')"
        />
        <span v-else />
        <span class="text-muted-foreground text-xs tabular-nums">{{ index + 1 }}</span>
        <span :class="cn('truncate', item.id !== ownId && 'text-muted-foreground')">
          {{ item.id === ownId ? $t('goals.accountsDialog.order.thisGoal', { name: item.name }) : item.name }}
        </span>
        <span class="tabular-nums">
          {{ formatAmount(item.fixedAmount, currencyCode) }}
        </span>
        <div v-if="item.id === ownId" class="flex">
          <Button
            variant="ghost"
            size="icon-sm"
            :disabled="index === 0"
            :aria-label="$t('goals.accountsDialog.order.moveUp')"
            @click="emit('move', { index, by: -1 })"
          >
            <ChevronUpIcon class="size-4" />
          </Button>
          <Button
            variant="ghost"
            size="icon-sm"
            :disabled="index === items.length - 1"
            :aria-label="$t('goals.accountsDialog.order.moveDown')"
            @click="emit('move', { index, by: 1 })"
          >
            <ChevronDownIcon class="size-4" />
          </Button>
        </div>
        <span v-else />
      </div>
    </VueDraggable>
  </div>
</template>
