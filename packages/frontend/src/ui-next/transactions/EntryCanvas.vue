<script setup lang="ts">
import {XIcon} from '@lucide/vue';
defineProps<{closeLabel:string;transfer:boolean;wideAccount:boolean;wideCategory:boolean;paymentVisible:boolean;detailsOpen:boolean;detailsFilled:boolean;detailsLabel:string}>();
const emit=defineEmits<{close:[];toggleDetails:[];interaction:[]}>();
</script>
<template>
 <section class="clean-entry" data-clean-entry>
  <div class="entry-grab" aria-hidden="true"/>
  <header class="entry-header nx-modal-header" data-clean-stage="0"><slot name="title"/><div class="entry-header-tools"><slot name="template"/><button type="button" class="entry-close nx-modal-close" :aria-label="closeLabel" @click="emit('close')"><XIcon :size="20" :stroke-width="1.3"/></button></div></header>
  <div class="entry-scroll lajur-transaction-scroll" data-vaul-no-drag @pointerdown="emit('interaction')" @wheel.passive="emit('interaction')">
   <div class="entry-content">
    <section class="entry-hero" data-clean-stage="1"><slot name="amount"/><div class="entry-date"><slot name="date"/></div></section>
    <section data-clean-stage="2"><slot name="type"/></section>
    <slot name="warnings"/>
    <section class="entry-pick-grid" :data-transfer="transfer" :data-wide-account="wideAccount" :data-wide-category="wideCategory">
     <div class="entry-tile account-tile" data-clean-stage="3"><slot name="account"/></div>
     <div v-if="!transfer" class="entry-tile category-tile" data-clean-stage="4"><slot name="category"/></div>
     <div v-if="paymentVisible" class="entry-tile payment-tile" data-clean-stage="5"><slot name="payment"/></div>
    </section>
    <slot name="dialogs"/>
    <section class="entry-extra" data-clean-stage="6">
     <button type="button" class="entry-extra-trigger" :aria-expanded="detailsOpen" @click="emit('toggleDetails')"><span>{{detailsLabel}}<i v-if="detailsFilled" aria-label="Detail terisi"/></span><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.4" :class="{expanded:detailsOpen}"><path d="m7 10 5 5 5-5" stroke-linecap="round" stroke-linejoin="round"/></svg></button>
     <Transition name="entry-advanced"><div v-if="!transfer && detailsOpen" class="entry-quick-actions"><slot name="quick-actions"/></div></Transition>
     <slot name="details"/>
    </section>
   </div>
  </div>
  <footer class="entry-footer nx-modal-footer" data-clean-stage="7"><slot name="footer"/></footer>
 </section>
