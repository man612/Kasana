<script setup lang="ts">
defineProps<{ kind: number }>();
</script>
<template>
  <svg class="lajur-dock-glyph" :data-kind="kind" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.15" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <g v-if="kind === 0">
      <rect x="3" y="3" width="8" height="8" rx="2"/><rect x="13" y="3" width="8" height="8" rx="2"/>
      <rect x="3" y="13" width="8" height="8" rx="2"/><rect x="13" y="13" width="8" height="8" rx="2"/>
    </g>
    <g v-else-if="kind === 1"><path d="M4 6h14a3 3 0 0 1 3 3v10H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3h11v3"/><rect x="14" y="10" width="7" height="5" rx="1.5"/><circle cx="16.5" cy="12.5" r=".35"/></g>
    <g v-else-if="kind === 2"><path d="M5 3h14v18l-3-2-4 2-4-2-3 2z"/><path d="M8 8h8M8 12h8M8 16h5"/></g>
    <g v-else><path d="M3 20h18"/><path d="M5 17v-5h3v5"/><path d="M10.5 17V5h3v12"/><path d="M16 17V9h3v8"/></g>
  </svg>
</template>
