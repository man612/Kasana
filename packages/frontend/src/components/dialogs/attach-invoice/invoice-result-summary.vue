<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { useDateLocale } from '@/composable/use-date-locale';
import { invoiceCounterpartyName, type ExtractedInvoice } from '@bt/shared/types';
import { PencilIcon, ReceiptTextIcon } from '@lucide/vue';
import { parseISO } from 'date-fns';

defineProps<{
  invoice: ExtractedInvoice;
  fileName?: string;
  invoiceTotal: string;
  isLinking: boolean;
}>();
const emit = defineEmits<{ edit: [] }>();
const { format } = useDateLocale();
</script>

<template>
  <div class="bg-card overflow-hidden rounded-lg border">
    <div class="flex items-center gap-3 px-4 pt-3 pb-2">
      <div class="bg-primary/10 text-primary-text flex size-8 shrink-0 items-center justify-center rounded-md">
        <ReceiptTextIcon class="size-4" />
      </div>
      <div class="grid min-w-0 flex-1">
        <span class="truncate text-sm font-bold">
          {{ invoiceCounterpartyName({ invoice: invoice }) ?? invoice.vendorName }}
        </span>
        <span class="text-muted-foreground truncate text-xs">{{ fileName }}</span>
      </div>
      <Button
        type="button"
        variant="ghost-primary"
        size="sm"
        class="shrink-0"
        :disabled="isLinking"
        @click="emit('edit')"
      >
        <PencilIcon class="size-3.5" />
        {{ $t('dialogs.attachInvoice.fixDetails') }}
      </Button>
    </div>
    <div class="border-border mx-4 border-t border-dashed" />
    <dl class="grid grid-cols-3 gap-3 px-4 pt-2 pb-3 text-sm tabular-nums">
      <div class="grid min-w-0">
        <dt class="text-muted-foreground text-xs">
          {{ $t('dialogs.attachInvoice.invoice.number') }}
        </dt>
        <dd class="truncate font-medium">
          {{ invoice.invoiceNumber ?? '—' }}
        </dd>
      </div>
      <div class="grid">
        <dt class="text-muted-foreground text-xs">
          {{ $t('dialogs.attachInvoice.invoice.issued') }}
        </dt>
        <dd class="font-medium">
          {{ format(parseISO(invoice.issueDate), 'd MMM yyyy') }}
        </dd>
      </div>
      <div class="grid text-right">
        <dt class="text-muted-foreground text-xs">
          {{ $t('dialogs.attachInvoice.invoice.total') }}
        </dt>
        <dd class="font-bold">{{ invoiceTotal }}</dd>
      </div>
    </dl>
  </div>
</template>
