<script setup lang="ts">
import { type SubscriptionDetail, unlinkTransactionsFromSubscription } from '@/api/subscriptions';
import { VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import Button from '@/components/lib/ui/button/Button.vue';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { useNotificationCenter } from '@/components/notification-center';
import { useInvalidateSubscriptionQueries } from '@/composable/data-queries/subscriptions';
import { useFormatCurrency } from '@/composable/formatters';
import { SUBSCRIPTION_MATCH_SOURCE, TRANSACTION_TYPES } from '@bt/shared/types';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import { format } from 'date-fns';
import { LinkIcon, SearchIcon, SettingsIcon, UnlinkIcon } from '@lucide/vue';
import { computed, onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRoute } from 'vue-router';

import { buildLinkedPaymentsSummary } from '../linked-payments-summary';
import { makeLinkedPaymentsNativeDisplay } from './linked-payments-native-display';
import LinkedPaymentsOverview from './linked-payments-overview.vue';

type LinkedTransaction = NonNullable<SubscriptionDetail['transactions']>[number];

const props = defineProps<{ subscription: SubscriptionDetail }>();

const route = useRoute();
const rootRef = ref<HTMLElement>();
const listRef = ref<HTMLElement>();
onMounted(() => {
  if (route.hash === '#linked-transactions') (listRef.value ?? rootRef.value)?.scrollIntoView({ behavior: 'smooth' });
});

const emit = defineEmits<{
  'suggest-matches': [];
  'open-automation': [];
}>();

const { t } = useI18n();
const queryClient = useQueryClient();
const invalidateSubscriptionQueries = useInvalidateSubscriptionQueries();
const { addSuccessNotification, addErrorNotification } = useNotificationCenter();
const { formatAmountByCurrencyCode } = useFormatCurrency();

const summary = computed(() =>
  buildLinkedPaymentsSummary({
    transactions: props.subscription.transactions ?? [],
    frequency: props.subscription.frequency,
  }),
);

const hasMatchingRules = computed(() => (props.subscription.matchingRules?.rules?.length ?? 0) > 0);

const { mutate: unlinkTransaction, isPending: isUnlinking } = useMutation({
  mutationFn: unlinkTransactionsFromSubscription,
  onSuccess: () => {
    invalidateSubscriptionQueries();
    queryClient.invalidateQueries({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
    addSuccessNotification(t('planned.subscriptions.unlinkSuccess'));
  },
  onError: () => addErrorNotification(t('planned.subscriptions.unlinkError')),
});

const pendingUnlinkTx = ref<LinkedTransaction | null>(null);
const isUnlinkConfirmOpen = ref(false);

const requestUnlink = ({ tx }: { tx: LinkedTransaction }) => {
  pendingUnlinkTx.value = tx;
  isUnlinkConfirmOpen.value = true;
};

const confirmUnlink = () => {
  if (pendingUnlinkTx.value) {
    unlinkTransaction({ id: props.subscription.id, transactionIds: [pendingUnlinkTx.value.id] });
  }
  isUnlinkConfirmOpen.value = false;
};

const pendingUnlinkLabel = computed(() => {
  const tx = pendingUnlinkTx.value;
  if (!tx) return '';
  return `${format(new Date(tx.time), 'd MMM yyyy')} · ${formatRowAmount({ tx })}`;
});

const { formatNativeLines, formatNativeList } = makeLinkedPaymentsNativeDisplay(formatAmountByCurrencyCode);

interface YearTotalDisplay {
  text: string;
  converted: boolean;
  breakdownLines: string[];
}

const yearGroupRows = computed(() =>
  summary.value.yearGroups.map((group) => {
    const { refCurrencyCode } = summary.value.stats;
    const ratesMissing = group.refTotal === 0 && group.totalsByCurrency.some(({ total }) => total !== 0);
    const total: YearTotalDisplay =
      ratesMissing || !refCurrencyCode
        ? { text: formatNativeList({ totals: group.totalsByCurrency }), converted: false, breakdownLines: [] }
        : {
            text: formatAmountByCurrencyCode(group.refTotal, refCurrencyCode),
            converted: group.isConverted,
            breakdownLines: group.isConverted ? formatNativeLines({ totals: group.totalsByCurrency }) : [],
          };
    return { group, total };
  }),
);

/** Expenses read with a leading minus, matching how transaction rows render amounts. */
const formatRowAmount = ({ tx }: { tx: LinkedTransaction }): string =>
  formatAmountByCurrencyCode(
    tx.transactionType === TRANSACTION_TYPES.expense ? -tx.amount : tx.amount,
    tx.currencyCode,
  );

const MATCH_SOURCE_DOT_CLASSES: Record<string, string> = {
  [SUBSCRIPTION_MATCH_SOURCE.rule]: 'bg-success-text',
  [SUBSCRIPTION_MATCH_SOURCE.ai]: 'bg-primary',
  [SUBSCRIPTION_MATCH_SOURCE.manual]: 'border-muted-foreground border-[1.5px]',
};

const getMatchSourceDotClass = ({ source }: { source: string }): string =>
  MATCH_SOURCE_DOT_CLASSES[source] ?? MATCH_SOURCE_DOT_CLASSES[SUBSCRIPTION_MATCH_SOURCE.manual]!;
</script>

<template>
  <div id="linked-transactions" ref="rootRef" class="@container/linked scroll-mt-14">
    <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
      <h2 class="text-lg font-semibold">
        {{ $t('planned.subscriptions.linkedTransactionsTitle') }}
        <span v-if="summary.payments.length" class="text-muted-foreground ml-1 text-sm font-normal">
          {{ summary.payments.length }}
        </span>
      </h2>
      <DesktopOnlyTooltip :content="$t('planned.subscriptions.suggestMatches')">
        <Button
          variant="outline"
          size="sm"
          :aria-label="$t('planned.subscriptions.suggestMatches')"
          @click="emit('suggest-matches')"
        >
          <SearchIcon class="size-4" />
          <span class="hidden @lg/linked:inline">{{ $t('planned.subscriptions.suggestMatches') }}</span>
        </Button>
      </DesktopOnlyTooltip>
    </div>

    <template v-if="summary.payments.length">
      <LinkedPaymentsOverview :summary="summary" :format-amount-by-currency-code="formatAmountByCurrencyCode" />

      <div ref="listRef" class="border-border bg-card scroll-mt-14 overflow-hidden rounded-lg border">
        <div v-for="{ group, total } in yearGroupRows" :key="group.year" class="border-border border-b last:border-b-0">
          <div class="bg-background/50 flex items-center justify-between gap-3 px-2.5 py-1.5 @lg/linked:px-3.5">
            <span class="text-muted-foreground text-[11px] font-semibold tracking-wider uppercase">
              {{ group.year }} ·
              {{ $t('planned.subscriptions.linked.yearPayments', { count: group.payments.length }) }}
            </span>
            <ResponsiveTooltip v-if="total.converted" :delay-duration="100">
              <span class="text-muted-foreground shrink-0 cursor-default font-mono text-[11px] tabular-nums">
                ≈ {{ total.text }}
              </span>
              <template #content>
                <p class="text-muted-foreground mb-1 text-xs">
                  {{ $t('planned.subscriptions.linked.convertedTooltip') }}
                </p>
                <p v-for="line in total.breakdownLines" :key="line" class="tabular-nums">{{ line }}</p>
              </template>
            </ResponsiveTooltip>
            <span v-else class="text-muted-foreground shrink-0 font-mono text-[11px] tabular-nums">
              {{ total.text }}
            </span>
          </div>

          <div
            v-for="tx in group.payments"
            :key="tx.id"
            class="group/row border-border/50 hover:bg-muted/30 flex items-center gap-2.5 border-t px-2.5 py-2 @lg/linked:gap-3 @lg/linked:px-3.5"
          >
            <span class="text-muted-foreground w-12 shrink-0 font-mono text-[11px] tabular-nums @lg/linked:text-xs">
              {{ format(new Date(tx.time), 'd MMM') }}
            </span>
            <span
              class="size-2 shrink-0 rounded-full"
              :class="getMatchSourceDotClass({ source: tx.SubscriptionTransactions.matchSource })"
            />
            <span class="flex-1 truncate text-[13px] @lg/linked:text-sm">{{ tx.note }}</span>
            <span
              class="text-amount shrink-0 text-xs @lg/linked:text-sm"
              :class="
                tx.transactionType === TRANSACTION_TYPES.expense ? 'text-app-expense-color' : 'text-app-income-color'
              "
            >
              {{ formatRowAmount({ tx }) }}
            </span>
            <DesktopOnlyTooltip :content="$t('planned.subscriptions.unlinkTransaction')">
              <Button
                variant="ghost"
                size="icon-sm"
                class="shrink-0 opacity-45 transition-opacity group-hover/row:opacity-100 [@media(hover:hover)]:opacity-0"
                :disabled="isUnlinking"
                :aria-label="$t('planned.subscriptions.unlinkTransaction')"
                @click="requestUnlink({ tx })"
              >
                <UnlinkIcon class="size-3.5" />
              </Button>
            </DesktopOnlyTooltip>
          </div>
        </div>
      </div>

      <ResponsiveAlertDialog
        v-model:open="isUnlinkConfirmOpen"
        :confirm-label="$t('planned.subscriptions.unlinkConfirmAction')"
        confirm-variant="destructive"
        @confirm="confirmUnlink"
      >
        <template #title>{{ $t('planned.subscriptions.unlinkConfirmTitle') }}</template>
        <template #description>
          {{ $t('planned.subscriptions.unlinkConfirmDescription', { payment: pendingUnlinkLabel }) }}
        </template>
      </ResponsiveAlertDialog>

      <div class="text-muted-foreground mt-2.5 flex flex-wrap gap-x-4 gap-y-1.5 px-1 text-[11px]">
        <span class="inline-flex items-center gap-1.5">
          <span class="bg-success-text size-2 rounded-full" />
          {{ $t('planned.subscriptions.linked.legendRule') }}
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="bg-primary size-2 rounded-full" />
          {{ $t('planned.subscriptions.linked.legendAi') }}
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="border-muted-foreground size-2 rounded-full border-[1.5px]" />
          {{ $t('planned.subscriptions.linked.legendManual') }}
        </span>
      </div>
    </template>

    <div v-else class="border-border rounded-lg border p-8 text-center">
      <LinkIcon class="text-muted-foreground mx-auto mb-2 size-8 opacity-50" />
      <p class="text-muted-foreground text-sm">{{ $t('planned.subscriptions.noLinkedTransactions') }}</p>
      <Button
        v-if="!hasMatchingRules"
        type="button"
        variant="outline"
        size="sm"
        class="mt-3"
        @click="emit('open-automation')"
      >
        <SettingsIcon class="size-4" />
        {{ $t('planned.subscriptions.addMatchingRules') }}
      </Button>
    </div>
  </div>
</template>
