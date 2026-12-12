<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { ChevronDownIcon, GripVerticalIcon, LoaderCircleIcon } from '@lucide/vue';

defineProps<{
  groupCount: number;
  draggedGroup: { name: string } | null;
  dragHoverError: string | null;
  canDropOnTopLevel: boolean;
  isOrganizing: boolean;
  isTouchPointer: boolean;
  queuedMoves: { groupId: string; name: string; destinationName: string }[];
  isSavingMoves: boolean;
}>();

const queueOpen = defineModel<boolean>('queueOpen', { required: true });
const emit = defineEmits<{
  organize: [];
  cancel: [];
  save: [];
}>();
</script>

<template>
  <div class="flex min-w-0 flex-1 items-center gap-3">
    <template v-if="draggedGroup">
      <span v-if="dragHoverError" class="text-warning-text truncate text-sm">{{ dragHoverError }}</span>
      <span v-else-if="canDropOnTopLevel" class="text-primary-text truncate text-sm">
        {{
          $t('settings.accountGroups.organize.dropToTopLevel', {
            name: draggedGroup.name,
          })
        }}
      </span>
      <span v-else class="text-muted-foreground truncate text-sm">
        {{ $t('settings.accountGroups.organize.dropErrors.alreadyTopLevel') }}
      </span>
    </template>

    <template v-else-if="isOrganizing">
      <Popover v-if="queuedMoves.length" v-model:open="queueOpen">
        <PopoverTrigger as-child>
          <Button variant="soft-primary" size="sm" class="shrink-0">
            {{ $t('settings.accountGroups.organize.movesCount', { count: queuedMoves.length }, queuedMoves.length) }}
            <ChevronDownIcon class="size-3.5" />
          </Button>
        </PopoverTrigger>
        <PopoverContent align="start" class="w-80 p-1">
          <ScrollArea class="max-h-64" viewport-class="max-h-64">
            <div
              v-for="move in queuedMoves"
              :key="move.groupId"
              class="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm"
            >
              <span class="truncate">{{ move.name }}</span>
              <span class="text-muted-foreground truncate">→ {{ move.destinationName }}</span>
            </div>
          </ScrollArea>
        </PopoverContent>
      </Popover>
      <span v-else class="text-muted-foreground truncate text-sm">
        {{ $t('settings.accountGroups.organize.hint') }}
      </span>
    </template>

    <span v-else class="text-muted-foreground truncate text-sm">
      {{ $t('settings.accountGroups.tree.groupsCount', { count: groupCount }, groupCount) }}
    </span>
  </div>

  <div class="flex shrink-0 items-center gap-2">
    <template v-if="isOrganizing">
      <Button variant="ghost" size="sm" :disabled="isSavingMoves" @click="emit('cancel')">
        {{ $t('common.actions.cancel') }}
      </Button>
      <Button size="sm" :disabled="!queuedMoves.length || isSavingMoves" @click="emit('save')">
        <LoaderCircleIcon v-if="isSavingMoves" class="size-4 animate-spin" />
        {{ $t('settings.accountGroups.organize.save') }}
      </Button>
    </template>
    <Button v-else-if="!isTouchPointer" variant="outline" size="sm" @click="emit('organize')">
      <GripVerticalIcon class="size-4" />
      {{ $t('settings.accountGroups.organize.button') }}
    </Button>
  </div>
</template>
