<template>
  <div v-for="row in countRows" :key="row.key" class="flex items-center justify-between gap-3 text-sm">
    <label class="flex items-center gap-2">
      <Switch
        :model-value="row.setting === null || sourceSettings[row.setting]"
        :disabled="row.setting === null"
        @update:model-value="toggle({ setting: row.setting, value: $event })"
      />
      {{ row.label }}
    </label>
    <span class="text-muted-foreground tabular-nums">{{ formatBaseCurrency(row.amount) }}</span>
  </div>
  <p class="text-muted-foreground text-xs">{{ $t('analytics.fire.assumptions.countsHint') }}</p>
  <i18n-t
    v-if="archivedHeld.count > 0"
    keypath="analytics.fire.assumptions.archivedNote"
    :plural="archivedHeld.count"
    tag="p"
    class="text-muted-foreground text-xs"
  >
    <template #count>{{ archivedHeld.count }}</template>
    <template #amount>{{ formatBaseCurrency(archivedHeld.amount) }}</template>
    <template #link>
      <RouterLink :to="{ name: ROUTES_NAMES.accounts }" class="text-primary-text hover:underline">
        {{ $t('analytics.fire.assumptions.archivedNoteLink') }}
      </RouterLink>
    </template>
  </i18n-t>
</template>

<script setup lang="ts">
import { Switch } from '@/components/lib/ui/switch';
import type { FirePlan } from '@/composable/fire/build-fire-plan';
import type { ResolvedFireSettings } from '@/composable/fire/resolve-fire-settings';
import { ROUTES_NAMES } from '@/routes/constants';
import { ACCOUNT_STATUSES, type AccountWithRelinkStatus } from '@bt/shared/types';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

export type FireToggleSource = 'includeVentures' | 'includeVehicles' | 'includeLoans';

const props = defineProps<{
  buckets: FirePlan['inputs']['buckets'];
  accounts: Pick<AccountWithRelinkStatus, 'status' | 'excludeFromStats' | 'refCurrentBalance'>[] | undefined;
  sourceSettings: Pick<ResolvedFireSettings, FireToggleSource>;
  formatBaseCurrency: (value: number) => string;
}>();

const emit = defineEmits<{ 'toggle-source': [intent: { setting: FireToggleSource; value: boolean }] }>();
const { t } = useI18n();

const countRows = computed<{ key: string; label: string; amount: number; setting: FireToggleSource | null }[]>(() => {
  const { buckets } = props;
  return [
    { key: 'accounts', label: t('analytics.fire.assumptions.countsCash'), amount: buckets.accounts, setting: null },
    {
      key: 'portfolios',
      label: t('analytics.fire.assumptions.countsPortfolios'),
      amount: buckets.portfolios,
      setting: null,
    },
    {
      key: 'ventures',
      label: t('analytics.fire.assumptions.countsVentures'),
      amount: buckets.ventures,
      setting: 'includeVentures',
    },
    {
      key: 'vehicles',
      label: t('analytics.fire.assumptions.countsVehicles'),
      amount: buckets.vehicles,
      setting: 'includeVehicles',
    },
    {
      key: 'loans',
      label: t('analytics.fire.assumptions.countsLoans'),
      amount: buckets.loans,
      setting: 'includeLoans',
    },
  ];
});

const archivedHeld = computed(() => {
  const held = (props.accounts ?? []).filter(
    (account) =>
      account.status === ACCOUNT_STATUSES.archived && account.excludeFromStats && account.refCurrentBalance > 0,
  );
  return { count: held.length, amount: held.reduce((total, account) => total + account.refCurrentBalance, 0) };
});

const toggle = ({ setting, value }: { setting: FireToggleSource | null; value: boolean }) => {
  if (setting !== null) emit('toggle-source', { setting, value });
};
</script>
