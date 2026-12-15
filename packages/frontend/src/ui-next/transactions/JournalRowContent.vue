<script setup lang="ts">
import AccountLogo from '@/components/common/account-logo.vue';
import CategoryCircle from '@/components/common/category-circle.vue';
import DeletedBadge from '@/components/common/deleted-badge.vue';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import PlannedIndicator from '@/components/transactions-list/indicators/planned-indicator.vue';
import AttachmentIndicator from '@/components/transactions-list/indicators/attachment-indicator.vue';
import PaymentIndicator from '@/components/transactions-list/indicators/payment-indicator.vue';
import RefundIndicator from '@/components/transactions-list/indicators/refund-indicator.vue';
import SplitIndicator from '@/components/transactions-list/indicators/split-indicator.vue';
import TagsIndicator from '@/components/common/tags-indicator.vue';
import { ArrowRight, ExternalLinkIcon, InfoIcon, MapPinIcon, SparklesIcon, UsersIcon, ZapIcon } from '@lucide/vue';

import {useTransactionRowPresentation, type TransactionRowProps, type TransactionRowEvents} from '@/components/transactions-list/use-transaction-row-presentation';
const props=withDefaults(defineProps<TransactionRowProps>(),{
    asButton: true,
    showCheckbox: false,
    isSelected: false,
    isSelectable: true,
    unselectableReason: null,
    index: 0,
    compact: false,
  });
const emit=defineEmits<TransactionRowEvents>();
const {t,transaction,isTransferTransaction,linkTarget,shouldShowGroupedTransfer,isCashMovement,isLoadingGroupedTransfer,category,externalLinkHref,locationMapUrl,accountFrom,addedByTooltip,ownLegIsIncome,transferFromAccount,transferToAccount,isBalanceCorrection,transferFromLabel,transferToLabel,rowAccount,rowTimeLabel,rowDateLabel,transactionEmit,checkedModel,rowAmount,rowCaption}=useTransactionRowPresentation(props,emit,true);

import {computed} from 'vue';
const title=computed(()=>{
 if(shouldShowGroupedTransfer.value)return (transferFromAccount.value?.name??t('common.transactions.record.hiddenAccount'))+' → '+(transferToAccount.value?.name??t('common.transactions.record.hiddenAccount'));
 if(isLoadingGroupedTransfer.value)return (accountFrom.value?.name??t('common.transactions.record.hiddenAccount'))+' …';
 if(linkTarget.value)return (accountFrom.value?.name??t('common.transactions.record.hiddenAccount'))+(linkTarget.value.flowsToAccount?' ← ':' → ')+(linkTarget.value.isLoading?'…':linkTarget.value.name);
 if(isTransferTransaction.value)return transferFromLabel.value+' → '+transferToLabel.value;
 if(isBalanceCorrection.value)return accountFrom.value?.name??t('common.ui.other');
 return transaction.value.payeeNameSnapshot||transaction.value.note||category.value?.name||t('common.ui.other');
});
const subtitle=computed(()=>{
 if(isTransferTransaction.value||linkTarget.value||isBalanceCorrection.value)return rowCaption.value||'';
 const parts=[transaction.value.payeeNameSnapshot||transaction.value.note?category.value?.name:undefined,(props.compact && props.showAccount===false)?undefined:accountFrom.value?.name].filter(Boolean);
 return [...new Set(parts)].join(' · ');
});
const dateLabel=computed(()=>[rowDateLabel.value,rowTimeLabel.value].filter(Boolean).join(' · '));
</script>
<template>
 <article class="clean-record" data-clean-journal-row :data-selected="isSelected" :data-divider="showDivider">
  <div v-if="showCheckbox" class="clean-select">
   <Checkbox v-if="isSelectable" v-model="checkedModel" :aria-label="$t('common.transactions.record.selectRow')"/>
   <ResponsiveTooltip v-else-if="unselectableHint||unselectableReason" :content="unselectableHint||$t('common.transactions.record.unselectableReasons.'+unselectableReason)"><InfoIcon :size="16"/></ResponsiveTooltip>
  </div>
  <component :is="asButton?'button':'div'" :type="asButton?'button':undefined" class="clean-record-main" :aria-haspopup="asButton?'dialog':undefined" @click="asButton&&transactionEmit()">
   <span class="clean-glyph">
    <CategoryCircle v-if="category&&!isTransferTransaction&&!linkTarget&&!isBalanceCorrection" :category="category" row-icon/>
    <AccountLogo v-else-if="rowAccount" :account="rowAccount" class="size-full rounded-lg"/>
    <ArrowRight v-else :size="20" :stroke-width="1.15"/>
   </span>
   <span class="clean-identity">
    <span class="clean-title">{{title}} <DeletedBadge v-if="linkTarget?.isDeleted"/></span>
    <span v-if="subtitle" class="clean-subtitle">{{subtitle}}</span>
   </span>
   <span class="clean-value">
    <span class="clean-money" :class="isCashMovement?(ownLegIsIncome?'text-app-income-color':'text-app-expense-color'):''">{{rowAmount}}</span>
    <time v-if="dateLabel" :datetime="new Date(transaction.time).toISOString()">{{dateLabel.replace(/ WIB$| WITA$| WIT$/,'')}}</time>
   </span>
  </component>
  <div class="clean-indicators">
   <PlannedIndicator v-if="!(hidePlannedMarker&&transaction.isPlanned) && (transaction.isPlanned || transaction.isPending || transaction.plannedMerge?.mergedAt)" :transaction="transaction" compact/>
   <SplitIndicator v-if="transaction.splits?.length" :transaction="transaction"/>
   <PaymentIndicator v-if="(transaction.paymentParts?.length ?? 0)>1" :transaction="transaction"/>
   <RefundIndicator v-if="!hideRefundMarker && transaction.refundLinked" :transaction="transaction"/>
   <AttachmentIndicator v-if="transaction.hasAttachments" :transaction="transaction"/>
   <ResponsiveTooltip v-if="aiMatchReason" :content="aiMatchReason"><SparklesIcon :size="14" :aria-label="$t('common.transactions.record.matchedByAi')"/></ResponsiveTooltip>
   <ResponsiveTooltip v-if="transaction.addedByRule" :content="$t('common.transactions.record.addedByRule')"><ZapIcon :size="14"/></ResponsiveTooltip>
   <ResponsiveTooltip v-if="addedByTooltip" :content="addedByTooltip"><UsersIcon :size="14"/></ResponsiveTooltip>
   <a v-if="externalLinkHref" :href="externalLinkHref" target="_blank" rel="noopener noreferrer" :aria-label="$t('common.transactions.record.externalLinkTooltip')"><ExternalLinkIcon :size="14"/></a>
   <a v-if="locationMapUrl" :href="locationMapUrl" target="_blank" rel="noopener noreferrer" :aria-label="$t('common.transactions.record.locationTooltip')"><MapPinIcon :size="14"/></a>
   <TagsIndicator v-if="transaction.tags?.length" :tags="transaction.tags" :variant="tagsVariant" minimal row-summary/>
  </div>
 </article>
