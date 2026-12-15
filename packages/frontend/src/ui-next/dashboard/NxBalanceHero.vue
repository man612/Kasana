<script setup lang="ts">
import {kProvider} from 'konsta/vue';
import {Loader2Icon} from '@lucide/vue';
import NxPanel from '../foundation/NxPanel.vue';
defineProps<{isFetching?:boolean}>();
</script>
<template>
 <kProvider theme="ios" dark>
  <NxPanel class="nx-balance-hero" data-ui-next-balance-hero>
   <header class="nx-balance-heading">
    <h2><slot name="title"/></h2>
    <div class="nx-balance-actions"><Loader2Icon v-if="isFetching" :size="16" class="animate-spin" aria-hidden="true"/><slot name="action"/></div>
   </header>
   <div class="nx-balance-content"><slot/></div>
  </NxPanel>
 </kProvider>
</template>
<style scoped>
.nx-balance-hero{padding:14px 18px 6px;display:grid;gap:0;min-width:0;container-type:inline-size;border-radius:var(--nx-bento-radius);}
.nx-balance-heading{display:flex;align-items:center;justify-content:space-between;gap:8px;min-height:38px}
.nx-balance-heading h2{margin:0;color:var(--nx-muted);font-size:var(--nx-type-caption);font-weight:400}
.nx-balance-actions{display:flex;align-items:center;gap:6px;color:var(--nx-muted)}
.nx-balance-content{min-width:0;display:flex;flex-direction:column;gap:4px}
.nx-balance-content :deep([data-testid=balance-trend-sparkline]){margin:4px -2px 0;min-width:0}
.nx-balance-content :deep([data-testid=balance-trend-sparkline] svg){height:clamp(64px,12vw,140px);color:var(--app-savings-color)}
.nx-balance-content :deep([data-testid=balance-trend-details]){padding:0;min-height:44px;font-size:11px;font-weight:500}
@media(max-width:767px){.nx-balance-hero{padding:10px 14px 8px;gap:0;border-radius:var(--nx-bento-radius)}.nx-balance-content{gap:1px}.nx-balance-content :deep([data-testid=balance-trend-sparkline] svg){height:80px}}
</style>
