<script setup lang="ts">
import { truncateOwnerUsername } from '@/common/utils/account-display';
import HintIcon from '@/components/common/hint-icon.vue';
import { computed } from 'vue';

const props = defineProps<{ ownerUsername: string; drawer?: boolean }>();
const ownerHandle = computed(() => `@${truncateOwnerUsername(props.ownerUsername)}`);
</script>

<template>
  <div
    :class="
      drawer
        ? 'bg-muted/40 text-foreground mb-3 flex items-center justify-between gap-2 rounded-md px-3 py-2 text-xs'
        : 'bg-muted/40 text-foreground flex items-center gap-2 border-b px-3 py-2 text-xs'
    "
    role="note"
  >
    <span>{{ $t('fields.categorySelect.sharedOwnerNotice', { owner: ownerHandle }) }}</span>
    <HintIcon :content="$t('fields.categorySelect.sharedOwnerNoticeTooltip', { owner: ownerHandle })" />
  </div>
</template>
