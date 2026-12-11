<template>
  <div
    data-transaction-row
    :data-divider="showDivider || undefined"
    :data-checkbox="showCheckbox"
    :class="[
      'group/row hover:bg-muted/50 relative grid w-full items-start gap-y-2 rounded-md px-2',
      compact ? 'py-1.5 [--row-icon:2rem]' : 'py-2 [--row-icon:2.25rem]',
      asButton && 'focus-visible:ring-ring cursor-pointer focus-visible:ring-2 focus-visible:outline-none',
    ]"
    :tabindex="asButton ? 0 : undefined"
    :aria-haspopup="asButton ? 'dialog' : undefined"
    @keydown.enter.self.prevent="asButton && transactionEmit()"
    @keydown.space.self.prevent="asButton && transactionEmit()"
    @click="asButton && transactionEmit()"
  >
    <!-- Selection owns a fixed-width track so its disappearance releases width gradually. -->
    <Transition name="row-checkbox" @before-leave="disableLeavingCheckbox">
      <label
        v-if="showCheckbox"
        class="col-start-1 row-start-1 -my-1 flex w-10 items-center justify-center self-stretch"
        @click.stop
      >
        <Checkbox v-if="isSelectable" v-model="checkedModel" :aria-label="$t('common.transactions.record.selectRow')" />
        <ResponsiveTooltip
          v-else-if="unselectableHint || unselectableReason"
          :delay-duration="100"
          :content="unselectableHint || $t(`common.transactions.record.unselectableReasons.${unselectableReason}`)"
          content-class-name="max-w-56"
        >
          <InfoIcon class="text-muted-foreground size-3.5 cursor-help" />
        </ResponsiveTooltip>
        <div v-else class="size-4" />
      </label>
    </Transition>

    <div class="col-start-2 row-start-1 mr-2 grid min-w-0 grid-cols-[var(--row-icon)_minmax(0,1fr)] items-start gap-2">
      <div class="bg-muted relative grid size-(--row-icon) place-items-center rounded-lg">
        <template v-if="!isTransferTransaction && !linkTarget && !isBalanceCorrection && category">
          <CategoryCircle :category="category" row-icon />
          <ResponsiveTooltip v-if="showAccount && accountFrom" :content="accountFrom.name" :delay-duration="100">
            <!-- Backing tracks the row's hover fill so the badge's cut-out never shows as a halo. -->
            <span
              class="absolute -right-1 -bottom-0.5 cursor-help rounded-sm bg-(--badge-backing) ring-2 ring-(--badge-backing) [--badge-backing:var(--card)] group-hover/row:[--badge-backing:color-mix(in_srgb,var(--muted)_50%,var(--card))]"
              role="img"
              :aria-label="accountFrom.name"
              data-testid="transaction-account-badge"
              @click="isTouch && $event.stopPropagation()"
            >
              <AccountLogo :account="accountFrom" solid class="size-3.5 rounded-sm ring-0" />
            </span>
          </ResponsiveTooltip>
        </template>
        <AccountLogo v-else-if="rowAccount" :account="rowAccount" class="size-full rounded-lg" />
        <ArrowRight v-else class="text-muted-foreground size-4" aria-hidden="true" />
      </div>

      <div class="w-full min-w-0 self-center text-left">
        <template v-if="isLoadingGroupedTransfer">
          <!-- Loading skeleton: known leg renders on its side (source left, dest
               right); the still-loading opposite leg is a placeholder. -->
          <div class="mb-1 flex items-center gap-1.5">
            <div v-if="ownLegIsIncome" class="h-4 w-20 animate-pulse rounded bg-white/10"></div>
            <template v-else>
              <span class="text-sm font-medium">
                {{ accountFrom?.name }}
              </span>
            </template>
            <ArrowRight :size="14" class="opacity-60" />
            <template v-if="ownLegIsIncome">
              <span class="text-sm font-medium">
                {{ accountFrom?.name }}
              </span>
            </template>
            <div v-else class="h-4 w-20 animate-pulse rounded bg-white/10"></div>
          </div>
        </template>
        <template v-else-if="shouldShowGroupedTransfer">
          <div class="flex min-w-0 items-center gap-1.5 text-sm">
            <span class="min-w-0 truncate">{{
              transferFromAccount?.name ?? $t('common.transactions.record.hiddenAccount')
            }}</span>
            <ArrowRight :size="14" class="shrink-0 opacity-60" />
            <AccountLogo v-if="transferToAccount" :account="transferToAccount" class="size-4 shrink-0" />
            <span class="min-w-0 truncate">{{
              transferToAccount?.name ?? $t('common.transactions.record.hiddenAccount')
            }}</span>
          </div>
        </template>
        <div v-else-if="isBalanceCorrection" class="flex min-w-0 items-center gap-2">
          <div class="min-w-0">
            <div class="truncate text-sm">{{ accountFrom?.name }}</div>
          </div>
        </div>
        <template v-else-if="linkTarget">
          <div :class="['flex items-center gap-1.5', compact && 'min-w-0']">
            <span class="line-clamp-1 text-sm">
              {{ accountFrom?.name }}
            </span>
            <ArrowRight :size="14" :class="['shrink-0 opacity-60', linkTarget.flowsToAccount && 'rotate-180']" />
            <BrandLogo
              v-if="linkTarget.logoSelection"
              v-bind="toLogoDisplayProps({ selection: linkTarget.logoSelection })"
              :name="linkTarget.name"
              class="size-4 shrink-0"
            />
            <component :is="linkTarget.icon" v-else :size="14" class="text-app-transfer-color shrink-0" />
            <div v-if="linkTarget.isLoading" class="h-4 w-16 animate-pulse rounded bg-white/10" />
            <template v-else>
              <span
                class="line-clamp-1 text-sm"
                :class="{ 'text-muted-foreground line-through': linkTarget.isDeleted }"
              >
                {{ linkTarget.name }}
              </span>
              <DeletedBadge v-if="linkTarget.isDeleted" />
            </template>
          </div>
        </template>
        <template v-else-if="isTransferTransaction">
          <div :class="['flex items-center gap-1.5 text-sm', compact && 'min-w-0']">
            <span class="line-clamp-1">{{ transferFromLabel }}</span>
            <ArrowRight :size="14" :class="['shrink-0 opacity-60', ownLegIsIncome && 'rotate-180']" />
            <AccountLogo v-if="accountTo" :account="accountTo" class="size-4 shrink-0" />
            <span class="line-clamp-1">{{ transferToLabel }}</span>
          </div>
        </template>
        <template v-else>
          <div class="flex min-w-0 items-center gap-1.5">
            <span class="min-w-0 truncate text-sm">
              {{ category ? category.name : t('common.ui.other') }}
            </span>
            <ResponsiveTooltip v-if="aiMatchReason" content-class-name="max-w-64" :delay-duration="100">
              <template #content>
                <p class="font-medium">{{ $t('common.transactions.record.matchedByAi') }}</p>
                <p class="text-muted-foreground">{{ aiMatchReason }}</p>
              </template>
              <SparklesIcon
                class="text-primary-text size-3.5 shrink-0 cursor-help"
                role="img"
                :aria-label="$t('common.transactions.record.matchedByAi')"
                @click="isTouch && $event.stopPropagation()"
              />
            </ResponsiveTooltip>
            <ResponsiveTooltip
              v-if="transaction.addedByRule"
              :content="$t('common.transactions.record.addedByRule')"
              content-class-name="max-w-56"
              :delay-duration="100"
            >
              <ZapIcon
                class="text-primary-text size-3.5 shrink-0 cursor-help"
                role="img"
                :aria-label="$t('common.transactions.record.addedByRule')"
                @click="isTouch && $event.stopPropagation()"
              />
            </ResponsiveTooltip>
            <ResponsiveTooltip
              v-if="addedByTooltip"
              :content="addedByTooltip"
              content-class-name="max-w-56"
              :delay-duration="100"
            >
              <UsersIcon class="text-muted-foreground size-3.5 shrink-0 cursor-help" :aria-label="addedByTooltip" />
            </ResponsiveTooltip>
            <PlannedIndicator v-if="!(hidePlannedMarker && transaction.isPlanned)" :transaction="transaction" />
            <SplitIndicator :transaction="transaction" />
            <PaymentIndicator :transaction="transaction" />
            <RefundIndicator v-if="!hideRefundMarker" :transaction="transaction" />
            <AttachmentIndicator :transaction="transaction" />
            <ResponsiveTooltip
              v-if="externalLinkHref && !compact"
              :content="$t('common.transactions.record.externalLinkTooltip')"
              content-class-name="max-w-56"
              :delay-duration="100"
            >
              <a
                :href="externalLinkHref"
                target="_blank"
                rel="noopener noreferrer"
                :aria-label="$t('common.transactions.record.externalLinkTooltip')"
                class="text-muted-foreground hover:text-foreground shrink-0"
                @click.stop
              >
                <ExternalLinkIcon class="size-3.5" />
              </a>
            </ResponsiveTooltip>
            <ResponsiveTooltip
              v-if="locationMapUrl && !compact"
              :content="$t('common.transactions.record.locationTooltip')"
              content-class-name="max-w-56"
              :delay-duration="100"
            >
              <a
                :href="locationMapUrl"
                target="_blank"
                rel="noopener noreferrer"
                :aria-label="$t('common.transactions.record.locationTooltip')"
                class="text-muted-foreground hover:text-foreground shrink-0"
                @click.stop
              >
                <MapPinIcon class="size-3.5" />
              </a>
            </ResponsiveTooltip>
          </div>
        </template>
        <div
          v-if="rowCaption || transaction.tags?.length"
          class="text-muted-foreground flex min-w-0 items-center gap-1.5 overflow-hidden text-xs"
        >
          <span v-if="rowCaption" class="min-w-0 truncate" :title="rowCaption">{{ rowCaption }}</span>
          <TagsIndicator
            v-if="transaction.tags?.length"
            :tags="transaction.tags"
            :variant="tagsVariant"
            :compact="compact"
            row-summary
          />
        </div>
      </div>
    </div>
    <div class="col-start-3 row-start-1 min-w-0 self-center">
      <div
        :class="[
          'text-amount truncate text-right tabular-nums',
          compact && 'text-sm',
          isCashMovement && (ownLegIsIncome ? 'text-app-income-color' : 'text-app-expense-color'),
        ]"
        :title="rowAmount"
      >
        {{ rowAmount }}
      </div>
      <time
        v-if="rowTimeLabel || rowDateLabel"
        :datetime="rowTimeLabel ? new Date(transaction.time).toISOString() : undefined"
        class="text-muted-foreground block text-right text-xs tabular-nums"
        :class="compact && 'flex flex-wrap items-baseline justify-end gap-x-1'"
      >
        <span v-if="rowDateLabel" class="block">{{ rowDateLabel }}</span>
        <Transition v-if="compact" name="lajur-info-reveal">
          <span v-if="rowTimeLabel" class="whitespace-nowrap">{{ rowTimeLabel }}</span>
        </Transition>
        <Transition v-else name="lajur-flow-row">
          <span v-if="rowTimeLabel" class="lajur-flow-row">
            <span>{{ rowTimeLabel }}</span>
          </span>
        </Transition>
      </time>
    </div>
  </div>
