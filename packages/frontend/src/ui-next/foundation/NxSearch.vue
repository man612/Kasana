<script setup lang="ts">
import { SearchIcon, XIcon } from '@lucide/vue';
const model=defineModel<string>({required:true});
defineProps<{label:string}>();
</script>
<template>
  <div class="nx-search">
    <SearchIcon :size="20" :stroke-width="1.15" aria-hidden="true"/>
    <input v-model="model" type="search" :aria-label="label" :placeholder="label"/>
    <button v-if="model" type="button" :aria-label="$t('common.actions.clear')" @click="model=''"><XIcon :size="18" :stroke-width="1.15"/></button>
  </div>
</template>
<style scoped>
.nx-search{display:flex;align-items:center;gap:9px;min-width:0;min-height:48px;background:var(--nx-surface);border-radius:var(--nx-pill);padding:0 13px;color:var(--nx-muted);}
input{min-width:0;flex:1;border:0;background:transparent;color:var(--nx-ink);font:inherit;font-size:var(--nx-type-body);outline:none;}
.nx-search:focus-within{outline:2px solid var(--ring);}
button{display:grid;place-items:center;width:32px;height:32px;border:0;border-radius:50%;background:transparent;color:inherit;}
input::-webkit-search-cancel-button{display:none;}
</style>
