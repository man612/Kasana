<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { PlusIcon, SearchIcon } from '@lucide/vue';

defineProps<{
  isLinking: boolean;
  hasSelectedCandidate: boolean;
}>();
const emit = defineEmits<{ 'manual-search': []; 'create-transaction': []; link: [] }>();
</script>

<template>
  <Button type="button" variant="ghost-primary" class="sm:mr-auto" :disabled="isLinking" @click="emit('manual-search')">
    <SearchIcon class="size-4" />
    {{ $t('dialogs.attachInvoice.searchManually') }}
  </Button>
  <Button type="button" variant="ghost-primary" :disabled="isLinking" @click="emit('create-transaction')">
    <PlusIcon class="size-4" />
    {{ $t('dialogs.attachInvoice.createTransaction') }}
  </Button>
  <Button type="button" :disabled="!hasSelectedCandidate || isLinking" :loading="isLinking" @click="emit('link')">
    {{ $t('dialogs.attachInvoice.link') }}
  </Button>
</template>