</template>

<script lang="ts" setup>
import AccountLogo from '@/components/common/account-logo.vue';
import BrandLogo from '@/components/common/brand-logo.vue';
import { toLogoDisplayProps } from '@/components/common/logo-selection';
import CategoryCircle from '@/components/common/category-circle.vue';
import DeletedBadge from '@/components/common/deleted-badge.vue';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import type { BulkUnselectableReason } from '@/composable/transaction-selection';
import type { TransactionModel } from '@bt/shared/types';
import { ArrowRight, ExternalLinkIcon, InfoIcon, MapPinIcon, SparklesIcon, UsersIcon, ZapIcon } from '@lucide/vue';
import { useMediaQuery } from '@vueuse/core';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import PlannedIndicator from './indicators/planned-indicator.vue';
import AttachmentIndicator from './indicators/attachment-indicator.vue';
import PaymentIndicator from './indicators/payment-indicator.vue';
import RefundIndicator from './indicators/refund-indicator.vue';
import SplitIndicator from './indicators/split-indicator.vue';
import TagsIndicator, { type TagsIndicatorVariant } from '@/components/common/tags-indicator.vue';

import { useTransactionRecordPresentation } from './use-transaction-record-presentation';

const { t } = useI18n();

// On touch the tooltip opens on tap, which would also open the transaction behind it.
const isTouch = useMediaQuery('(pointer: coarse)');

