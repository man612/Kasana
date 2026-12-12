<script setup lang="ts">
import Button from '@/components/lib/ui/button/Button.vue';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { SUBSCRIPTION_PERIOD_STATUSES, type SubscriptionPeriodModel } from '@bt/shared/types';
import { CheckIcon, LinkIcon, SkipForwardIcon, Trash2Icon, UndoIcon, UnlinkIcon } from '@lucide/vue';
import { format, parseISO } from 'date-fns';

import type { useSubscriptionPeriodPresentation } from '../use-subscription-period-presentation';

type PeriodPresentation = ReturnType<typeof useSubscriptionPeriodPresentation>;
type PeriodRules = Pick<
  PeriodPresentation,
  'getDaysUntilDue' | 'effectivePeriodStatus' | 'getStatusBadge' | 'isStatusActionable' | 'isStatusRevertable'
>;

defineProps<{
  view: {
    installmentProgress: PeriodPresentation['installmentProgress']['value'];
    currentPeriodStatus: PeriodPresentation['currentPeriodStatus']['value'];
    periodGroups: PeriodPresentation['periodGroups']['value'];
    upcomingPeriod: SubscriptionPeriodModel | null;
    hasPeriods: boolean;
    isScheduled: boolean;
    isInstallment: boolean;
    isCompleted: boolean;
  };
  rules: PeriodRules;
  isPeriodActionPending: boolean;
  isOpeningTransaction: boolean;
}>();

// This view sends only intent and never owns the subscription or writes.
const emit = defineEmits<{
  pay: [periodId: SubscriptionPeriodModel['id']];
  skip: [periodId: SubscriptionPeriodModel['id']];
  unlink: [periodId: SubscriptionPeriodModel['id']];
  revert: [period: SubscriptionPeriodModel];
  'open-transaction': [transactionId: NonNullable<SubscriptionPeriodModel['transactionId']>];
}>();
</script>

