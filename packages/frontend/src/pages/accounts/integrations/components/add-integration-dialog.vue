<template>
  <ResponsiveDialog :open="open" dialog-content-class="sm:max-w-lg" @update:open="emit('update:open', $event)">
    <template #title>{{ t('pages.integrations.addDialog.titleSelect') }}</template>
    <p class="font-medium">{{ t('pages.integrations.addDialog.indonesiaNoticeTitle') }}</p>
    <p class="text-muted-foreground mt-2 text-sm leading-relaxed">
      {{ t('pages.integrations.addDialog.indonesiaNotice') }}
    </p>
  </ResponsiveDialog>
</template>

<script lang="ts" setup>
import type { BankProvider } from '@/api/bank-data-providers';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import { useI18n } from 'vue-i18n';

defineProps<{ open: boolean; providers: BankProvider[] }>();
const emit = defineEmits<{ 'update:open': [value: boolean]; 'integration-added': [] }>();
const { t } = useI18n();
</script>
