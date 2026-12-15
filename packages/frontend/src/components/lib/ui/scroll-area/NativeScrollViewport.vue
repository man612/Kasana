<script setup lang="ts">
import { ref } from 'vue';

// The public scroll viewport contract is shared with the existing Reka
// adapter. Keep the inner block and selector used by scroll restoration.
const viewportElement = ref<HTMLDivElement | null>(null);
defineExpose({ viewportElement });
</script>

<template>
  <div
    ref="viewportElement"
    data-reka-scroll-area-viewport
    data-lajur-native-scroll
    tabindex="0"
    class="lajur-native-scroll-viewport"
  >
    <div><slot /></div>
  </div>
</template>

<style scoped>
.lajur-native-scroll-viewport {
  overflow-x: hidden;
  overflow-y: auto;
  scrollbar-width: none;
  -webkit-overflow-scrolling: touch;
}
.lajur-native-scroll-viewport::-webkit-scrollbar {
  display: none;
}
</style>
