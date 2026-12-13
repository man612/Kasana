<script setup lang="ts">
import type { SubscriptionDetail } from '@/api/subscriptions';
import BrandLogo from '@/components/common/brand-logo.vue';
import { toEntityLogoDisplayProps } from '@/components/common/logo-selection';
import Button from '@/components/lib/ui/button/Button.vue';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { CheckIcon, CirclePauseIcon, EllipsisVerticalIcon, RepeatIcon, Trash2Icon } from '@lucide/vue';

import SubscriptionTypeBadge from './subscription-type-badge.vue';

defineProps<{
  subscription: Pick<
    SubscriptionDetail,
    | 'name'
    | 'type'
    | 'notes'
    | 'isActive'
    | 'logoDomain'
    | 'logoSource'
    | 'logoInitials'
    | 'logoColor'
    | 'logoIcon'
    | 'logoImageId'
  >;
  isCompleted: boolean;
  isToggling: boolean;
}>();

const actionsOpen = defineModel<boolean>('actionsOpen', { required: true });
const emit = defineEmits<{ 'toggle-active': []; delete: [] }>();
</script>

<template>
  <div class="mb-6 flex flex-wrap items-start justify-between gap-4">
    <div>
      <div class="flex items-center gap-3">
        <BrandLogo v-bind="toEntityLogoDisplayProps(subscription)" :name="subscription.name" class="size-10" />
        <h1 class="text-2xl font-semibold tracking-tight">{{ subscription.name }}</h1>
        <SubscriptionTypeBadge :type="subscription.type" size="md" />
        <span
          v-if="isCompleted"
          class="bg-success-text/10 text-success-text inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs"
        >
          <CheckIcon class="size-3" />
          {{ $t('planned.subscriptions.completed') }}
        </span>
        <span
          v-else-if="!subscription.isActive"
          class="bg-muted text-muted-foreground inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs"
        >
          <CirclePauseIcon class="size-3" />
          {{ $t('planned.subscriptions.paused') }}
        </span>
      </div>
      <p v-if="subscription.notes" class="text-muted-foreground mt-1 text-sm">{{ subscription.notes }}</p>
    </div>

    <!-- Desktop actions -->
    <div class="hidden items-center gap-2 lg:flex">
      <Button v-if="!isCompleted" variant="outline" size="sm" :disabled="isToggling" @click="emit('toggle-active')">
        <CirclePauseIcon v-if="subscription.isActive" class="size-4" />
        <RepeatIcon v-else class="size-4" />
        {{
          subscription.isActive
            ? $t('planned.subscriptions.pauseSubscription')
            : $t('planned.subscriptions.resumeSubscription')
        }}
      </Button>
      <Button variant="destructive" size="sm" @click="emit('delete')">
        <Trash2Icon class="size-4" />
        {{ $t('planned.subscriptions.deleteSubscription') }}
      </Button>
    </div>

    <!-- Mobile/tablet actions dropdown -->
    <Popover v-model:open="actionsOpen">
      <PopoverTrigger as-child class="lg:hidden">
        <Button type="button" variant="outline" size="icon-sm" :aria-label="$t('planned.subscriptions.actions.more')">
          <EllipsisVerticalIcon class="size-4" aria-hidden="true" />
        </Button>
      </PopoverTrigger>
      <PopoverContent align="end" class="flex w-auto min-w-48 flex-col gap-1 p-1">
        <Button
          v-if="!isCompleted"
          variant="ghost"
          size="sm"
          class="w-full justify-start"
          @click="
            actionsOpen = false;
            emit('toggle-active');
          "
        >
          <CirclePauseIcon v-if="subscription.isActive" class="size-4" />
          <RepeatIcon v-else class="size-4" />
          {{
            subscription.isActive
              ? $t('planned.subscriptions.pauseSubscription')
              : $t('planned.subscriptions.resumeSubscription')
          }}
        </Button>
        <Button
          variant="ghost-destructive"
          size="sm"
          class="w-full justify-start"
          @click="
            actionsOpen = false;
            emit('delete');
          "
        >
          <Trash2Icon class="size-4" />
          {{ $t('planned.subscriptions.deleteSubscription') }}
        </Button>
      </PopoverContent>
    </Popover>
  </div>
</template>
