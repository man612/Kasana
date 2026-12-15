<script setup lang="ts">
import { computed } from 'vue';
const props=defineProps<{value:number;label:string;colorClass?:string}>();
const bounded=computed(()=>Math.min(100,Math.max(0,props.value)));
</script>
<template>
  <div class="nx-progress" :class="colorClass" role="progressbar" :aria-label="label" :aria-valuemin="0" :aria-valuemax="100" :aria-valuenow="bounded">
    <svg viewBox="0 0 100 100" aria-hidden="true">
      <circle cx="50" cy="50" r="42" class="track" />
      <circle cx="50" cy="50" r="42" class="value" pathLength="100" :stroke-dasharray="bounded+' 100'" transform="rotate(-90 50 50)" />
    </svg>
    <span aria-hidden="true">{{ value }}<small>%</small></span>
  </div>
</template>
<style scoped>
.nx-progress {width:100px;aspect-ratio:1;position:relative;display:grid;place-items:center;flex:none;}
svg{position:absolute;inset:0;width:100%;height:100%;fill:none;stroke-width:7;}
.track{stroke:var(--muted);}
.value{stroke:currentColor;stroke-linecap:round;transition:stroke-dasharray var(--nx-motion-slow) var(--nx-motion-ease);}
span{font-size:var(--nx-type-hero);font-weight:600;font-variant-numeric:tabular-nums;letter-spacing:-.05em;}
small{font-size:var(--nx-type-body);letter-spacing:0;}
@media(max-width:767px){.nx-progress{width:82px}}
</style>
