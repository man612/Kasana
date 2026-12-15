<script setup lang="ts">
defineProps<{kind:number;active:boolean}>();
</script>
<template>
<svg class="nx-dock-icon" :data-kind="kind" :data-active="active" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.35" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true">
 <g v-if="kind===0"><rect x="3" y="3" width="8" height="8" rx="2"/><rect x="13" y="3" width="8" height="8" rx="2"/><rect x="3" y="13" width="8" height="8" rx="2"/><rect x="13" y="13" width="8" height="8" rx="2"/></g>
 <g v-else-if="kind===1"><path d="M4 6h14a3 3 0 0 1 3 3v10H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3h11v3"/><g class="clasp"><rect x="14" y="10" width="7" height="5" rx="1.5"/><circle cx="16.5" cy="12.5" r=".35"/></g></g>
 <g v-else-if="kind===2"><path class="paper" d="M5 3h14v18l-3-2-4 2-4-2-3 2z"/><path class="ink" pathLength="1" d="M8 8h8M8 12h8M8 16h5"/></g>
 <g v-else><path d="M3 20h18"/><path class="bar" d="M5 17v-5h3v5"/><path class="bar" d="M10.5 17V5h3v12"/><path class="bar" d="M16 17V9h3v8"/></g>
</svg>
</template>
<style scoped>
.nx-dock-icon{flex:none;}
[data-active=true][data-kind="0"] rect{transform-box:fill-box;transform-origin:center;animation:tile var(--kasana-motion-normal) var(--kasana-motion-ease) both;}
[data-active=true][data-kind="0"] rect:nth-child(2){animation-delay:12ms;}[data-active=true][data-kind="0"] rect:nth-child(3){animation-delay:24ms;}[data-active=true][data-kind="0"] rect:nth-child(4){animation-delay:36ms;}
[data-active=true] .clasp{transform-box:fill-box;transform-origin:left center;animation:clasp var(--kasana-motion-normal) var(--kasana-motion-ease) both;}
[data-active=true] .paper{transform-origin:center;animation:paper var(--kasana-motion-normal) var(--kasana-motion-ease) both;}
[data-active=true] .ink{stroke-dasharray:1;animation:ink var(--kasana-motion-normal) var(--kasana-motion-ease) both;}
[data-active=true] .bar{transform-box:fill-box;transform-origin:center bottom;animation:grow var(--kasana-motion-normal) var(--kasana-motion-ease) both;}
[data-active=true] .bar:nth-child(3){animation-delay:18ms;}[data-active=true] .bar:nth-child(4){animation-delay:36ms;}
@keyframes tile{0%{transform:scale(.6);opacity:.3;}65%{transform:scale(1.13);}100%{transform:scale(1);opacity:1;}}
@keyframes clasp{0%{transform:translateX(-2px) rotate(-20deg);}60%{transform:translateX(1px) rotate(9deg);}100%{transform:none;}}
@keyframes paper{0%{transform:translateY(3px) scaleY(.83);}65%{transform:translateY(-1px) scaleY(1.05);}100%{transform:none;}}
@keyframes ink{0%{stroke-dashoffset:1;}100%{stroke-dashoffset:0;}}
@keyframes grow{0%{transform:scaleY(.25);opacity:.4;}70%{transform:scaleY(1.12);}100%{transform:scaleY(1);opacity:1;}}
@media(prefers-reduced-motion:reduce){svg,svg *{animation:none!important;}}
</style>
