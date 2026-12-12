<script setup lang="ts">
defineProps<{
  fileName: string;
  recordCount: number;
}>();

const emit = defineEmits<{ changeFile: [] }>();
</script>

<template>
  <div class="bg-muted/30 border-border mb-4 flex items-center justify-between rounded border p-3 text-xs">
    <div>
      <strong>{{ $t('settings.admin.priceUpload.fieldMapper.fileInfo') }}</strong> {{ fileName }} ({{
        $t('settings.admin.priceUpload.fieldMapper.records', { count: recordCount })
      }})
    </div>
    <button
      type="button"
      class="text-muted-foreground hover:text-foreground text-xs underline"
      @click="emit('changeFile')"
    >
      {{ $t('settings.admin.priceUpload.fieldMapper.changeFileButton') }}
    </button>
  </div>
</template>
