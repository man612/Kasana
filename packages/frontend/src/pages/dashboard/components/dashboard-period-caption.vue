<script lang="ts" setup>
import { type ComponentPublicInstance, onBeforeUnmount, ref } from 'vue';

defineProps<{ caption: string }>();

const labelWidth = ref<number>();
let labelElement: Element | null = null;
const labelObserver = new ResizeObserver(([entry]) => {
  if (entry) labelWidth.value = Math.ceil(entry.contentRect.width);
});
const observeLabel = (element: Element | ComponentPublicInstance | null) => {
  if (element === labelElement) return;
  labelObserver.disconnect();
  labelElement = element instanceof Element ? element : null;
  if (!labelElement) return;
  labelWidth.value = Math.ceil(labelElement.getBoundingClientRect().width);
  labelObserver.observe(labelElement);
};
onBeforeUnmount(() => labelObserver.disconnect());
</script>

<template>
  <span
    class="relative block max-w-full min-w-0 overflow-hidden text-center motion-safe:transition-[width] motion-safe:duration-200"
    :style="{ width: labelWidth === undefined ? undefined : labelWidth + 'px' }"
    aria-hidden="true"
  >
    <span :ref="observeLabel" class="invisible block w-max max-w-[calc(100cqi-5.5rem)] truncate">{{ caption }}</span>
    <Transition name="period-label">
      <span :key="caption" class="absolute inset-0 truncate">{{ caption }}</span>
    </Transition>
  </span>
</template>

<style scoped>
@media (prefers-reduced-motion: no-preference) {
  .period-label-enter-active,
  .period-label-leave-active {
    transition:
      opacity 170ms ease-out,
      transform 170ms cubic-bezier(0.22, 1, 0.36, 1);
  }
  .period-label-enter-from {
    opacity: 0;
    transform: translateX(calc(var(--period-direction) * 9px));
  }
  .period-label-leave-to {
    opacity: 0;
    transform: translateX(calc(var(--period-direction) * -9px));
  }
  .period-label-leave-active:not(:nth-last-child(2)) {
    visibility: hidden;
  }
}
</style>
