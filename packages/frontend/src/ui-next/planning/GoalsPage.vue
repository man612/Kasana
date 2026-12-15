<script setup lang="ts">
import {computed,ref} from 'vue';
import {BookOpenIcon,FlagIcon,PlusIcon,SearchIcon,TriangleAlertIcon} from '@lucide/vue';
import {useGoals} from '@/composable/data-queries/goals';
import {config} from '@/common/config';
import type {GoalModel} from '@bt/shared/types';
import {useGoalsAccess} from '@/pages/goals/composables/use-goals-access';
import {GOAL_SECTION_ORDER,isGoalBehind,splitGoalSections,type GoalSection} from '@/pages/goals/helpers';
import GoalFormDialog from '@/pages/goals/components/goal-form-dialog.vue';
import GoalsAccessCallout from '@/pages/goals/components/goals-access-callout.vue';
import GoalsFeasibilityBanner from '@/pages/goals/components/goals-feasibility-banner.vue';
import NxPlanningWorkspace from '../foundation/NxPlanningWorkspace.vue';
import NxAction from '../foundation/NxAction.vue';
import NxPanel from '../foundation/NxPanel.vue';
import NxSearch from '../foundation/NxSearch.vue';
import GoalTile from './GoalTile.vue';
const {data,isPending,isError,refetch}=useGoals();
const {canWrite}=useGoalsAccess();
const goals=computed(()=>data.value??[]);
const search=ref('');
const behindOnly=ref(false);
const archived=ref(false);
const formOpen=ref(false);
const editing=ref<GoalModel>();
function openForm(goal?:GoalModel){editing.value=goal;formOpen.value=true;}
const countBehind=computed(()=>goals.value.filter(goal=>isGoalBehind({goal})).length);
const countArchived=computed(()=>goals.value.filter(goal=>goal.status==='archived').length);
const labels:Record<GoalSection,string>={active:'goals.list.sections.active',ended:'goals.list.sections.ended',archived:'goals.list.sections.archived'};
const sections=computed(()=>{
 const q=search.value.trim().toLowerCase();
 const matched=goals.value.filter(goal=>(!q||goal.name.toLowerCase().includes(q))&&(!behindOnly.value||isGoalBehind({goal})));
 const split=splitGoalSections({goals:matched});
 return GOAL_SECTION_ORDER.filter(key=>split[key].length).map(key=>({key,items:split[key],visible:key!=='archived'||archived.value}));
});
const anyVisible=computed(()=>sections.value.some(s=>s.visible));
const filtering=computed(()=>!!search.value.trim()||behindOnly.value);
const count=(n:number)=>n?' · '+n:'';
</script>
<template>
  <NxPlanningWorkspace :title="$t('goals.title')" :description="$t('goals.description')" data-ui-next-page="goals">
    <template #help><a :href="config.docsUrl+'/goals/overview/'" target="_blank" rel="noopener noreferrer" class="nx-help" :aria-label="$t('goals.docs.howItWorks')"><BookOpenIcon :size="20" :stroke-width="1.5"/></a></template>
    <template #actions><NxAction v-if="canWrite&&goals.length" @click="openForm()"><PlusIcon :size="18" :stroke-width="1.5"/>{{ $t('goals.newGoal') }}</NxAction></template>
    <GoalsAccessCallout/>
    <GoalsFeasibilityBanner v-if="!isError&&goals.length" :goals="goals"/>
    <div class="goals-controls">
      <NxSearch v-model="search" :label="$t('goals.list.searchPlaceholder')"/>
      <div class="goals-filters" role="group" :aria-label="$t('goals.title')">
        <NxAction :tone="behindOnly?'quiet':'secondary'" :aria-pressed="!behindOnly" @click="behindOnly=false">{{ $t('goals.list.filters.all') }}</NxAction>
        <NxAction :tone="behindOnly?'secondary':'quiet'" :aria-pressed="behindOnly" @click="behindOnly=true">{{ $t('goals.list.filters.behind') }}{{count(countBehind)}}</NxAction>
        <NxAction v-if="isPending||countArchived" :tone="archived?'secondary':'quiet'" :aria-pressed="archived" @click="archived=!archived">{{ $t('goals.list.filters.archived') }}{{count(countArchived)}}</NxAction>
      </div>
    </div>
    <div v-if="isPending" class="nx-grid" aria-busy="true">
      <NxPanel v-for="n in 3" :key="n" class="goal-skeleton"><div/><div/><div/></NxPanel>
    </div>
    <NxPanel v-else-if="isError" class="nx-state" role="alert"><TriangleAlertIcon :size="36" :stroke-width="1.5"/><p>{{ $t('goals.list.loadError') }}</p><NxAction tone="secondary" @click="refetch()">{{ $t('common.actions.retry') }}</NxAction></NxPanel>
    <NxPanel v-else-if="!anyVisible" class="nx-state">
      <component :is="filtering?SearchIcon:FlagIcon" :size="36" :stroke-width="1.5"/>
      <strong>{{ filtering?(search.trim()?$t('goals.list.noMatch.title',{query:search.trim()}):$t('goals.list.noMatch.titleNoQuery')):$t('goals.list.emptyState.title') }}</strong>
      <p>{{ $t(filtering?'goals.list.noMatch.description':'goals.list.emptyState.description') }}</p>
      <NxAction v-if="!filtering&&canWrite" @click="openForm()">{{ $t('goals.newGoal') }}</NxAction>
      <NxAction v-if="!archived&&sections.some(s=>s.key==='archived')" tone="secondary" @click="archived=true">{{ $t('goals.list.noMatch.includeArchived') }}</NxAction>
    </NxPanel>
    <section v-for="section in sections" v-show="!isPending&&!isError&&anyVisible" :key="section.key" class="goal-section">
      <NxAction v-if="section.key==='archived'" tone="quiet" :aria-expanded="archived" @click="archived=!archived">{{ $t(labels[section.key]) }}{{count(section.items.length)}} · {{ $t(archived?'goals.list.sections.hide':'goals.list.sections.show') }}</NxAction>
      <h2 v-else>{{ $t(labels[section.key]) }} <span>{{ section.items.length }}</span></h2>
      <TransitionGroup v-if="section.visible" name="nx-move" tag="div" class="nx-grid goal-grid">
        <GoalTile v-for="goal in section.items" :key="goal.id" :goal="goal" :can-write="canWrite" @edit="openForm(goal)"/>
      </TransitionGroup>
    </section>
    <GoalFormDialog v-model:open="formOpen" :goal="editing"/>
  </NxPlanningWorkspace>
</template>
<style scoped>
.nx-help{display:grid;place-items:center;width:44px;height:44px;border-radius:14px;background:var(--nx-surface);color:var(--nx-muted);}
.goals-controls{display:flex;align-items:center;gap:10px;flex-wrap:wrap;}
.goals-controls>:first-child{flex:1 1 220px;}
.goals-filters{display:flex;gap:4px;flex-wrap:wrap;align-items:center;}
.goals-filters :deep([aria-pressed="true"]){background:var(--lajur-action);color:var(--lajur-action-text);}
.goal-section{display:grid;gap:12px;}
h2{font-size:19px;font-weight:600;letter-spacing:-.025em;margin:0;}
h2 span{font-size:13px;color:var(--nx-muted);margin-left:6px;font-weight:400;}
.goal-grid{position:relative;}
.goal-skeleton{min-height:254px;display:grid;align-content:center;gap:20px;padding:20px;}
.goal-skeleton div{height:14px;border-radius:8px;background:var(--muted);width:70%;}
.goal-skeleton div:nth-child(2){height:48px;width:90%;}
@container(max-width:500px){.goals-filters{width:100%;}.goals-filters :deep(.nx-action){flex:1;}}
</style>
