<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { formatUIAmount } from '@/js/helpers';
import { type InvoiceMatchResult, type RecordId, TRANSACTION_TYPES } from '@bt/shared/types';
import { PlusIcon, SearchIcon } from '@lucide/vue';
import { computed } from 'vue';

import InvoiceCandidateList from './invoice-candidate-list.vue';
import InvoiceResultSummary from './invoice-result-summary.vue';

const props = defineProps<{ result: InvoiceMatchResult; fileName?: string; isLinking: boolean }>();
const selectedId = defineModel<RecordId | null>({ required: true });
const emit = defineEmits<{ edit: []; 'manual-search': []; 'create-transaction': [] }>();

const invoiceTotal = computed(() =>
  formatUIAmount(props.result.invoice.totalAmount, { currency: props.result.invoice.currencyCode }),
);
</script>

<template>
  <InvoiceResultSummary
    :invoice="result.invoice"
    :file-name="fileName"
    :invoice-total="invoiceTotal"
    :is-linking="isLinking"
    @edit="emit('edit')"
  />
  <InvoiceCandidateList
    v-if="result.candidates.length"
    v-model="selectedId"
    :candidates="result.candidates"
    :currency-code="result.invoice.currencyCode"
    :is-income="result.invoice.transactionType === TRANSACTION_TYPES.income"
    :is-linking="isLinking"
  />

  <div v-else class="flex flex-col items-center gap-2 py-4 text-center">
    <div class="bg-muted text-muted-foreground flex size-12 items-center justify-center rounded-lg">
      <SearchIcon class="size-5" />
    </div>
    <p class="font-bold">
      {{ $t('dialogs.attachInvoice.empty.title') }}
    </p>
    <p class="text-muted-foreground max-w-sm text-sm">
      {{
        $t('dialogs.attachInvoice.empty.description', {
          total: invoiceTotal,
        })
      }}
    </p>
    <div class="mt-2 flex flex-wrap justify-center gap-2">
      <Button type="button" variant="soft-primary" :disabled="isLinking" @click="emit('manual-search')">
        <SearchIcon class="size-4" />
        {{ $t('dialogs.attachInvoice.searchManually') }}
      </Button>
      <Button type="button" :disabled="isLinking" @click="emit('create-transaction')">
        <PlusIcon class="size-4" />
        {{ $t('dialogs.attachInvoice.createTransaction') }}
      </Button>
    </div>
  </div>
</template>