</template>
<style scoped>
.clean-entry{display:grid;grid-template-rows:auto auto minmax(0,1fr) auto;min-width:0;min-height:0;max-height:min(88dvh,760px);color:var(--foreground);font:400 var(--nx-type-body)/1.45 var(--font-sans);border-radius:28px 28px 0 0;overflow:hidden}
.entry-header{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:8px 14px 4px;min-height:48px}
.entry-header :deep([data-transaction-heading]){font-size:var(--nx-type-modal);font-weight:500;line-height:1.35;min-width:0;flex:1}
.entry-header-tools{display:flex;flex:none;align-items:center;gap:4px}
.entry-header-tools :deep(button){min-height:44px;border-radius:999px}
.entry-close{display:grid;place-items:center;width:44px;height:44px;border-radius:50%;border:0;color:var(--foreground);background:var(--muted)}
.entry-scroll{min-height:0;overflow-y:auto;overscroll-behavior:contain;scrollbar-width:none}
.entry-content{display:grid;gap:8px;padding:2px 14px 8px;min-width:0}
.entry-hero{display:grid;gap:3px;padding:8px 10px 12px;background:transparent;min-width:0}
.entry-date{display:flex;justify-content:center;min-width:0}
.entry-date :deep(button){min-height:36px;padding:6px 12px;border-radius:999px;font-size:var(--nx-type-caption)}
.entry-pick-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;min-width:0}
.entry-tile{min-width:0;background:var(--muted);border-radius:var(--nx-radius-field);padding:11px 12px 5px}
.payment-tile,.entry-pick-grid[data-transfer=true] .account-tile,.entry-pick-grid[data-wide-account=true] .account-tile,.entry-pick-grid[data-wide-category=true] .category-tile{grid-column:1/-1}
.entry-tile :deep(.field-label>div:first-child){font-size:var(--nx-type-caption);line-height:1.4}
.entry-tile :deep(.field-label button:not([role=switch])){border-radius:999px;min-height:44px;font-size:var(--nx-type-control);min-width:0}
.entry-tile :deep(.nx-account-label){font-size:var(--nx-type-caption)}
.entry-tile :deep([class~="mb-3.5"]){margin-bottom:3px}
.entry-extra{background:var(--card);border-radius:18px;padding:0 12px}
.entry-extra-trigger{display:flex;align-items:center;justify-content:space-between;min-height:48px;width:100%;border:0;background:none;color:var(--foreground);font-size:var(--nx-type-control);font-weight:500;text-align:left}
.entry-extra-trigger span{display:flex;align-items:center;gap:7px}
.entry-extra-trigger i{display:block;width:6px;height:6px;background:var(--app-income-color);border-radius:50%}
.entry-extra-trigger svg{transition:transform 160ms}
.entry-extra-trigger svg.expanded{transform:rotate(180deg)}
.entry-footer{padding:7px 13px max(10px,env(safe-area-inset-bottom));display:flex;align-items:center;gap:8px;background:transparent;min-width:0}
.entry-footer :deep(.clean-submit){flex:1;min-width:0;min-height:48px;border:0;border-radius:999px;font:500 var(--nx-type-control)/1.2 var(--font-sans);background:var(--foreground);color:var(--background);padding:10px}
.entry-footer :deep(.clean-submit:disabled){opacity:.45}
.entry-footer :deep(.clean-submit[aria-disabled=true]){opacity:.65}
.entry-footer :deep(.clean-create-more){display:flex;flex:none;justify-content:center;align-items:center;gap:5px;font-size:var(--nx-type-caption);color:var(--muted-foreground);padding:6px 8px;background:var(--muted);border-radius:999px;min-height:46px}
button:focus-visible{outline:2px solid var(--ring);outline-offset:2px}
[data-clean-stage="0"]{--stage:0}[data-clean-stage="1"]{--stage:1}[data-clean-stage="2"]{--stage:2}[data-clean-stage="3"]{--stage:3}[data-clean-stage="4"]{--stage:4}[data-clean-stage="5"]{--stage:5}[data-clean-stage="6"]{--stage:6}[data-clean-stage="7"]{--stage:7}[data-clean-stage="8"]{--stage:8}
@media(prefers-reduced-motion:no-preference){[data-clean-stage]{animation:clean-stage-enter var(--kasana-motion-normal) var(--kasana-motion-ease) backwards;animation-delay:min(calc(var(--stage,0)*8ms),40ms)}:global([data-vaul-drawer][data-state=closed] .clean-entry [data-clean-stage]){animation:clean-stage-exit var(--kasana-motion-exit) var(--kasana-motion-exit-ease) both;animation-delay:max(0ms,calc((7 - var(--stage,0))*5ms))}.entry-close,.entry-extra-trigger{transition:scale 120ms,background-color 120ms}.entry-close:active,.entry-extra-trigger:active{scale:.97}@keyframes clean-stage-enter{from{opacity:.85;transform:translateY(6px)}to{opacity:1;transform:none}}@keyframes clean-stage-exit{from{opacity:1;transform:none}to{opacity:.3;transform:translateY(3px)}}}

.entry-grab{width:30px;height:3px;background:var(--muted-foreground);opacity:.45;border-radius:999px;margin:8px auto 0}
.entry-date :deep(.ml-auto){margin-inline:auto}
.entry-date :deep(button){background:var(--muted)}
.entry-tile :deep([data-testid=transaction-account-section]){margin:0}
.entry-tile :deep(button[data-test=account-select-trigger]),.entry-tile :deep([data-test=category-select-field] button[aria-haspopup=dialog]){border:0;background:none;padding:4px 0;min-height:44px;height:auto;gap:5px}
.entry-tile :deep(.nx-account-label){font-weight:500}
.entry-tile :deep(.min-h-8){min-height:20px}
.entry-tile :deep(.field-label>div:first-child){min-height:16px;margin-bottom:0}
.entry-quick-actions{display:flex;gap:5px;flex-wrap:wrap;align-items:center}
.entry-quick-actions :deep(button){border-radius:999px;min-height:36px;background:var(--muted);border:0;font-size:var(--nx-type-caption)}
.entry-quick-actions :deep(button[aria-pressed=true]),.entry-quick-actions :deep(button[aria-checked=true]){background:var(--foreground);color:var(--background)}
.entry-extra{background:transparent;padding:0 4px}
.entry-extra-trigger{color:var(--muted-foreground);min-height:44px}
:global(.nx-entry-sheet:has(.clean-entry)){border-radius:28px}
@media(max-width:359px){.entry-pick-grid{grid-template-columns:minmax(0,1fr)}.entry-footer :deep(.clean-create-more){padding-inline:5px;gap:3px}.entry-header-tools{gap:2px}.entry-header :deep([data-transaction-heading]){font-size:var(--nx-type-modal)}}

.entry-quick-actions{padding:3px 0 10px}
.entry-tile :deep([data-testid=payment-method-dialog-trigger]){border-color:transparent;background:none;padding-inline:0}
.entry-tile :deep([data-testid=payment-method-dialog-trigger][aria-invalid=true]){border-color:var(--destructive)}
@media(prefers-reduced-motion:no-preference){.entry-advanced-enter-active,.entry-advanced-leave-active{transition:opacity var(--kasana-motion-normal) var(--kasana-motion-ease),transform var(--kasana-motion-normal) var(--kasana-motion-ease)}.entry-advanced-enter-from,.entry-advanced-leave-to{opacity:0;transform:translateY(4px)}}
</style>
