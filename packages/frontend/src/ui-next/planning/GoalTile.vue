<script setup lang="ts">
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { storeToRefs } from 'pinia';
import { ArrowUpRightIcon } from '@lucide/vue';
import type { GoalModel } from '@bt/shared/types';
import { FULL_SHARE } from '@bt/shared/goals/goal-math';
import { useAccountsStore } from '@/stores/accounts';
import { useFormatCurrency } from '@/composable';
import { useDateLocale } from '@/composable/use-date-locale';
import { ROUTES_NAMES } from '@/routes/constants';
import GoalLogo from '@/pages/goals/components/goal-logo.vue';
import GoalRowMenu from '@/pages/goals/components/goal-row-menu.vue';
import { useGoalStatusText } from '@/pages/goals/composables/use-goal-status-text';
import { GOAL_DISPLAY_TONES, formatGoalLinkLabel, getGoalDisplayKind, getGoalProgress, toGoalCurrency } from '@/pages/goals/helpers';
import NxMetricTile from '../foundation/NxMetricTile.vue';
import NxProgress from '../foundation/NxProgress.vue';
const props=defineProps<{goal:GoalModel;canWrite:boolean}>();
const emit=defineEmits<{edit:[]}>();
const {t}=useI18n();
const {format}=useDateLocale();
const {formatWholeOrCompactAmount}=useFormatCurrency();
const {accountsRecord}=storeToRefs(useAccountsStore());
const {statusText,targetDateText}=useGoalStatusText();
const kind=computed(()=>getGoalDisplayKind({goal:props.goal}));
const tone=computed(()=>GOAL_DISPLAY_TONES[kind.value]);
const progress=computed(()=>getGoalProgress({goal:props.goal}));
const money=(amount:number)=>formatWholeOrCompactAmount({amount,currencyCode:props.goal.currencyCode});
const accountLabel=computed(()=>{
 const names=props.goal.accounts.flatMap(share=>{
  const a=accountsRecord.value[share.accountId];if(!a)return [];
  if(share.fixedAmount!==null)return [t('goals.list.row.accountFixed',{name:a.name,amount:formatGoalLinkLabel({share,currencyCode:a.currencyCode,formatAmount:formatWholeOrCompactAmount})})];
  return [share.sharePercent!==null&&share.sharePercent<FULL_SHARE?t('goals.list.row.accountShare',{name:a.name,share:share.sharePercent}):a.name];
 });
 return names.length===props.goal.accounts.length?names.join(' · '):t('goals.details.accounts.count',{count:props.goal.accounts.length},props.goal.accounts.length);
});
const timing=computed(()=>props.goal.achievedAt&&kind.value==='reached'?t('goals.list.row.reachedOn',{date:format(new Date(props.goal.achievedAt),'d MMM yyyy')}):targetDateText(props.goal));
const needed=computed(()=>{
 const i=props.goal.insights;
 return i?.neededMonthly&&kind.value!=='reached'&&props.goal.status!=='archived'?t('goals.list.row.neededMonthly',{amount:money(toGoalCurrency({amount:i.neededMonthly,insights:i}))}):null;
});
</script>
<template>
  <NxMetricTile :data-goal-id="goal.id" data-ui-next-goal data-lajur-goal-bento>
    <template #head>
      <GoalLogo :goal="goal" class="tile-logo"/>
      <div class="tile-name"><h3><RouterLink :to="{name:ROUTES_NAMES.goalDetails,params:{goalId:goal.id}}" class="tile-title">{{ goal.name }} <ArrowUpRightIcon :size="15" :stroke-width="1.15" aria-hidden="true"/></RouterLink></h3><p>{{ accountLabel || timing }}</p></div>
      <GoalRowMenu v-if="canWrite" :goal="goal" class="tile-menu" @edit="emit('edit')"/>
    </template>
      <div class="tile-values">
        <span class="tile-label">{{ $t('goals.list.row.saved') }}</span>
        <strong>{{ progress ? money(progress.saved) : '—' }}</strong>
        <p>{{ $t('goals.list.row.ofTarget',{amount:money(goal.targetAmount)}) }}</p>
      </div>
      <NxProgress v-if="progress" :value="progress.percent" :label="$t('goals.list.row.saved')" :color-class="tone.textClass"/>
    <template #context>
      <span :class="tone.textClass" class="tile-status">{{ statusText({goal}) }}</span>
      <span>{{ timing }}</span>
      <span v-if="needed">{{ needed }}</span>
    </template>
  </NxMetricTile>
</template>
<style scoped>
.goal-tile{display:flex;flex-direction:column;gap:19px;padding:18px;min-height:254px;}
.tile-top{display:flex;align-items:flex-start;gap:10px;}
.tile-logo{width:42px;height:42px;flex:none;border-radius:13px;}
.tile-name{flex:1;min-width:0;}
h3{font-size:var(--nx-type-body);line-height:1.45;font-weight:600;overflow-wrap:anywhere;margin:0;}
p{font-size:var(--nx-type-caption);color:var(--nx-muted);line-height:1.45;margin:3px 0 0;overflow-wrap:anywhere;}
.tile-menu{flex:none;}
.tile-finance{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-block:auto;}
.tile-values{min-width:0;}
.tile-label{font-size:var(--nx-type-caption);color:var(--nx-muted);}
strong{display:block;font-size:var(--nx-type-metric);letter-spacing:-.055em;font-weight:600;font-variant-numeric:tabular-nums;line-height:1.2;margin-top:6px;overflow-wrap:anywhere;}
.tile-context{display:flex;flex-wrap:wrap;gap:4px 10px;font-size:var(--nx-type-caption);color:var(--nx-muted);}
.tile-status{font-weight:600;}
.tile-link{display:flex;align-items:center;justify-content:space-between;gap:8px;border-top:1px solid color-mix(in srgb,var(--nx-ink) 10%,transparent);padding-top:12px;font-size:13px;color:var(--nx-ink);text-decoration:none;font-weight:500;min-height:36px;}
.tile-link svg{flex:none;transition:transform 220ms var(--nx-ease);}
.tile-link:hover svg{transform:translate(2px,-2px);}
.tile-title{color:var(--nx-ink);text-decoration:none;} .tile-title svg{display:inline;vertical-align:middle;color:var(--nx-muted);}
</style>
