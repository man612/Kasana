<template>
  <!-- The toolbar is sticky and scrolls over the tree, so every state it can take needs an
       opaque background. It is a single non-wrapping row with truncating text: state changes
       swap the message but must never change the toolbar height, or the tree shifts mid-drag. -->
  <div
    v-if="!isTouchPointer"
    :class="
      cn([
        'bg-card sticky top-0 z-10 mb-3 flex min-h-12 items-center gap-3 rounded-md border px-3 py-2 transition-colors',
        canDropOnTopLevel && 'border-primary bg-accent border-dashed',
        isTopLevelZoneActive && 'ring-primary ring-2 ring-inset',
      ])
    "
    @dragover="emit('top-dragover', $event)"
    @dragleave="emit('top-dragleave')"
    @drop.prevent="emit('top-drop')"
  >
    <div class="flex min-w-0 flex-1 items-center gap-3">
      <template v-if="draggedCategory">
        <span v-if="dragHoverError" class="text-warning-text truncate text-sm">{{ dragHoverError }}</span>
        <span v-else-if="canDropOnTopLevel" class="text-primary-text truncate text-sm">
          {{ $t('settings.categories.dropToTopLevel', { name: draggedCategory.name }) }}
        </span>
        <span v-else class="text-muted-foreground truncate text-sm">
          {{ $t('settings.categories.dropErrors.alreadyTopLevel') }}
        </span>
      </template>

      <template v-else-if="isOrganizing">
        <template v-if="queuedMoves.length">
          <Popover v-model:open="queuePopoverOpen">
            <PopoverTrigger as-child>
              <Button variant="soft-primary" size="sm" class="shrink-0 gap-1">
                {{ $t('settings.categories.movesQueued', queuedMoves.length) }}
                <ChevronDownIcon class="size-3.5" />
              </Button>
            </PopoverTrigger>
            <!-- Auto-focus would land on the first ✕ button and instantly open its tooltip. -->
            <PopoverContent align="start" class="w-80 p-1" @open-auto-focus.prevent>
              <div
                v-for="move in queuedMoves"
                :key="move.categoryId"
                class="flex items-center gap-2 rounded-md px-2 py-1 text-sm"
              >
                <span class="truncate">{{ move.name }}</span>
                <span class="text-muted-foreground truncate">→ {{ move.destinationName }}</span>
                <DesktopOnlyTooltip :content="$t('settings.categories.unqueueMove')">
                  <Button
                    variant="ghost"
                    size="icon-sm"
                    class="ml-auto size-7 shrink-0"
                    @click="emit('unqueue', move.categoryId)"
                  >
                    <XIcon class="size-3.5" />
                  </Button>
                </DesktopOnlyTooltip>
              </div>
            </PopoverContent>
          </Popover>
          <span v-if="queuedMoves.length === 1" class="text-muted-foreground truncate text-sm">
            {{ queuedMoves[0]?.name }} → {{ queuedMoves[0]?.destinationName }}
          </span>
        </template>
        <span v-else class="text-muted-foreground truncate text-sm">{{ $t('settings.categories.organizeHint') }}</span>
      </template>

      <span v-else class="text-muted-foreground truncate text-sm">
        {{ $t('settings.categories.categoriesCount', categoryCount) }}
      </span>
    </div>

    <div class="flex shrink-0 items-center gap-2">
      <template v-if="isOrganizing">
        <Button variant="ghost" size="sm" :disabled="isSavingMoves" @click="emit('cancel')">
          {{ $t('common.actions.cancel') }}
        </Button>
        <Button size="sm" class="gap-1.5" :disabled="!hasPendingChanges || isSavingMoves" @click="emit('save')">
          <LoaderCircleIcon v-if="isSavingMoves" class="size-4 animate-spin" />
          {{ $t('settings.categories.saveChanges') }}
        </Button>
      </template>
      <Button v-else variant="outline" size="sm" @click="emit('organize')">
        {{ $t('settings.categories.organizeButton') }}
      </Button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { type FormattedCategory } from '@/common/types';
import { Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { cn } from '@/lib/utils';
import type { RecordId } from '@bt/shared/types';
import { ChevronDownIcon, LoaderCircleIcon, XIcon } from '@lucide/vue';
import { useMediaQuery } from '@vueuse/core';

import type { QueuedCategoryMove } from '../use-category-organization';

defineProps<{
  categoryCount: number;
  isOrganizing: boolean;
  isSavingMoves: boolean;
  hasPendingChanges: boolean;
  queuedMoves: QueuedCategoryMove[];
  draggedCategory: FormattedCategory | null;
  dragHoverError: string | null;
  canDropOnTopLevel: boolean;
  isTopLevelZoneActive: boolean;
}>();

const queuePopoverOpen = defineModel<boolean>('queuePopoverOpen', { required: true });
const emit = defineEmits<{
  'top-dragover': [event: DragEvent];
  'top-dragleave': [];
  'top-drop': [];
  unqueue: [id: RecordId];
  save: [];
  cancel: [];
  organize: [];
}>();

// Native HTML5 drag does not fire from touch; Move to… and Edit remain available.
const isTouchPointer = useMediaQuery('(pointer: coarse)');
</script>
