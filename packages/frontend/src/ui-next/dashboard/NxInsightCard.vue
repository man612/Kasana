<script setup lang="ts">
import NxPanel from '../foundation/NxPanel.vue';
import {ArrowUpRightIcon} from '@lucide/vue';
defineProps<{title:string;details:string}>();
const emit=defineEmits<{open:[]}>();
</script>
<template>
 <NxPanel class="nx-insight" data-ui-next-insight>
  <header><h2>{{title}}</h2><button type="button" :aria-label="details" @click="emit('open')"><ArrowUpRightIcon :size="17" :stroke-width="1.15"/></button></header>
  <div class="nx-insight-content"><slot/></div>

 </NxPanel>
</template>
<style scoped>
.nx-insight{height:100%;min-height:148px;padding:9px 12px 10px;display:flex;flex-direction:column;gap:2px;border-radius:var(--nx-bento-radius);min-width:0;overflow-wrap:anywhere}
header{display:flex;align-items:center;justify-content:space-between;gap:4px}
h2{font-size:var(--nx-type-section);line-height:1.35;font-weight:500;margin:0;min-width:0}
header button{display:grid;place-items:center;min-width:44px;min-height:44px;margin:-4px -5px -4px 0;color:var(--nx-muted);border-radius:999px}
.nx-insight-content{display:flex;flex:1;flex-direction:column;gap:4px;min-width:0}
.nx-insight-footer{display:flex;justify-content:space-between;align-items:center;gap:3px;text-align:left;font-size:10px;font-weight:500;min-height:44px;padding:2px 0;border-top:1px solid color-mix(in srgb,var(--foreground) 8%,transparent);margin-top:auto}
.nx-insight-footer svg{flex:none}
</style>
