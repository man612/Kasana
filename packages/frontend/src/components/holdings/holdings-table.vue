<script setup lang="ts">
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import { isBeiStock } from '@/common/utils/investment-units';
import InvestmentTransactionForm from '@/components/forms/investment-transaction-form.vue';
import { Button } from '@/components/lib/ui/button';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { useFormatCurrency } from '@/composable/formatters';
import { toLocalNumber } from '@/js/helpers/formatters';
import { useDateLocale } from '@/composable/use-date-locale';
import { useCurrenciesStore } from '@/stores/currencies';
import type { HoldingModel } from '@bt/shared/types/investments';
import {
  AlertCircleIcon,
  ArchiveIcon,
  ChevronDownIcon,
  ChevronRightIcon,
  PackageOpenIcon,
  PlusIcon,
  SearchXIcon,
} from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { ref, useId, useTemplateRef } from 'vue';

import HoldingPositionRow from './holding-position-row.vue';
import HoldingSortHeader from './holding-sort-header.vue';
import { useHoldingRowExpansion } from './composables/use-holding-row-expansion';
import { useHoldingTableActions } from './composables/use-holding-table-actions';
import { useHoldingTableRows } from './composables/use-holding-table-rows';
import type { HoldingSortKey } from './utils/holding-display';

const props = defineProps<{
  holdings: HoldingModel[];
  loading?: boolean;
  error?: boolean;
  portfolioId: string;
  // When the user is filtering via search, closed positions are shown inline
  // alongside active ones (no collapsible section).
  isFiltering?: boolean;
  // Set of securityIds the user added during the current session. These rows
  // sort to the very top so the user can keep adding transactions on a fresh
  // holding without scrolling through the rest of the portfolio.
  justAddedIds?: ReadonlySet<string>;
}>();
const emit = defineEmits<{ (e: 'addSymbol'): void; (e: 'importTransactions'): void; (e: 'clearFilter'): void }>();

const { formatAmountByCurrencyCode } = useFormatCurrency();
const { format: formatDate } = useDateLocale();
const { currencies } = storeToRefs(useCurrenciesStore());
const formatCurrency = (amount: number, currencyCode: string) => {
  const userCurrency = currencies.value.find((c) => c.currency?.code === currencyCode.toUpperCase());
  if (!userCurrency) {
    return toLocalNumber(amount, { maximumFractionDigits: 2 });
  }
  return formatAmountByCurrencyCode(amount, userCurrency.currencyCode);
};

const { sortKey, sortDir, toggleSort, closedExpanded, displayRows } = useHoldingTableRows({ props });
// The selected direction describes the existing sort within each group (or the filtered list).
const sortDirectionFor = (key: HoldingSortKey) => (sortKey.value === key ? sortDir.value : undefined);

const { isExpanded, toggleExpand, collapseIfMatches } = useHoldingRowExpansion();

const {
  isTransactionModalOpen,
  transactionIntent,
  transactionDialogKey,
  openTransactionModal,
  deleteHoldingMutation,
  deleteConfirmOpen,
  holdingPendingDelete,
  openDeleteConfirm,
  deleteIntent,
  deleteDialogKey,
} = useHoldingTableActions({ props, collapseIfMatches });

const cellStyles = 'py-0.5';
const theadCellStyles = 'py-2';
const theadBgStyles = 'bg-muted';
// Single-line header labels: the cap keeps long (localized) labels from
// wrapping or blowing up column widths; overflow turns into an ellipsis.
const theadLabelStyles = 'block max-w-32 truncate';
const formId = useId();
const visitedHoldings = ref(new Set<string>());
const toggleHoldingPanel = (securityId: string) => {
  visitedHoldings.value.add(securityId);
  toggleExpand(securityId);
};
const holdingPanelId = (securityId: string) => `${formId}-holding-${securityId}`;
const actionForm = useTemplateRef<InstanceType<typeof InvestmentTransactionForm>>('action-form');
</script>

