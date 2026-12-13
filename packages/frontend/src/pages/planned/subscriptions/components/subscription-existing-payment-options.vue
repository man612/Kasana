<script setup lang="ts">
import type { LinkedPaymentCandidate } from '@/api/subscriptions';
import { Label } from '@/components/lib/ui/label';
import { RadioGroup, RadioGroupItem } from '@/components/lib/ui/radio-group';
import { useDateLocale } from '@/composable/use-date-locale';
import { cn } from '@/lib/utils';

const props = defineProps<{
  candidates: readonly LinkedPaymentCandidate[];
  subscriptionName?: string;
  resolveAccountLabel: (params: { accountId: LinkedPaymentCandidate['accountId'] }) => string | null;
  formatAmount: (amount: number, currencyCode: string) => string;
}>();
const selectedLinkedPaymentId = defineModel<string | null>({ required: true });
const { format } = useDateLocale();

function candidateTitle({ candidate }: { candidate: LinkedPaymentCandidate }): string {
  return candidate.payeeName || candidate.note || props.subscriptionName || '';
}
</script>

<template>
  <RadioGroup
    v-model="selectedLinkedPaymentId"
    :aria-label="$t('dialogs.subscriptionMarkPaid.useExistingTitle')"
    class="grid gap-2"
  >
    <Label
      v-for="candidate in candidates"
      :key="candidate.id"
      :class="
        cn(
          'border-input hover:bg-accent flex cursor-pointer items-center gap-3 rounded-md border p-3 text-sm transition-colors',
          selectedLinkedPaymentId === candidate.id && 'border-primary bg-primary/5',
        )
      "
    >
      <RadioGroupItem :value="candidate.id" />
      <div class="flex min-w-0 flex-1 flex-col gap-0.5">
        <span class="truncate font-medium">{{ candidateTitle({ candidate }) }}</span>
        <span class="text-muted-foreground text-xs">
          {{ format(candidate.time, 'PP') }}
          <template v-if="resolveAccountLabel({ accountId: candidate.accountId })">
            · {{ resolveAccountLabel({ accountId: candidate.accountId }) }}
          </template>
        </span>
      </div>
      <span class="font-medium whitespace-nowrap">
        {{ formatAmount(candidate.amount, candidate.currencyCode) }}
      </span>
    </Label>
  </RadioGroup>
</template>