const props = withDefaults(
  defineProps<{
    tx: TransactionModel;
    asButton?: boolean;
    showCheckbox?: boolean;
    isSelected?: boolean;
    isSelectable?: boolean;
    /** Shown as an explainer tooltip in place of the checkbox when not selectable. */
    unselectableReason?: BulkUnselectableReason | null;
    /** Free-form text for the same tooltip; takes precedence over `unselectableReason`. */
    unselectableHint?: string;
    index?: number;
    /** Single-line row: the note renders inline, amount and date share one line. */
    compact?: boolean;
    showDivider?: boolean;
    /** Set where a parent already shows the date, e.g. a single-day group. */
    hideDate?: boolean;
    showTime?: boolean;
    showDateWithTime?: boolean;
    /** Set where planned rows already sit under their own collapsible header. */
    hidePlannedMarker?: boolean;
    hideRefundMarker?: boolean;
    tagsVariant?: TagsIndicatorVariant;
    /** Badges the category circle with the account logo, so it applies to category-circle rows only. */
    showAccount?: boolean;
    /** Marks a row smart tracking linked; the reason shows in its tooltip. */
    aiMatchReason?: string;
    /**
     * Opposite transfer leg known up front, e.g. a trashed leg the API no longer returns.
     * `undefined` fetches it; `null` means there is none.
     */
    oppositeTx?: TransactionModel | null;
  }>(),
  {
    asButton: true,
    showCheckbox: false,
    isSelected: false,
    isSelectable: true,
    unselectableReason: null,
    index: 0,
    compact: false,
  },
);

