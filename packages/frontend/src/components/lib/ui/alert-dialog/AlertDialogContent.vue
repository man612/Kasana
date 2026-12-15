<script setup lang="ts">
import OverlayLayer from '@/components/common/overlay-layer.vue';
import { cn } from '@/lib/utils';
import { computed } from 'vue';
import {
  AlertDialogContent,
  type AlertDialogContentEmits,
  type AlertDialogContentProps,
  AlertDialogOverlay,
  AlertDialogPortal,
  injectDialogRootContext,
  useEmitAsProps,
} from 'reka-ui';

const props = defineProps<
  AlertDialogContentProps & {
    class?: string;
    onBackdropClick?: () => void;
  }
>();
const emits = defineEmits<AlertDialogContentEmits>();

const { open } = injectDialogRootContext();
const emitsAsProps = useEmitAsProps(emits);
const delegatedProps = computed(() => {
  const { class: _class, onBackdropClick: _backdropClick, ...delegated } = props;
  return delegated;
});
</script>

<template>
  <AlertDialogPortal>
    <OverlayLayer :open="open">
      <AlertDialogOverlay
        data-lajur-backdrop
        @click.stop.prevent="open && props.onBackdropClick?.()"
        class="lajur-confirmation-backdrop lajur-scrim-dialog lajur-scrim-blur fixed inset-0 z-(--z-over-dialog)"
      />
      <AlertDialogContent
        :inert="!open"
        aria-modal="true"
        v-bind="{ ...delegatedProps, ...emitsAsProps }"
        :class="
          cn(
            'lajur-floating-surface lajur-confirmation-surface border-border bg-dialog fixed top-1/2 left-1/2 z-(--z-over-dialog) grid w-full max-w-lg -translate-x-1/2 -translate-y-1/2 grid-cols-1 gap-4 rounded-2xl border p-6 shadow-xl md:w-full',
            props.class,
          )
        "
      >
        <slot />
      </AlertDialogContent>
    </OverlayLayer>
  </AlertDialogPortal>
</template>

<style scoped>
@media (prefers-reduced-motion: no-preference) {
  .lajur-confirmation-surface[data-state='open'] {
    animation: confirmation-enter var(--kasana-motion-normal) var(--kasana-motion-ease) both;
  }

  .lajur-confirmation-surface[data-state='closed'] {
    pointer-events: none;
    animation: confirmation-exit var(--kasana-motion-exit) var(--kasana-motion-exit-ease) both;
  }

  .lajur-confirmation-backdrop[data-state='open'] {
    animation: confirmation-dim var(--kasana-motion-normal) var(--kasana-motion-ease) both;
  }

  .lajur-confirmation-backdrop[data-state='closed'] {
    animation: confirmation-clear var(--kasana-motion-exit) var(--kasana-motion-exit-ease) both;
  }
}

@keyframes confirmation-enter {
  from {
    opacity: 0;
    transform: translateY(16px) scale(0.975);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@keyframes confirmation-exit {
  to {
    opacity: 0;
    transform: translateY(10px) scale(0.985);
  }
}

@keyframes confirmation-dim {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}

@keyframes confirmation-clear {
  from {
    opacity: 1;
  }
  to {
    opacity: 0;
  }
}
</style>
