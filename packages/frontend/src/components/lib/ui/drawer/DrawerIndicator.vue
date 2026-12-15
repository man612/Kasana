<script lang="ts" setup>
import { DrawerHandle } from 'vaul-vue';
</script>

<template>
  <DrawerHandle class="mx-auto mt-1 flex h-5 w-20 shrink-0 cursor-grab touch-none items-center justify-center active:cursor-grabbing">
    <span aria-hidden="true" class="bg-muted-foreground/40 h-[3px] w-[30px] rounded-full" />
  </DrawerHandle>
</template>
