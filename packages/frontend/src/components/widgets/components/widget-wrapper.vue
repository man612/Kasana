<template>
  <kProvider theme="ios" dark>
    <kCard
      v-bind="$attrs"
      :content-wrap="false"
      :colors="{ bgIos: 'bg-card', textIos: 'text-card-foreground' }"
      :class="[
        cn('k-ios lajur-financial-surface flex min-w-0 flex-col', $attrs.class as string),
        isDashboard ? (fitContent ? 'h-fit' : 'h-full') : { 'max-h-87.5': !higher, 'max-h-181': higher },
      ]"
    >
      <header class="flex shrink-0 flex-col gap-2 px-5 pt-5 pb-3">
        <slot name="header">
          <div class="grid grid-cols-[minmax(0,1fr)_max-content] items-start gap-2">
            <div class="flex min-w-0 items-center gap-2">
              <h3 class="min-w-0 text-sm font-semibold tracking-tight">
                <slot name="title" />
              </h3>
              <Loader2Icon v-if="isFetching" class="text-muted-foreground size-4 shrink-0 animate-spin" />
            </div>
            <div class="flex min-h-7 items-center justify-end gap-1 self-start [&_button]:shrink-0">
              <slot name="action" />
            </div>
          </div>
        </slot>
      </header>
      <div
        class="px-5 pb-5"
        :class="isDashboard ? 'flex min-h-0 flex-1 flex-col overflow-hidden' : 'h-full overflow-y-auto'"
      >
        <slot />
      </div>
    </kCard>
  </kProvider>
</template>

<script setup lang="ts">
import { cn } from '@/lib/utils';
import { Loader2Icon } from '@lucide/vue';
import { kCard, kProvider } from 'konsta/vue';
import { inject } from 'vue';

defineOptions({ inheritAttrs: false });

withDefaults(
  defineProps<{
    higher?: boolean;
    isFetching?: boolean;
    fitContent?: boolean;
  }>(),
  {
    isFetching: false,
  },
);

const isDashboard = inject<boolean>('dashboard-widget-stretch', false);
</script>