const emit = defineEmits<{
  'record-click': [[value: TransactionModel, oppositeTx: TransactionModel | undefined]];
  'selection-change': [{ value: boolean; id: string; index: number }];
}>();

const {
  transaction,
  oppositeTransferTransaction,
  isTransferTransaction,
  isLoadingGroupedTransfer,
  shouldShowGroupedTransfer,
  linkTarget,
  isBalanceCorrection,
  isCashMovement,
  category,
  accountFrom,
  accountTo,
  rowAccount,
  ownLegIsIncome,
  transferFromAccount,
  transferToAccount,
  transferFromLabel,
  transferToLabel,
  addedByTooltip,
  externalLinkHref,
  locationMapUrl,
  rowAmount,
  rowCaption,
  rowTimeLabel,
  rowDateLabel,
} = useTransactionRecordPresentation(props, t);

const transactionEmit = () => {
  emit('record-click', [transaction.value, oppositeTransferTransaction.value ?? undefined]);
};

// Computed with get/set for v-model binding
const disableLeavingCheckbox = (element: Element) => {
  if (element instanceof HTMLElement) element.inert = true;
};

const checkedModel = computed({
  get: () => props.isSelected,
  set: (value: boolean | 'indeterminate') => {
    if (!props.isSelectable) return;
    emit('selection-change', {
      value: value === true,
      id: transaction.value.id,
      index: props.index,
    });
  },
});
</script>

<style scoped>
[data-transaction-row] {
  --checkbox-track: 0rem;
  grid-template-columns: var(--checkbox-track) minmax(0, 1fr) fit-content(46%);
  transition:
    grid-template-columns var(--kasana-motion-normal) var(--kasana-motion-ease),
    background-color var(--kasana-motion-fast);
}
[data-transaction-row][data-checkbox='true'] {
  --checkbox-track: 2.5rem;
}
.row-checkbox-enter-active,
.row-checkbox-leave-active {
  transition: opacity var(--kasana-motion-normal) var(--kasana-motion-ease);
}
.row-checkbox-enter-from,
.row-checkbox-leave-to {
  opacity: 0;
}
.row-checkbox-leave-active {
  pointer-events: none;
}
@media (prefers-reduced-motion: reduce) {
  [data-transaction-row],
  .row-checkbox-enter-active,
  .row-checkbox-leave-active {
    transition: none;
  }
}
[data-transaction-row]:is([data-divider], :has(+ [data-transaction-row]))::after {
  position: absolute;
  inset-inline: calc(var(--row-icon) + 1rem + var(--checkbox-track)) 0.5rem;
  transition: inset-inline-start var(--kasana-motion-normal) var(--kasana-motion-ease);
  inset-block-end: 0;
  height: 1px;
  pointer-events: none;
  background-color: color-mix(in srgb, var(--border) 90%, transparent);
  content: '';
}
@media (prefers-reduced-motion: reduce) {
  [data-transaction-row]::after {
    transition: none !important;
  }
}
</style>
