<script setup lang="ts">
import {computed,nextTick,provide} from 'vue';
import {useMediaQuery} from '@vueuse/core';
import {VueDraggable} from 'vue-draggable-plus';
import {LayoutGridIcon} from '@lucide/vue';
import {useDashboardLayout} from '@/pages/dashboard/composables/use-dashboard-layout';
import DashboardWidgetSlot from '@/pages/dashboard/components/dashboard-widget-slot.vue';
import DashboardAddWidgetPanel from '@/pages/dashboard/components/dashboard-add-widget-panel.vue';
import type {Period} from '@/pages/dashboard/types';
import NxPanel from '../foundation/NxPanel.vue';
const props=defineProps<{currentPeriod:Period}>();
const {isEditMode,layoutReady,draftWidgets,displayWidgets,availableWidgets,enterEditMode,saveLayout,cancelEdit,removeWidget,addWidget,resizeWidget,updateWidgetConfig,saveWidgetConfigDirect}=useDashboardLayout();
const editable=computed({get:()=>displayWidgets.value,set:(v:typeof draftWidgets.value)=>{if(isEditMode.value)draftWidgets.value=v;}});
provide('dashboard-save-widget-config',saveWidgetConfigDirect);
const editorial=computed(()=>!isEditMode.value&&displayWidgets.value.map(w=>w.widgetId+':'+w.colSpan).join(',')==='balance-trend:2,spending-categories:1,subscriptions-overview:1,latest-records:1');
const compactWidth=useMediaQuery('(min-width:360px) and (max-width:767px)');
provide('nx-paired-insights',computed(()=>editorial.value&&compactWidth.value));
function animate(change:()=>void){const start=(document as Document & {startViewTransition?:(cb:()=>Promise<void>)=>unknown}).startViewTransition;if(!start||matchMedia('(prefers-reduced-motion: reduce)').matches||innerWidth<768){change();return;}start.call(document,async()=>{change();await nextTick();});}
defineExpose({isEditMode,enterEditMode:()=>{if(layoutReady.value)enterEditMode();},saveLayout,cancelEdit});
</script>
<template>
 <div class="nx-dashboard-workspace">
  <div v-if="!layoutReady" class="nx-custom-grid" aria-busy="true"><NxPanel v-for="i in 3" :key="i" class="nx-widget-placeholder"/></div>
  <div v-else-if="!displayWidgets.length" class="nx-state"><LayoutGridIcon :size="40"/><p>{{ $t('dashboard.editMode.emptyState') }}</p></div>
  <VueDraggable v-else v-model="editable" handle=".drag-handle" :disabled="!isEditMode" :animation="200" class="nx-dashboard-grid" :class="editorial?'nx-editorial-grid':'nx-custom-grid'" :data-editorial="editorial">
   <DashboardWidgetSlot v-for="widget in displayWidgets" :key="widget.widgetId" :widget-config="widget" :is-edit-mode="isEditMode" :can-remove="isEditMode&&draftWidgets.length>1" :current-period="props.currentPeriod"
    @remove="id=>animate(()=>removeWidget({widgetId:id}))" @resize="(id,colSpan,rowSpan)=>animate(()=>resizeWidget({widgetId:id,colSpan,rowSpan}))" @config-change="(id,key,value)=>updateWidgetConfig({widgetId:id,key,value})"/>
  </VueDraggable>
  <Transition name="nx-reveal"><DashboardAddWidgetPanel v-if="isEditMode" :available-widgets="availableWidgets" @add="id=>animate(()=>addWidget({widgetId:id}))"/></Transition>
 </div>
</template>
<style scoped>
.nx-dashboard-workspace{display:grid;gap:20px;min-width:0;}
.nx-dashboard-grid,.nx-custom-grid{display:grid;gap:14px;min-width:0;align-items:start;}
.nx-editorial-grid{grid-template-columns:minmax(0,1.3fr) minmax(0,1fr);grid-template-areas:'balance balance' 'spending recurring' 'activity activity';}
.nx-editorial-grid>:deep([data-widget-id]){grid-column:auto;grid-row:auto;min-width:0;}
.nx-editorial-grid>:deep([data-widget-id=balance-trend]){grid-area:balance;}
.nx-editorial-grid>:deep([data-widget-id=spending-categories]){grid-area:spending;}
.nx-editorial-grid>:deep([data-widget-id=subscriptions-overview]){grid-area:recurring;}
.nx-editorial-grid>:deep([data-widget-id=latest-records]){grid-area:activity;}

.nx-custom-grid{grid-template-columns:repeat(3,minmax(0,1fr));grid-auto-rows:minmax(12rem,auto);}
.nx-widget-placeholder{min-height:200px;}
.nx-reveal-enter-active,.nx-reveal-leave-active{transition:opacity 220ms,transform 360ms var(--nx-ease);}
.nx-reveal-enter-from,.nx-reveal-leave-to{opacity:0;transform:translateY(12px);}
@container(max-width:760px){.nx-custom-grid{grid-template-columns:repeat(2,minmax(0,1fr));}}
@media(max-width:767px){.nx-dashboard-grid{gap:10px}.nx-editorial-grid{grid-template-columns:repeat(2,minmax(0,1fr));grid-template-areas:'balance balance' 'spending recurring' 'activity activity';align-items:stretch}.nx-editorial-grid>:deep([data-widget-id=spending-categories]),.nx-editorial-grid>:deep([data-widget-id=subscriptions-overview]){min-width:0;height:auto}.nx-custom-grid{grid-template-columns:minmax(0,1fr)}.nx-custom-grid>:deep([data-widget-id]){grid-column:auto;grid-row:auto}}
@media(max-width:359px){.nx-editorial-grid{grid-template-columns:minmax(0,1fr);grid-template-areas:'balance' 'spending' 'recurring' 'activity'}}
</style>