<template>
  <div>
    <!-- Loading State with Skeleton -->
    <div v-if="loading" class="py-8">
      <div class="space-y-1">
        <div class="flex items-center gap-4 border-b pb-2">
          <div class="h-4 w-8"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-32 animate-pulse rounded"></div>
          <div class="bg-muted ml-auto h-4 w-16 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-16 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-8 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-8 w-20 animate-pulse rounded"></div>
        </div>
        <div v-for="i in 5" :key="i" class="flex items-center gap-4 py-3">
          <div class="bg-muted h-8 w-8 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-32 animate-pulse rounded"></div>
          <div class="bg-muted ml-auto h-4 w-16 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-16 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
          <div class="flex h-10 flex-col justify-center gap-1">
            <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
            <div class="bg-muted h-3 w-16 animate-pulse rounded"></div>
          </div>
          <div class="flex h-10 flex-col justify-center gap-1">
            <div class="bg-muted h-4 w-20 animate-pulse rounded"></div>
            <div class="bg-muted h-3 w-16 animate-pulse rounded"></div>
          </div>
        </div>
      </div>
    </div>

    <!-- Error State -->
    <div v-else-if="error" class="py-12 text-center">
      <div class="bg-destructive/10 mx-auto mb-3 flex size-12 items-center justify-center rounded-full">
        <AlertCircleIcon class="text-destructive-text size-6" />
      </div>
      <p class="text-destructive-text mb-2 font-medium">{{ $t('portfolioDetail.holdingsTable.loadError') }}</p>
      <p class="text-muted-foreground text-sm">{{ $t('portfolioDetail.holdingsTable.tryAgainLater') }}</p>
    </div>

    <!-- No Search Matches State: holdings exist, the filter just excluded all of them -->
    <div v-else-if="isFiltering && (!holdings || holdings.length === 0)" class="py-12 text-center">
      <div class="bg-muted mx-auto mb-4 flex size-12 items-center justify-center rounded-full">
        <SearchXIcon class="text-muted-foreground size-6" />
      </div>
      <p class="text-foreground mb-2 font-medium">{{ $t('portfolioDetail.holdingsTable.noFilterResults') }}</p>
      <p class="text-muted-foreground mb-4 text-sm">
        {{ $t('portfolioDetail.holdingsTable.noFilterResultsDescription') }}
      </p>
      <Button variant="outline" @click="emit('clearFilter')">
        {{ $t('portfolioDetail.holdingsTable.clearFilterButton') }}
      </Button>
    </div>

    <!-- Empty State -->
    <div v-else-if="!holdings || holdings.length === 0" class="py-12 text-center">
      <div class="bg-muted mx-auto mb-4 flex size-12 items-center justify-center rounded-full">
        <PackageOpenIcon class="text-muted-foreground size-6" />
      </div>
      <p class="text-foreground mb-2 font-medium">{{ $t('portfolioDetail.holdingsTable.empty') }}</p>
      <p class="text-muted-foreground mb-4 text-sm">{{ $t('portfolioDetail.holdingsTable.emptyDescription') }}</p>
      <div class="flex flex-wrap items-center justify-center gap-2">
        <Button variant="outline" @click="emit('addSymbol')">
          <PlusIcon class="mr-2 size-4" />
          {{ $t('portfolioDetail.holdingsTable.addFirstHolding') }}
        </Button>
        <Button variant="ghost" @click="emit('importTransactions')">
          {{ $t('portfolioDetail.holdingsTable.importTransactions') }}
        </Button>
      </div>
    </div>

    <!-- Holdings Table -->
    <!-- @container: the expanded transactions section sizes itself to 100cqw. -->
    <ScrollArea
      v-else
      data-no-nav-swipe
      class="@container"
      viewport-class="overscroll-x-none"
      with-horizontal-scrollbar
    >
      <!-- pb-2.5 keeps the overlay horizontal scrollbar off the last row. -->
      <div class="pb-2.5">
        <table class="w-full min-w-0 @3xl:min-w-235">
          <thead class="text-muted-foreground sr-only @3xl:not-sr-only">
            <tr class="text-xs font-medium tracking-wider uppercase">
              <!-- Chevron + symbol share one sticky cell: separate cells leave a
                   seam where scrolled columns peek through between them. -->
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'sticky left-0 z-1 pr-3 pl-13 text-left']"
                :label="$t('portfolioDetail.holdingsTable.headers.symbol')"
                :direction="sortDirectionFor('symbol')"
                align="left"
                @sort="toggleSort('symbol')"
              />
              <th scope="col" :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-left @3xl:table-cell']">
                <span :class="theadLabelStyles">{{ $t('portfolioDetail.holdingsTable.headers.name') }}</span>
              </th>
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-right @3xl:table-cell']"
                :label="$t('portfolioDetail.holdingsTable.headers.shares')"
                :direction="sortDirectionFor('quantity')"
                @sort="toggleSort('quantity')"
              />
              <th scope="col" :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-right @3xl:table-cell']">
                <span :class="theadLabelStyles">{{ $t('portfolioDetail.holdingsTable.headers.price') }}</span>
              </th>
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-right @3xl:table-cell']"
                :label="$t('portfolioDetail.holdingsTable.headers.avgCostPerShare')"
                :direction="sortDirectionFor('avgCost')"
                @sort="toggleSort('avgCost')"
              />
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-right @3xl:table-cell']"
                :label="$t('portfolioDetail.holdingsTable.headers.totalCost')"
                :direction="sortDirectionFor('totalCost')"
                @sort="toggleSort('totalCost')"
              />
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'px-3 text-right']"
                :label="$t('portfolioDetail.holdingsTable.headers.marketValue')"
                :direction="sortDirectionFor('value')"
                @sort="toggleSort('value')"
              />
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-right @3xl:table-cell']"
                :label="$t('portfolioDetail.holdingsTable.headers.unrealizedGain')"
                :direction="sortDirectionFor('unrealizedGain')"
                @sort="toggleSort('unrealizedGain')"
              />
              <HoldingSortHeader
                :class="[theadCellStyles, theadBgStyles, 'hidden px-3 text-right @3xl:table-cell']"
                :label="$t('portfolioDetail.holdingsTable.headers.realizedGain')"
                :direction="sortDirectionFor('realizedGain')"
                @sort="toggleSort('realizedGain')"
              />
              <th scope="col" :class="[theadCellStyles, theadBgStyles, 'w-10 text-right']"></th>
            </tr>
          </thead>
          <tbody class="divide-border divide-y">
            <template
              v-for="row in displayRows"
              :key="row.kind === 'closedToggle' ? 'closed-positions-toggle' : row.holding.securityId"
            >
              <!-- Inline collapsible "Closed positions" section header -->
              <tr
                v-if="row.kind === 'closedToggle'"
                class="bg-muted/40 hover:bg-muted/70 cursor-pointer text-sm transition-colors"
                @click="closedExpanded = !closedExpanded"
              >
                <td :class="[cellStyles, 'py-1']">
                  <Button variant="ghost" size="icon" class="size-8" @click.stop="closedExpanded = !closedExpanded">
                    <ChevronDownIcon v-if="closedExpanded" class="size-4" />
                    <ChevronRightIcon v-else class="size-4" />
                  </Button>
                </td>
                <td colspan="9" :class="[cellStyles, 'px-3']">
                  <div class="text-muted-foreground flex items-center gap-2 font-medium">
                    <ArchiveIcon class="size-4" />
                    {{ $t('portfolioDetail.holdingsTable.closedPositions', { count: row.count }) }}
                  </div>
                </td>
              </tr>
              <HoldingPositionRow
                v-else
                :holding="row.holding"
                :portfolio-id="portfolioId"
                :expanded="isExpanded(row.holding.securityId)"
                :visited="visitedHoldings.has(row.holding.securityId)"
                :panel-id="holdingPanelId(row.holding.securityId)"
                :delete-confirm-open="deleteConfirmOpen"
                :format-currency="formatCurrency"
                :format-date="formatDate"
                @toggle-panel="toggleHoldingPanel(row.holding.securityId)"
                @request-delete="openDeleteConfirm(row.holding)"
                @add-transaction="openTransactionModal(row.holding)"
              />
            </template>
          </tbody>
        </table>
      </div>
    </ScrollArea>

    <ResponsiveDialog
      :key="transactionDialogKey"
      :open="isTransactionModalOpen"
      v-on="{ 'update:open': transactionIntent?.setOpen }"
      custom-close
      centered-title
      fit-keyboard
      dialog-content-class="sm:max-w-2xl"
    >
      <template #title>{{ $t('portfolioDetail.holdingsTable.addTransactionDialog.title') }}</template>
      <InvestmentTransactionForm
        v-if="transactionIntent"
        ref="action-form"
        :form-id="`${formId}-${transactionDialogKey}`"
        :portfolio-id="transactionIntent.portfolioId"
        :securities="
          holdings
            .filter((hh) => hh.portfolioId === transactionIntent?.portfolioId)
            .map((hh) => ({
              value: String(hh.securityId),
              label: hh.security?.name
                ? `${hh.security.name} (${hh.security.symbol})`
                : (hh.security?.symbol ?? 'Unknown'),
              currencyCode: hh.currencyCode,
              isBeiStock: isBeiStock(hh.security ?? undefined),
            }))
        "
        :security-id="transactionIntent.securityId"
        v-on="{ success: transactionIntent.close, cancel: transactionIntent.close }"
      />
      <template #footer>
        <UiButton
          type="button"
          variant="secondary"
          :disabled="actionForm?.isSubmitting"
          v-on="{ click: transactionIntent?.close }"
        >
          {{ $t('forms.investmentTransaction.cancelButton') }}
        </UiButton>
        <UiButton
          type="submit"
          :form="`${formId}-${transactionDialogKey}`"
          :disabled="actionForm?.isSubmitDisabled ?? true"
        >
          {{
            actionForm?.isSubmitting
              ? $t('forms.investmentTransaction.submitButtonLoading')
              : $t('forms.investmentTransaction.submitButton')
          }}
        </UiButton>
      </template>
    </ResponsiveDialog>

    <ResponsiveAlertDialog
      :key="deleteDialogKey"
      :open="deleteConfirmOpen"
      v-on="{ 'update:open': deleteIntent?.setOpen, confirm: deleteIntent?.confirm }"
      :confirm-label="$t('portfolioDetail.holdingsTable.deleteHolding.confirmLabel')"
      confirm-variant="destructive"
      :confirm-loading="deleteHoldingMutation.isPending.value"
    >
      <template #title>{{ $t('portfolioDetail.holdingsTable.deleteHolding.title') }}</template>
      <template #description>
        <i18n-t keypath="portfolioDetail.holdingsTable.deleteHolding.description" tag="span">
          <template #symbol>
            <strong>{{ holdingPendingDelete?.security?.symbol ?? '' }}</strong>
          </template>
        </i18n-t>
      </template>
    </ResponsiveAlertDialog>
  </div>
</template>
