<script setup lang="ts">
import {computed,ref,watch} from 'vue';
import {useRoute} from 'vue-router';
import {storeToRefs} from 'pinia';
import {useIsFetching} from '@tanstack/vue-query';
import {isSameDay,isValid,parseISO} from 'date-fns';
import {kProvider} from 'konsta/vue';
import {SlidersHorizontalIcon} from '@lucide/vue';
import {useUserSettings} from '@/composable/data-queries/user-settings';
import {getPayPeriod} from '@/composable/use-period-navigation';
import {useAccountsStore} from '@/stores/accounts';
import DashboardOnboarding from '@/components/widgets/dashboard-onboarding.vue';
import RecoveryMethodBanner from '@/components/banners/recovery-method-banner.vue';
import PeriodSelector from '@/pages/dashboard/components/period-selector.vue';
import type {Period} from '@/pages/dashboard/types';
import DashboardWorkspace from './DashboardWorkspace.vue';
import NxAction from '../foundation/NxAction.vue';
import '../foundation/theme.css';
const route=useRoute();
const {accounts,isAccountsFetched,isAccountsError}=storeToRefs(useAccountsStore());
const hasNoAccounts=computed(()=>isAccountsFetched.value&&!isAccountsError.value&&(accounts.value?.length??0)===0);
const {data:settings}=useUserSettings();
const payday=computed(()=>settings.value?.payday??1);
function initial():Period{const {from,to}=route.query;if(typeof from==='string'&&typeof to==='string'){const start=parseISO(from),end=parseISO(to);if(isValid(start)&&isValid(end)&&start<=end)return {from:start,to:end};}return getPayPeriod({date:new Date(),payday:payday.value});}
const period=ref<Period>(initial());
watch(payday,(n,o)=>{const old=getPayPeriod({date:new Date(),payday:o});if(isSameDay(period.value.from,old.from)&&isSameDay(period.value.to,old.to))period.value=getPayPeriod({date:new Date(),payday:n});});
const pending=useIsFetching({predicate:q=>q.isActive()&&q.queryKey.some(k=>typeof k==='string'&&k.startsWith('widget-'))});
const workspace=ref<InstanceType<typeof DashboardWorkspace>|null>(null);
const editing=computed(()=>workspace.value?.isEditMode??false);
defineOptions({name:'page-dashboard'});
</script>
<template>
 <kProvider theme="ios" dark>
  <main class="ui-next nx-dashboard" data-ui-next-page="dashboard" :data-sidebar-swipe-zone="!editing?'':undefined">
   <header class="nx-dashboard-header">
    <h1 class="nx-mobile-duplicate-title">{{ $t('navigation.dashboard') }}</h1>
    <div v-if="!hasNoAccounts" class="nx-period" data-testid="dashboard-period-bar">
     <PeriodSelector class="nx-period-control" v-model="period" :payday="payday" :inert="editing"/>
     <span v-if="pending" role="status" class="nx-loading">{{ $t('dashboard.periodSelector.loadingPeriod') }}</span>
    </div>
    <div v-if="!hasNoAccounts" class="nx-dashboard-actions">
     <NxAction v-if="!editing" tone="quiet" :aria-label="$t('dashboard.editMode.customize')" @click="workspace?.enterEditMode()"><SlidersHorizontalIcon :size="20" :stroke-width="1.15"/><span class="nx-customize-label">{{ $t('dashboard.editMode.customize') }}</span></NxAction>
     <template v-else><NxAction tone="quiet" @click="workspace?.cancelEdit()">{{ $t('common.actions.cancel') }}</NxAction><NxAction @click="workspace?.saveLayout()">{{ $t('common.actions.done') }}</NxAction></template>
    </div>
   </header>
   <DashboardOnboarding v-if="hasNoAccounts"/>
   <template v-else>
    <DashboardWorkspace ref="workspace" :current-period="period" :aria-busy="pending>0"/>
    <RecoveryMethodBanner/>
   </template>
  </main>
 </kProvider>
</template>
<style scoped>
.nx-dashboard{container-type:inline-size;max-width:1320px;margin-inline:auto;display:grid;align-content:start;gap:20px;padding:24px clamp(16px,3vw,36px) 24px;min-width:0;}
.nx-dashboard-header{display:flex;justify-content:space-between;align-items:end;gap:12px;flex-wrap:wrap;}
.nx-kicker{font-size:12px;color:var(--nx-muted);font-weight:500;letter-spacing:.09em;text-transform:uppercase;margin:0 0 5px;}
h1{font-size:clamp(28px,4vw,36px);line-height:1.2;letter-spacing:-.055em;font-weight:600;margin:0;}
.nx-dashboard-actions{display:flex;gap:6px;align-items:center;}
.nx-period{position:relative;display:flex;align-items:center;gap:10px;min-width:0;flex-wrap:wrap;width:clamp(260px,30vw,440px);}
.nx-period>:first-child{width:min(100%,440px);min-width:0;position:relative;background:var(--card);border-radius:16px;}
.nx-loading{font-size:12px;color:var(--nx-muted);}
@media(max-width:767px){.nx-dashboard{padding:4px 12px 18px;gap:12px}.nx-dashboard-header{display:grid;grid-template-columns:auto minmax(0,1fr) auto;align-items:center;gap:5px;position:sticky;top:var(--header-height,48px);z-index:20;background:var(--background);padding:3px 0}.nx-dashboard-header h1{font-size:18px;letter-spacing:-.035em}.nx-period{min-width:0;width:100%}.nx-period>:first-child{width:100%;border-radius:999px}.nx-period :deep(button){font-size:11px;min-height:40px}.nx-period :deep(button.size-11){width:32px;height:40px}.nx-dashboard-actions :deep(.nx-action){min-width:44px;padding:6px;min-height:44px}.nx-customize-label{display:none}.nx-loading{position:absolute;bottom:-10px;left:8px;font-size:9px;pointer-events:none}.nx-dashboard-header:has([aria-busy=true]){opacity:.9}}
</style>
