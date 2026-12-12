<script setup lang="ts">
import { Card } from '@/components/lib/ui/card';
import { SCROLL_AREA_IDS } from '@/components/lib/ui/scroll-area/types';
import type { TransactionTimeRange } from '@/components/transactions-list/time-sections';
import TransactionsList from '@/components/transactions-list/transactions-list.vue';
import type { MatchingTransactions } from '@/composable/use-bulk-transaction-actions';
import type { TransactionModel, TransactionTimeGrouping } from '@bt/shared/types';
import type { VNodeRef } from 'vue';

type ScrollableList = Pick<InstanceType<typeof TransactionsList>, 'scrollToIndex'>;

const props = defineProps<{
  isFetched: boolean;
  timeGrouping: TransactionTimeGrouping;
  showTime: boolean;
  showCheckboxes: boolean;
  timeAscending: boolean;
  timeGroupRange?: TransactionTimeRange;
  contentFiltersActive: boolean;
  transactions: TransactionModel[];
  hasNextPage: boolean;
  isFetchingNextPage: boolean;
  selectionScopeKey: string;
  matching?: MatchingTransactions;
  registerList: (list: ScrollableList | null) => void;
}>();
const emit = defineEmits<{ fetchNextPage: [] }>();
const bindList: VNodeRef = (instance) => props.registerList(instance as ScrollableList | null);
</script>

<template>
  <Card class="min-h-0 flex-1 overflow-hidden" style="view-transition-name: lajur-transactions-content">
    <TransactionsList
      v-if="isFetched"
      :ref="bindList"
      pin-bulk-toolbar
      enable-bulk-edit
      animate-changes
      :time-grouping="timeGrouping"
      :show-time="showTime"
      :show-checkboxes="showCheckboxes"
      :time-ascending="timeAscending"
      :time-group-range="timeGroupRange"
      :content-filters-active="contentFiltersActive"
      :transactions="transactions"
      :has-next-page="hasNextPage"
      :is-fetching-next-page="isFetchingNextPage"
      :scroll-area-id="SCROLL_AREA_IDS.transactionsPage"
      :selection-scope-key="selectionScopeKey"
      :matching="matching"
      @fetch-next-page="emit('fetchNextPage')"
    />
  </Card>
</template>
