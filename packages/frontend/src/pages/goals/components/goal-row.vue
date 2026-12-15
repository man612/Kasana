<script setup lang="ts">
import { useFormatCurrency } from '@/composable';
import { useDateLocale } from '@/composable/use-date-locale';
import { cn } from '@/lib/utils';
import { ROUTES_NAMES } from '@/routes/constants';
import { useAccountsStore } from '@/stores/accounts';
import { FULL_SHARE } from '@bt/shared/goals/goal-math';
import type { GoalModel } from '@bt/shared/types';
import { compact } from 'lodash-es';
import { storeToRefs } from 'pinia';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { useGoalStatusText } from '../composables/use-goal-status-text';
import {
  GOAL_DISPLAY_TONES,
  formatGoalLinkLabel,
  getGoalDisplayKind,
  getGoalProgress,
  toGoalCurrency,
} from '../helpers';
import GoalLogo from './goal-logo.vue';
import GoalProgressBar from './goal-progress-bar.vue';
import GoalRowMenu from './goal-row-menu.vue';

const props = defineProps<{ goal: GoalModel; canWrite: boolean }>();
const emit = defineEmits<{ edit: [] }>();

const { t } = useI18n();
const { format } = useDateLocale();
const { formatWholeOrCompactAmount } = useFormatCurrency();
const { statusText: getStatusText, targetDateText } = useGoalStatusText();
const { accountsRecord } = storeToRefs(useAccountsStore());

const formatAmount = (amount: number) => formatWholeOrCompactAmount({ amount, currencyCode: props.goal.currencyCode });

const kind = computed(() => getGoalDisplayKind({ goal: props.goal }));
const tone = computed(() => GOAL_DISPLAY_TONES[kind.value]);
const progress = computed(() => getGoalProgress({ goal: props.goal }));
const isArchived = computed(() => props.goal.status === 'archived');

const statusText = computed(() => getStatusText({ goal: props.goal }));

const accountsText = computed(() => {
  const { accounts } = props.goal;
  const names = accounts.flatMap((share) => {
    const account = accountsRecord.value[share.accountId];
    if (!account) return [];
    const { name } = account;
    if (share.fixedAmount !== null) {
      const amount = formatGoalLinkLabel({
        share,
        currencyCode: account.currencyCode,
        formatAmount: formatWholeOrCompactAmount,
      });
      return [t('goals.list.row.accountFixed', { name, amount })];
    }
    const { sharePercent } = share;
    return [sharePercent! < FULL_SHARE ? t('goals.list.row.accountShare', { name, share: sharePercent }) : name];
  });
  if (names.length === accounts.length) return names.join(' · ');
  return t('goals.details.accounts.count', { count: accounts.length }, accounts.length);
});

const timingText = computed(() =>
  props.goal.achievedAt && kind.value === 'reached'
    ? t('goals.list.row.reachedOn', { date: format(new Date(props.goal.achievedAt), 'd MMM yyyy') })
    : targetDateText(props.goal),
);

const neededText = computed(() => {
  const insights = props.goal.insights;
  if (!insights?.neededMonthly || kind.value === 'reached' || isArchived.value) return null;
  return t('goals.list.row.neededMonthly', {
    amount: formatAmount(toGoalCurrency({ amount: insights.neededMonthly, insights })),
  });
});

const desktopCaption = computed(() => compact([accountsText.value, timingText.value, neededText.value]).join(' · '));


const showStatusPill = computed(() => kind.value !== 'reached' && !isArchived.value);
</script>

<template>
  <article
    :class="cn('bg-card border-border relative flex min-w-0 flex-col gap-5 rounded-2xl border p-4 transition-colors hover:border-foreground/30 has-[a:focus-visible]:ring-2 has-[a:focus-visible]:ring-ring', isArchived && 'opacity-60')"
    data-lajur-goal-bento
  >
    <div class="flex items-start gap-3">
      <GoalLogo :goal="goal" class="size-11 shrink-0 rounded-xl" />
      <div class="min-w-0 flex-1">
        <RouterLink
          :to="{ name: ROUTES_NAMES.goalDetails, params: { goalId: goal.id } }"
          class="block break-words text-base font-semibold outline-none after:absolute after:inset-0 after:rounded-2xl"
        >
          {{ goal.name }}
        </RouterLink>
        <p class="text-muted-foreground mt-1 text-xs leading-relaxed">{{ desktopCaption }}</p>
      </div>
      <GoalRowMenu v-if="canWrite" :goal="goal" class="relative z-10 shrink-0" @edit="emit('edit')" />
    </div>

    <div class="mt-auto grid gap-3">
      <div class="flex flex-wrap items-end justify-between gap-2">
        <div class="min-w-0">
          <div class="text-muted-foreground text-xs">{{ $t('goals.list.row.saved') }}</div>
          <div class="break-words text-2xl leading-tight font-semibold tabular-nums">{{ progress ? formatAmount(progress.saved) : '-' }}</div>
          <div class="text-muted-foreground mt-1 text-xs tabular-nums">{{ $t('goals.list.row.ofTarget', { amount: formatAmount(goal.targetAmount) }) }}</div>
        </div>
        <span v-if="progress" :class="cn('text-lg font-semibold tabular-nums', tone.textClass)">{{ progress.percent }}%</span>
      </div>
      <GoalProgressBar v-if="progress" :percent="progress.percent" :bar-class="tone.barClass" :aria-label="$t('goals.list.row.saved')" class="h-2" />
      <div class="min-h-5">
        <span v-if="showStatusPill" :class="cn('inline-flex rounded-full px-2.5 py-1 text-xs font-medium', tone.pillClass)">{{ statusText }}</span>
        <span v-else class="text-muted-foreground text-xs">{{ kind === 'reached' ? timingText : statusText }}</span>
      </div>
    </div>
  </article>
</template>
