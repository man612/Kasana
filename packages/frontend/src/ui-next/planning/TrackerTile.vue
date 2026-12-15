<script setup lang="ts">
import {computed} from 'vue';
import {useI18n} from 'vue-i18n';
import {ArrowUpRightIcon} from '@lucide/vue';
import {TRACKER_LIMIT_KINDS,TRACKER_STATUSES,type TrackerModel,type TrackerStatsResponse} from '@bt/shared/types';
import {useFormatCurrency} from '@/composable';
import {useTrackerAccess} from '@/composable/use-tracker-access';
import {ROUTES_NAMES} from '@/routes/constants';
import {formatDateRange,getTrackerStatusLabel,getTrackerTimeStatus,shouldSuggestArchive} from '@/pages/trackers/tracker-time-status';
import {utilizationClasses} from '@/pages/trackers/utilization-classes';
import CategoryChips from '@/pages/trackers/components/category-chips.vue';
import TrackerLogo from '@/pages/trackers/components/tracker-logo.vue';
import TrackerRowMenu from '@/pages/trackers/components/tracker-row-menu.vue';
import NxMetricTile from '../foundation/NxMetricTile.vue';
import NxAction from '../foundation/NxAction.vue';
import NxProgress from '../foundation/NxProgress.vue';
const props=defineProps<{tracker:TrackerModel;stats:TrackerStatsResponse['summary']|null;isStatsLoading:boolean;isStatsError:boolean}>();
const emit=defineEmits<{'suggest-archive':[]}>();
const {t}=useI18n();
const {formatShortBaseCurrency}=useFormatCurrency();
const {canManage}=useTrackerAccess(()=>props.tracker);
const rate=computed(()=>props.tracker.limitAmount&&props.stats?props.stats.utilizationRate:null);
const tone=computed(()=>utilizationClasses({rate:rate.value??0,tracker:props.tracker}));
const timeStatus=computed(()=>props.tracker.status===TRACKER_STATUSES.archived?null:getTrackerTimeStatus({startDate:props.tracker.startDate,endDate:props.tracker.endDate}));
const statusText=computed(()=>{const label=timeStatus.value&&getTrackerStatusLabel({status:timeStatus.value});return label?t(label.key,label.params??{}):null;});
const dates=computed(()=>formatDateRange({from:props.tracker.startDate,to:props.tracker.endDate}));
const ruleChips=computed(()=>[...(props.tracker.categories??[]),...(props.tracker.tags??[])]);
const utilizationLabel=computed(()=>t(props.tracker.limitKind===TRACKER_LIMIT_KINDS.spending?'budgets.list.used':'budgets.list.earned'));
const suggestArchive=computed(()=>canManage.value&&shouldSuggestArchive({tracker:props.tracker}));
</script>
<template>
  <NxMetricTile data-ui-next-tracker :data-tracker-id="tracker.id">
    <template #head>
      <TrackerLogo :tracker="tracker" class="tracker-logo"/>
      <div class="tracker-name">
        <RouterLink :to="{name:ROUTES_NAMES.plannedTrackerDetails,params:{id:tracker.id}}" class="tracker-link">{{tracker.name}} <ArrowUpRightIcon :size="15" :stroke-width="1.15" aria-hidden="true"/></RouterLink>
        <p>{{ dates }}</p>
        <span v-if="tracker.rulesEnabled" class="auto-label">{{ $t('budgets.list.row.auto') }}</span>
      </div>
      <TrackerRowMenu :tracker="tracker"/>
    </template>
    <div class="tracker-amount">
      <span>{{utilizationLabel}}</span>
      <div v-if="isStatsLoading" class="tracker-placeholder" aria-busy="true"/>
      <strong v-else-if="stats" :class="stats.balance>=0?'text-app-income-color':'text-app-expense-color'">{{formatShortBaseCurrency({amount:stats.balance})}}</strong>
      <strong v-else>—</strong>
      <p v-if="stats">{{ $t('budgets.list.row.transactions',{count:stats.transactionsCount},stats.transactionsCount) }}</p>
      <p v-else-if="isStatsError">{{ $t('budgets.list.loadError') }}</p>
      <p v-if="!tracker.limitAmount">{{ $t('budgets.list.row.noLimit') }}</p>
    </div>
    <NxProgress v-if="rate!==null" :value="Math.round(rate)" :label="utilizationLabel" :color-class="tone.text"/>
    <template #context>
      <NxAction v-if="suggestArchive" tone="quiet" @click="emit('suggest-archive')">{{ $t('budgets.list.row.archiveSuggestion') }}</NxAction>
      <span v-else-if="statusText">{{statusText}}</span>
      <CategoryChips v-if="tracker.rulesEnabled&&ruleChips.length" :items="ruleChips"/>
    </template>
  </NxMetricTile>
</template>
<style scoped>
.tracker-logo{width:42px;height:42px;flex:none;border-radius:13px;}
.tracker-name{min-width:0;flex:1;}
.tracker-link{font-weight:600;font-size:var(--nx-type-body);line-height:1.4;color:var(--nx-ink);overflow-wrap:anywhere;text-decoration:none;}
.tracker-link svg{display:inline;vertical-align:middle;color:var(--nx-muted);}
p,.tracker-amount>span{font-size:var(--nx-type-caption);color:var(--nx-muted);margin:4px 0 0;line-height:1.5;}
.auto-label{font-size:11px;color:var(--primary-text);display:inline-block;margin-top:5px;}
.tracker-amount{min-width:0;}
strong{display:block;font-size:var(--nx-type-metric);font-weight:600;letter-spacing:-.055em;font-variant-numeric:tabular-nums;overflow-wrap:anywhere;line-height:1.2;margin-top:5px;}
.tracker-placeholder{background:var(--muted);border-radius:9px;width:100px;height:30px;margin-block:7px;}
</style>
