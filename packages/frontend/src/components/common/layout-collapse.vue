<script setup lang="ts">
import {ref,watch} from 'vue';
const props=defineProps<{open:boolean;lazy?:boolean}>();
// Mount once on first reveal, then retain state and transition semantics.
const visited=ref(props.open);
watch(()=>props.open,open=>{if(open)visited.value=true});
</script>

<template>
  <div
    class="grid duration-(--kasana-motion-normal) ease-(--kasana-motion-ease) motion-reduce:transition-none"
    :class="[open ? 'grid-rows-[1fr] opacity-100' : 'grid-rows-[0fr] opacity-0', lazy ? 'transition-opacity' : 'transition-[grid-template-rows,opacity]']"
    :inert="!open"
  >
    <div class="min-h-0 [overflow-x:visible] [overflow-y:clip]">
      <slot v-if="!lazy || visited || open" />
    </div>
  </div>
</template>