</template>
<style scoped>
.clean-record{display:flex;align-items:center;min-width:0;position:relative;gap:2px;padding:0 10px;background:transparent;color:var(--foreground)}
.clean-record[data-divider=true]::after{content:"";position:absolute;bottom:0;left:58px;right:12px;height:1px;background:color-mix(in srgb,var(--foreground) 7%,transparent);pointer-events:none}
.clean-record[data-selected=true]{background:var(--muted)}
.clean-select{display:grid;place-items:center;width:34px;flex:none}
.clean-record-main{display:grid;grid-template-columns:34px minmax(0,1fr) minmax(0,auto);gap:10px;align-items:center;min-width:0;width:100%;min-height:62px;padding:8px 0;background:none;border:0;text-align:left;color:inherit;cursor:pointer}
.clean-record-main:focus-visible{outline:2px solid var(--ring);outline-offset:-2px;border-radius:10px}
.clean-glyph{width:34px;height:34px;display:grid;place-items:center;border-radius:var(--nx-radius-icon);overflow:hidden;background:color-mix(in srgb,var(--foreground) 4%,transparent)}
.clean-identity,.clean-value{min-width:0;display:grid;gap:3px;align-content:center}
.clean-title{font-size:var(--nx-type-control);line-height:1.35;font-weight:500;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.clean-subtitle,.clean-value time{font-size:var(--nx-type-caption);line-height:1.35;color:var(--muted-foreground);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.clean-value{text-align:right;max-width:145px}
.clean-money{font-size:var(--nx-type-control);font-weight:500;font-variant-numeric:tabular-nums;letter-spacing:-.02em;overflow-wrap:anywhere;line-height:1.35}
.clean-indicators{display:flex;flex:0 0 auto;gap:3px;align-items:center;color:var(--muted-foreground);max-width:48px;flex-wrap:wrap;justify-content:flex-end}
.clean-indicators:empty{display:none}
.clean-indicators a{display:grid;place-items:center;min-width:24px;min-height:28px}
@media(max-width:359px){.clean-record{padding-inline:8px}.clean-record-main{grid-template-columns:30px minmax(0,1fr) minmax(0,auto);gap:7px}.clean-glyph{width:30px;height:30px}.clean-value{max-width:115px}.clean-indicators{max-width:32px}}
@media(prefers-reduced-motion:no-preference){.clean-record-main{transition:opacity 120ms,scale 120ms cubic-bezier(.22,1,.36,1)}.clean-record-main:active{scale:.985;opacity:.82}}
</style>
