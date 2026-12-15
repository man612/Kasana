<script setup lang="ts">
import {useFormatCurrency} from '@/composable/formatters';
import {ArrowDownLeftIcon,ArrowUpRightIcon} from '@lucide/vue';
import type {TransactionsSummaryResponse} from '@bt/shared/types';
defineProps<{summary:TransactionsSummaryResponse;filtered:boolean}>();
const {formatBaseCurrency}=useFormatCurrency();
</script>
<template>
 <section class="clean-overview" data-clean-journal-overview aria-label="Ringkasan hasil transaksi">
  <div class="overview-head"><span>Arus kas bersih</span><span class="overview-count">{{filtered?'Filter · ':''}}{{summary.count}} transaksi</span></div>
  <strong class="overview-net" :class="summary.net<0?'text-app-expense-color':''">{{formatBaseCurrency(summary.net)}}</strong>
  <div class="overview-pair">
   <div class="overview-tile"><span><ArrowDownLeftIcon :size="14" :stroke-width="1.3" aria-hidden="true"/>Masuk</span><strong class="text-app-income-color">{{formatBaseCurrency(summary.income)}}</strong></div>
   <div class="overview-tile"><span><ArrowUpRightIcon :size="14" :stroke-width="1.3" aria-hidden="true"/>Keluar</span><strong class="text-app-expense-color">{{formatBaseCurrency(-Math.abs(summary.expense))}}</strong></div>
  </div>
 </section>
</template>
<style scoped>
.clean-overview{margin:6px 0 10px;display:grid;gap:5px;background:var(--card);border-radius:var(--nx-bento-radius);padding:12px;min-width:0}
.overview-head{display:flex;justify-content:space-between;align-items:center;gap:8px;font-size:var(--nx-type-caption);color:var(--muted-foreground)}
.overview-count{font-size:var(--nx-type-caption);color:var(--muted-foreground);white-space:nowrap}
.overview-net{font:500 var(--nx-type-hero)/1.25 var(--font-sans);letter-spacing:-.045em;font-variant-numeric:tabular-nums;overflow-wrap:anywhere}
.overview-pair{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin-top:4px}
.overview-tile{display:grid;gap:3px;padding:8px 10px;border-radius:13px;background:color-mix(in srgb,var(--foreground) 4%,transparent);min-width:0}
.overview-tile span{display:flex;align-items:center;gap:5px;font-size:var(--nx-type-caption);color:var(--muted-foreground)}
.overview-tile strong{font-size:var(--nx-type-control);font-weight:500;line-height:1.25;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}
@media(prefers-reduced-motion:no-preference){.overview-tile{animation:overview-enter var(--kasana-motion-normal) var(--kasana-motion-ease) backwards}.overview-tile:nth-child(2){animation-delay:20ms}@keyframes overview-enter{from{opacity:0;transform:translateY(4px)}to{opacity:1;transform:none}}}
</style>