<template>
  <!-- Installment / capped-plan progress -->
  <div v-if="view.installmentProgress" class="border-border mb-6 rounded-lg border p-4">
    <div class="flex flex-wrap items-center justify-between gap-2">
      <p class="text-muted-foreground text-xs font-medium uppercase">
        {{
          view.isInstallment
            ? $t('planned.subscriptions.progress.title')
            : $t('planned.subscriptions.progress.titleGeneric')
        }}
      </p>
      <p class="text-sm font-medium">
        {{
          $t('planned.subscriptions.progress.paidOfTotal', {
            paid: view.installmentProgress.paid,
            total: view.installmentProgress.total,
          })
        }}
      </p>
    </div>
    <div class="bg-muted mt-2 h-2 w-full overflow-hidden rounded-full">
      <div
        class="h-full rounded-full transition-all"
        :class="view.isCompleted ? 'bg-success-text' : 'bg-primary'"
        :style="{ width: `${view.installmentProgress.percent}%` }"
      />
    </div>
    <div class="text-muted-foreground mt-2 flex flex-wrap items-center justify-between gap-2 text-xs">
      <span v-if="view.isCompleted">{{ $t('planned.subscriptions.progress.completedNote') }}</span>
      <span v-else>{{
        $t('planned.subscriptions.progress.remaining', { count: view.installmentProgress.remaining })
      }}</span>
      <span v-if="view.installmentProgress.remainingTotal && !view.isCompleted">
        {{ $t('planned.subscriptions.progress.remainingTotal', { amount: view.installmentProgress.remainingTotal }) }}
      </span>
    </div>
  </div>

  <!-- Next Due (scheduled subscriptions only) -->
  <div v-if="view.isScheduled && view.upcomingPeriod" class="bg-card mb-6 rounded-lg border p-4">
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <p class="text-muted-foreground text-xs font-medium uppercase">
          {{ $t('planned.subscriptions.periods.nextDue') }}
        </p>
        <p class="mt-0.5 text-sm font-medium">
          {{ format(parseISO(view.upcomingPeriod.dueDate), 'MMM d, yyyy') }}
        </p>
        <p
          :class="[
            'text-xs',
            view.currentPeriodStatus === SUBSCRIPTION_PERIOD_STATUSES.overdue
              ? 'text-destructive-text'
              : 'text-muted-foreground',
          ]"
        >
          <template v-if="view.currentPeriodStatus === SUBSCRIPTION_PERIOD_STATUSES.overdue">
            {{ $t('planned.subscriptions.periods.overdueBadge') }}
          </template>
          <template v-else-if="rules.getDaysUntilDue({ dueDate: view.upcomingPeriod.dueDate }) !== null">
            {{
              $t('planned.subscriptions.periods.inDays', {
                count: rules.getDaysUntilDue({ dueDate: view.upcomingPeriod.dueDate })!,
              })
            }}
          </template>
        </p>
      </div>
      <div class="flex items-center gap-2">
        <DesktopOnlyTooltip :content="$t('planned.subscriptions.periods.tooltips.skip')">
          <Button
            variant="ghost"
            size="sm"
            :disabled="isPeriodActionPending"
            @click="emit('skip', view.upcomingPeriod.id)"
          >
            <SkipForwardIcon class="size-4" />
            {{ $t('planned.subscriptions.periods.actions.skip') }}
          </Button>
        </DesktopOnlyTooltip>
        <Button
          variant="soft-success"
          size="sm"
          :disabled="isPeriodActionPending"
          @click="emit('pay', view.upcomingPeriod.id)"
        >
          <CheckIcon class="size-4" />
          {{ $t('planned.subscriptions.periods.actions.markPaid') }}
        </Button>
      </div>
    </div>
  </div>

  <!-- Payment History (scheduled subscriptions only) -->
  <template v-if="view.isScheduled">
    <div class="mb-4">
      <h2 class="text-muted-foreground mb-3 text-sm font-medium tracking-wide uppercase">
        {{ $t('planned.subscriptions.periods.paymentHistory') }}
      </h2>

      <div v-if="!view.hasPeriods" class="text-muted-foreground py-8 text-center text-sm">
        {{ $t('planned.subscriptions.periods.noPaymentPeriods') }}
      </div>

      <div v-for="[monthKey, monthPeriods] in view.periodGroups" :key="monthKey" class="mb-4">
        <h3 class="text-muted-foreground mb-2 text-xs font-medium">
          {{ format(parseISO(monthKey + '-01'), 'MMMM yyyy') }}
        </h3>
        <div class="grid gap-2">
          <div
            v-for="period in monthPeriods"
            :key="period.id"
            class="bg-card flex items-center justify-between rounded-lg border p-3"
          >
            <div class="flex items-center gap-3">
              <span
                :class="[
                  'inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium',
                  rules.getStatusBadge({ status: rules.effectivePeriodStatus({ period }) }).class,
                ]"
              >
                {{ rules.getStatusBadge({ status: rules.effectivePeriodStatus({ period }) }).label }}
              </span>
              <div>
                <p class="text-sm font-medium">
                  {{ $t('planned.subscriptions.periods.dueOn', { date: period.dueDate }) }}
                </p>
                <p v-if="period.paidAt" class="text-muted-foreground text-xs">
                  {{ $t('planned.subscriptions.periods.paidAt', { date: format(new Date(period.paidAt), 'PP') }) }}
                </p>
                <p
                  v-if="period.transactionId && period.transactionInTrash"
                  class="text-muted-foreground flex items-center gap-1 text-xs"
                >
                  <Trash2Icon class="size-3" />
                  {{ $t('planned.subscriptions.periods.paymentInTrash') }}
                </p>
                <Button
                  v-else-if="period.transactionId"
                  type="button"
                  variant="link"
                  size="sm"
                  class="h-auto p-0 text-xs"
                  :disabled="isOpeningTransaction"
                  @click="emit('open-transaction', period.transactionId)"
                >
                  <LinkIcon class="size-3" />
                  {{ $t('planned.subscriptions.periods.viewTransaction') }}
                </Button>
                <p v-if="period.notes" class="text-muted-foreground text-xs italic">
                  {{ period.notes }}
                </p>
              </div>
            </div>

            <div class="flex items-center gap-1">
              <DesktopOnlyTooltip
                v-if="rules.isStatusActionable({ status: period.status })"
                :content="$t('planned.subscriptions.periods.tooltips.markAsPaid')"
              >
                <Button
                  variant="soft-success"
                  size="sm"
                  :disabled="isPeriodActionPending"
                  @click="emit('pay', period.id)"
                >
                  <CheckIcon class="size-4" />
                </Button>
              </DesktopOnlyTooltip>
              <DesktopOnlyTooltip
                v-if="rules.isStatusActionable({ status: period.status })"
                :content="$t('planned.subscriptions.periods.tooltips.skip')"
              >
                <Button variant="ghost" size="sm" :disabled="isPeriodActionPending" @click="emit('skip', period.id)">
                  <SkipForwardIcon class="size-4" />
                </Button>
              </DesktopOnlyTooltip>
              <DesktopOnlyTooltip
                v-if="period.transactionId"
                :content="$t('planned.subscriptions.periods.tooltips.unlinkTransaction')"
              >
                <Button variant="ghost" size="sm" :disabled="isPeriodActionPending" @click="emit('unlink', period.id)">
                  <UnlinkIcon class="size-4" />
                </Button>
              </DesktopOnlyTooltip>
              <DesktopOnlyTooltip
                v-if="rules.isStatusRevertable({ status: period.status })"
                :content="$t('planned.subscriptions.periods.tooltips.revert')"
              >
                <Button variant="ghost" size="sm" :disabled="isPeriodActionPending" @click="emit('revert', period)">
                  <UndoIcon class="size-4" />
                </Button>
              </DesktopOnlyTooltip>
            </div>
          </div>
        </div>
      </div>
    </div>
  </template>
</template>
