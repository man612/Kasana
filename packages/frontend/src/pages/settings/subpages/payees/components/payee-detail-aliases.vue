<template>
  <Card class="px-5 py-5 sm:px-6 sm:py-6">
    <div class="flex items-baseline justify-between gap-3">
      <h3 class="flex items-center gap-2 text-sm font-semibold">
        {{ $t('payees.detail.aliasesHeading') }}
        <span
          class="bg-muted text-muted-foreground inline-flex min-w-5 items-center justify-center rounded-full px-1.5 py-0.5 text-xs font-medium tabular-nums"
        >
          {{ aliases?.length ?? 0 }}
        </span>
      </h3>
      <Button variant="outline" size="sm" :disabled="!isLoaded" @click="emit('add')">
        <PlusIcon class="size-4" />
        {{ $t('payees.detail.addAlias') }}
      </Button>
    </div>

    <ul
      v-if="aliases && aliases.length > 0"
      class="divide-border border-border mt-3 divide-y overflow-hidden rounded-md border"
    >
      <li
        v-for="alias in aliases"
        :key="alias.id"
        class="hover:bg-muted/30 flex items-center justify-between gap-2 px-3 py-2 text-sm transition-colors"
      >
        <span class="truncate font-medium">{{ alias.rawName }}</span>
        <DesktopOnlyTooltip
          :content="
            alias.isCanonical ? $t('payees.detail.cannotDeleteCanonicalAlias') : $t('payees.detail.deleteAliasConfirm')
          "
        >
          <Button
            variant="ghost-destructive"
            size="icon-sm"
            :disabled="alias.isCanonical"
            :aria-label="$t('payees.detail.deleteAliasConfirm')"
            @click="emit('delete-alias', alias.id)"
          >
            <Trash2Icon class="size-4" />
          </Button>
        </DesktopOnlyTooltip>
      </li>
    </ul>

    <div
      v-else
      class="border-border bg-muted/20 text-muted-foreground mt-3 flex flex-col items-center gap-1.5 rounded-md border border-dashed px-4 py-6 text-center"
    >
      <TagsIcon class="size-5" />
      <p class="text-sm leading-snug">{{ $t('payees.detail.aliasesEmpty') }}</p>
    </div>
  </Card>
</template>

<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Card } from '@/components/lib/ui/card';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { PayeeAliasModel } from '@bt/shared/types';
import { PlusIcon, TagsIcon, Trash2Icon } from '@lucide/vue';

defineProps<{
  isLoaded: boolean;
  aliases?: ReadonlyArray<Pick<PayeeAliasModel, 'id' | 'rawName' | 'isCanonical'>>;
}>();

const emit = defineEmits<{
  add: [];
  'delete-alias': [id: PayeeAliasModel['id']];
}>();
</script>
