<script setup lang="ts">
import { kCard } from 'konsta/vue';
</script>
<template>
  <kCard class="nx-panel" :content-wrap="false" :raised="false" :outline="false" :colors="{bgIos:'bg-card',textIos:'text-card-foreground'}">
    <slot />
  </kCard>
</template>
