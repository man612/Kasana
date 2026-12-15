import { computed, readonly, shallowRef } from 'vue';

// One authority for overlay ordering and the dock's optical coverage.
// Entries live through their closing primitive's exit animation.
const layers = shallowRef<symbol[]>([]);
export const overlayLayerIds = readonly(layers);
export const hasOverlayLayer = computed(() => layers.value.length > 0);

export function registerOverlayLayer(id: symbol) {
  layers.value = [...layers.value.filter((entry) => entry !== id), id];
}

export function unregisterOverlayLayer(id: symbol) {
  if (layers.value.includes(id)) layers.value = layers.value.filter((entry) => entry !== id);
}
