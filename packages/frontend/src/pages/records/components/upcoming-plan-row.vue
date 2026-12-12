<script setup lang="ts">
import CategoryCircle from '@/components/common/category-circle.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { TransactionModel } from '@bt/shared/types';
import { AlertCircleIcon, CircleCheckIcon, PencilIcon, Trash2Icon } from '@lucide/vue';

defineProps<{
  categoryId: TransactionModel['categoryId'];
  title: string;
  expiryTooltip: string | null;
  date: string;
  income: boolean;
  amount: string;
  confirmation: { pending: boolean } | null;
}>();
const emit = defineEmits<{ confirm: []; edit: []; delete: [] }>();
</script>

<template>
  <div class="flex min-w-0 items-center gap-3">
    <CategoryCircle :category-id="categoryId" />

    <div class="flex min-w-0 flex-1 flex-col gap-0.5">
      <span class="truncate text-sm leading-tight font-medium">{{ title }}</span>
      <div class="flex items-center gap-1.5">
        <DesktopOnlyTooltip v-if="expiryTooltip !== null" :content="expiryTooltip">
          <span
            class="text-warning-text bg-warning/10 inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-xs leading-none font-medium"
          >
            <AlertCircleIcon class="size-3" />
            {{ $t('records.upcomingSection.unconfirmedBadge') }}
          </span>
        </DesktopOnlyTooltip>
        <span
          v-else
          class="text-muted-foreground bg-muted inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-xs leading-none font-medium"
        >
          {{ $t('records.upcomingSection.expectedBadge') }}
        </span>
        <span class="text-muted-foreground text-xs">{{ date }}</span>
      </div>
    </div>

    <span :class="['text-amount shrink-0 text-sm', income ? 'text-app-income-color' : 'text-app-expense-color']">
      {{ amount }}
    </span>

    <div class="flex shrink-0 items-center gap-1">
      <DesktopOnlyTooltip v-if="confirmation" :content="$t('records.upcomingSection.confirmTooltip')">
        <Button
          variant="ghost"
          size="icon-sm"
          :aria-label="$t('records.upcomingSection.confirmAction')"
          :disabled="confirmation.pending"
          @click="emit('confirm')"
        >
          <CircleCheckIcon class="text-app-income-color size-3.5" />
        </Button>
      </DesktopOnlyTooltip>
      <DesktopOnlyTooltip :content="$t('common.actions.edit')">
        <Button variant="ghost" size="icon-sm" :aria-label="$t('common.actions.edit')" @click="emit('edit')">
          <PencilIcon class="size-3.5" />
        </Button>
      </DesktopOnlyTooltip>
      <DesktopOnlyTooltip :content="$t('common.actions.delete')">
        <Button
          variant="ghost-destructive"
          size="icon-sm"
          :aria-label="$t('common.actions.delete')"
          @click="emit('delete')"
        >
          <Trash2Icon class="size-3.5" />
        </Button>
      </DesktopOnlyTooltip>
    </div>
  </div>
</template>
