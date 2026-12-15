<script setup lang="ts">
import MenuScrim from '@/components/common/menu-scrim.vue';
import OverlayLayer from '@/components/common/overlay-layer.vue';
import { cn } from '@/lib/utils';
import {
  DropdownMenuContent,
  type DropdownMenuContentEmits,
  type DropdownMenuContentProps,
  DropdownMenuPortal,
  injectDropdownMenuRootContext,
  useForwardPropsEmits,
} from 'reka-ui';

defineOptions({ inheritAttrs: false });

const props = withDefaults(defineProps<DropdownMenuContentProps>(), {
  sideOffset: 6,
  align: 'start',
});
const emits = defineEmits<DropdownMenuContentEmits>();

const forwarded = useForwardPropsEmits(props, emits);
const menu = injectDropdownMenuRootContext();
</script>

<template>
  <DropdownMenuPortal>
    <OverlayLayer :open="menu.open.value">
      <MenuScrim :open="menu.open.value" />
      <DropdownMenuContent
        :inert="!menu.open.value"
        :class="
          cn(
            'lajur-floating-surface nx-popup-menu bg-popover text-popover-foreground data-[state=open]:animate-in data-[state=closed]:animate-out data-[state=open]:fade-in-0 data-[state=closed]:fade-out-0 data-[side=bottom]:slide-in-from-top-2 data-[side=left]:slide-in-from-right-2 data-[side=right]:slide-in-from-left-2 data-[side=top]:slide-in-from-bottom-2 pointer-events-auto z-(--z-over-dialog) max-w-[calc(100vw-1.5rem)] min-w-32 overflow-y-auto overscroll-contain rounded-md border p-1 shadow-md duration-200 motion-reduce:animate-none!',
            $attrs.class ?? '',
          )
        "
        v-bind="{ ...$attrs, ...forwarded }"
        :collision-padding="12"
        :style="{ maxHeight: 'min(calc(100dvh - 1.5rem), var(--reka-dropdown-menu-content-available-height, 100dvh))' }"
      >
        <slot />
      </DropdownMenuContent>
    </OverlayLayer>
  </DropdownMenuPortal>
</template>
