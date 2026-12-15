<script setup lang="ts">
import { kButton } from 'konsta/vue';
withDefaults(defineProps<{tone?:'primary'|'secondary'|'quiet';disabled?:boolean}>(),{tone:'primary'});
</script>
<template>
  <kButton component="button" type="button" inline :disabled="disabled" :clear="tone==='quiet'"
    :data-tone="tone" class="nx-action" data-nx-button data-kasana-interactive
    :colors="{fillBgIos:'bg-transparent',fillTextIos:'text-foreground',clearBgIos:'bg-transparent',textIos:'text-foreground'}">
    <slot />
  </kButton>
</template>
