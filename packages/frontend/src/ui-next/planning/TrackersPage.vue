<script setup lang="ts">
import {computed,ref} from 'vue';
import {PlusIcon,SearchIcon,TargetIcon,TriangleAlertIcon} from '@lucide/vue';
import {useQueries,useQuery} from '@tanstack/vue-query';
import type {TrackerModel} from '@bt/shared/types';
import {loadTrackers,loadTrackerStats} from '@/api/trackers';
import {VUE_QUERY_CACHE_KEYS} from '@/common/const';
import {trackAnalyticsEvent} from '@/lib/posthog';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import TrackerCreation from '@/pages/trackers/tracker-creation.vue';
import ArchivePromptDialog from '@/pages/trackers/components/archive-prompt-dialog.vue';
import {TRACKER_GROUP_ORDER,type TrackerGroup,getTrackerGroup,parseTrackerDate} from '@/pages/trackers/tracker-time-status';
import NxPlanningWorkspace from '../foundation/NxPlanningWorkspace.vue';
import NxSearch from '../foundation/NxSearch.vue';
import NxAction from '../foundation/NxAction.vue';
import NxPanel from '../foundation/NxPanel.vue';
import TrackerTile from './TrackerTile.vue';
const {data,isPending,isError,refetch}=useQuery({queryKey:[...VUE_QUERY_CACHE_KEYS.trackersList,'active,archived'],queryFn:()=>loadTrackers({status:'active,archived'}),staleTime:Infinity});
const trackers=computed(()=>data.value??[]);
const search=ref('');
const filter=ref<'all'|'autoAdd'|'handPicked'>('all');
const archived=ref(false);
const allEnded=ref(false);
const creationOpen=ref(false);
const archiveOpen=ref(false);
const archiveTracker=ref<TrackerModel|null>(null);
function openCreation(){creationOpen.value=true;trackAnalyticsEvent({event:'tracker_creation_opened'});}
function promptArchive(tracker:TrackerModel){archiveTracker.value=tracker;archiveOpen.value=true;}
const grouped=computed(()=>trackers.value.map(tracker=>({tracker,group:getTrackerGroup({tracker})})));
const counts=computed(()=>{const live=grouped.value.filter(x=>x.group!=='archived');return {autoAdd:live.filter(x=>x.tracker.rulesEnabled).length,handPicked:live.filter(x=>!x.tracker.rulesEnabled).length,archived:grouped.value.length-live.length};});
const groups=computed(()=>{
 const q=search.value.trim().toLowerCase();
 const by=new Map<TrackerGroup,TrackerModel[]>();
 for(const {tracker,group} of grouped.value){
  if(filter.value!=='all'&&tracker.rulesEnabled!==(filter.value==='autoAdd'))continue;
  if(q&&!tracker.name.toLowerCase().includes(q))continue;
  by.set(group,[...(by.get(group)??[]),tracker]);
 }
 by.get('ended')?.sort((a,b)=>(parseTrackerDate(b.endDate)?.getTime()??0)-(parseTrackerDate(a.endDate)?.getTime()??0));
 return TRACKER_GROUP_ORDER.flatMap(key=>{const items=by.get(key)??[];if(!items.length)return [];const visible=key==='archived'&&!archived.value?[]:key==='ended'&&!allEnded.value?items.slice(0,3):items;return [{key,items,visible,hiddenCount:key==='ended'?items.length-visible.length:0}];});
});
const visible=computed(()=>groups.value.flatMap(g=>g.visible));
const statsQueries=useQueries({queries:computed(()=>visible.value.map(tracker=>({queryKey:[...VUE_QUERY_CACHE_KEYS.trackerStats,tracker.id],queryFn:()=>loadTrackerStats({trackerId:tracker.id}),staleTime:Infinity})))});
const statsById=computed(()=>new Map(visible.value.map((tracker,index)=>[tracker.id,statsQueries.value[index]] as const)));
const labels:Record<TrackerGroup,string>={active:'budgets.list.groups.active',upcoming:'budgets.list.groups.upcoming',noDates:'budgets.list.groups.noDates',ended:'budgets.list.groups.ended',archived:'budgets.list.groups.archived'};
const count=(n:number)=>n?' · '+n:'';
const filters=['all','autoAdd','handPicked'] as const;
</script>
<template>
  <NxPlanningWorkspace :title="$t('budgets.title')" :description="$t('budgets.description')" data-ui-next-page="trackers">
    <template #actions><NxAction v-if="trackers.length" @click="openCreation"><PlusIcon :size="18" :stroke-width="1.5"/>{{ $t('budgets.newBudget') }}</NxAction></template>
    <div class="tracker-controls">
      <NxSearch v-model="search" :label="$t('budgets.list.searchPlaceholder')"/>
      <div class="tracker-filters" role="group" :aria-label="$t('budgets.title')">
        <NxAction v-for="f in filters" :key="f" :tone="filter===f?'secondary':'quiet'" :aria-pressed="filter===f" @click="filter=f">{{ $t('budgets.list.filters.'+f) }}{{f==='all'?'':count(counts[f])}}</NxAction>
        <NxAction v-if="isPending||counts.archived" :tone="archived?'secondary':'quiet'" :aria-pressed="archived" @click="archived=!archived">{{ $t('budgets.list.filters.archived') }}{{count(counts.archived)}}</NxAction>
      </div>
    </div>
    <div v-if="isPending" class="nx-grid" aria-busy="true"><NxPanel v-for="n in 3" :key="n" class="tracker-skeleton"><div/><div/><div/></NxPanel></div>
    <NxPanel v-else-if="isError" class="nx-state" role="alert"><TriangleAlertIcon :size="36" :stroke-width="1.5"/><p>{{ $t('budgets.list.loadError') }}</p><NxAction tone="secondary" @click="refetch()">{{ $t('common.actions.retry') }}</NxAction></NxPanel>
    <NxPanel v-else-if="!trackers.length" class="nx-state"><TargetIcon :size="36" :stroke-width="1.5"/><strong>{{ $t('budgets.list.emptyState.title') }}</strong><p>{{ $t('budgets.list.emptyState.description') }}</p><NxAction @click="openCreation">{{ $t('budgets.newBudget') }}</NxAction></NxPanel>
    <NxPanel v-else-if="!visible.length" class="nx-state"><SearchIcon :size="36" :stroke-width="1.5"/><strong>{{search.trim()?$t('budgets.list.noMatch.title',{query:search.trim()}):$t('budgets.list.noMatch.titleNoQuery')}}</strong><p>{{ $t('budgets.list.noMatch.description') }}</p><NxAction v-if="!archived&&groups.some(g=>g.key==='archived')" tone="secondary" @click="archived=true">{{ $t('budgets.list.noMatch.includeArchived') }}</NxAction></NxPanel>
    <section v-for="group in groups" v-show="!isPending&&!isError&&visible.length" :key="group.key" class="tracker-section">
      <NxAction v-if="group.key==='archived'" tone="quiet" :aria-expanded="archived" @click="archived=!archived">{{ $t(labels.archived) }}{{count(group.items.length)}} · {{ $t(archived?'budgets.list.groups.hide':'budgets.list.groups.show') }}</NxAction>
      <h2 v-else>{{ $t(labels[group.key]) }} <span>{{group.items.length}}</span></h2>
      <TransitionGroup :name="group.visible.length<=40?'nx-move':undefined" tag="div" class="nx-grid tracker-grid">
        <TrackerTile v-for="tracker in group.visible" :key="tracker.id" :tracker="tracker" :stats="statsById.get(tracker.id)?.data?.summary??null" :is-stats-loading="statsById.get(tracker.id)?.isPending??true" :is-stats-error="statsById.get(tracker.id)?.isError??false" @suggest-archive="promptArchive(tracker)"/>
      </TransitionGroup>
      <NxAction v-if="group.hiddenCount" tone="quiet" @click="allEnded=true">{{ $t('budgets.list.showMoreEnded',{count:group.hiddenCount}) }}</NxAction>
    </section>
    <ArchivePromptDialog v-model:open="archiveOpen" :tracker="archiveTracker"/>
    <ResponsiveDialog v-model:open="creationOpen"><template #title>{{ $t('budgets.createBudget') }}</template><TrackerCreation @create-tracker="creationOpen=false"/></ResponsiveDialog>
  </NxPlanningWorkspace>
</template>
<style scoped>
.tracker-controls{display:flex;align-items:center;gap:10px;flex-wrap:wrap;}
.tracker-controls>:first-child{flex:1 1 220px;}
.tracker-filters{display:flex;gap:4px;flex-wrap:wrap;}
.tracker-filters :deep([aria-pressed="true"]){background:var(--lajur-action);color:var(--lajur-action-text);}
.tracker-section{display:grid;gap:12px;}
h2{font-size:19px;font-weight:600;letter-spacing:-.025em;margin:0;}
h2 span{font-size:13px;color:var(--nx-muted);margin-left:6px;font-weight:400;}
.tracker-grid{position:relative;}
.tracker-skeleton{min-height:230px;display:grid;align-content:center;gap:18px;padding:20px;}
.tracker-skeleton div{height:14px;border-radius:8px;background:var(--muted);width:70%;}
.tracker-skeleton div:nth-child(2){height:48px;width:90%;}
@container(max-width:500px){.tracker-filters{width:100%;}.tracker-filters :deep(.nx-action){flex:1;padding-inline:8px;}}
</style>
