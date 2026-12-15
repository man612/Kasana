<script setup lang="ts">
import NxPanel from './NxPanel.vue';
</script>
<template>
  <NxPanel class="nx-metric-tile">
    <div class="nx-metric-head"><slot name="head"/></div>
    <div class="nx-metric-body"><slot/></div>
    <div v-if="$slots.context" class="nx-metric-context"><slot name="context"/></div>
  </NxPanel>
</template>
<style scoped>
.nx-metric-tile{display:flex;flex-direction:column;gap:20px;padding:18px;min-height:230px;}
.nx-metric-head{display:flex;align-items:flex-start;gap:10px;}
.nx-metric-body{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-block:auto;}
.nx-metric-context{display:flex;align-items:center;flex-wrap:wrap;gap:5px 10px;padding-top:12px;border-top:1px solid color-mix(in srgb,var(--nx-ink) 10%,transparent);font-size:var(--nx-type-caption);color:var(--nx-muted);}
@media(max-width:767px){.nx-metric-tile{gap:12px;padding:14px;min-height:188px}.nx-metric-context{padding-top:8px}.nx-metric-head{gap:8px}}
</style>
