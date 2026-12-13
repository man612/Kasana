import type { SubscriptionDetail } from '@/api/subscriptions';
import type { useFormatCurrency } from '@/composable/formatters';
import { SUBSCRIPTION_PERIOD_STATUSES, SUBSCRIPTION_TYPES, type SubscriptionPeriodModel } from '@bt/shared/types';
import { computed, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import { daysUntilDue, hasUpcomingDue } from './subscription-due-status';

export function useSubscriptionPeriodPresentation({
  subscription,
  now,
  t,
  formatAmountByCurrencyCode,
}: {
  subscription: Readonly<Ref<SubscriptionDetail | undefined>>;
  now: Readonly<Ref<Date>>;
  t: ReturnType<typeof useI18n>['t'];
  formatAmountByCurrencyCode: ReturnType<typeof useFormatCurrency>['formatAmountByCurrencyCode'];
}) {
  // --- Scheduled payment engine (only for subscriptions that have a dueDate / periods) ---

  /**
   * A subscription is "scheduled" when the backend has generated periods for it.
   * This happens only when a dueDate has been set; detection-only subscriptions
   * (no dueDate) will always have an empty periods array.
   */
  const isScheduled = computed(() => (subscription.value?.periods?.length ?? 0) > 0);

  const periods = computed(() => subscription.value?.periods ?? []);

  const isInstallment = computed(() => subscription.value?.type === SUBSCRIPTION_TYPES.installment);

  // A finished installment (completedAt set) reads as "Completed", distinct from a
  // manually paused subscription. Both carry isActive=false.
  const isCompleted = computed(() => subscription.value?.completedAt != null);

  /**
   * Paid-vs-total progress for any capped plan (maxOccurrences set). `remaining` is
   * the count still to pay; `remainingTotal` multiplies it by the expected amount
   * (null for variable-amount plans). Null when the plan has no cap.
   */
  const installmentProgress = computed(() => {
    const sub = subscription.value;
    if (!sub || sub.maxOccurrences == null) return null;

    const total = sub.maxOccurrences;
    const paid = periods.value.filter((p) => p.status === SUBSCRIPTION_PERIOD_STATUSES.paid).length;
    const remaining = Math.max(0, total - paid);
    // A completed installment has consumed its whole schedule (every period paid OR
    // skipped), so the bar is full even when some periods were skipped not paid.
    const percent = isCompleted.value ? 100 : total > 0 ? Math.min(100, Math.round((paid / total) * 100)) : 0;
    const remainingTotal =
      sub.expectedAmount != null && sub.expectedCurrencyCode != null
        ? formatAmountByCurrencyCode(remaining * sub.expectedAmount, sub.expectedCurrencyCode)
        : null;

    return { total, paid, remaining, percent, remainingTotal };
  });

  /** The earliest upcoming or overdue period – the one the user acts on next. */
  const currentPeriod = computed(() => {
    return (
      periods.value.find(
        (p) => p.status === SUBSCRIPTION_PERIOD_STATUSES.upcoming || p.status === SUBSCRIPTION_PERIOD_STATUSES.overdue,
      ) ?? null
    );
  });

  /** A paused or already-ended subscription has no upcoming payment to show or act on. */
  const upcomingPeriod = computed(() => {
    const period = currentPeriod.value;
    if (!period || !subscription.value) return null;
    return hasUpcomingDue({ subscription: subscription.value, dueDate: period.dueDate }) ? period : null;
  });

  /** Bring upcoming labels up to date without changing the stored action status. */
  function statusForDisplay(status: SubscriptionPeriodModel['status'], days: number | null) {
    return status === SUBSCRIPTION_PERIOD_STATUSES.upcoming && days !== null && days < 0
      ? SUBSCRIPTION_PERIOD_STATUSES.overdue
      : status;
  }

  function groupPeriodsByMonth(periodsList: SubscriptionPeriodModel[]) {
    const groups: Record<string, SubscriptionPeriodModel[]> = {};
    for (const p of periodsList) {
      const key = p.dueDate.substring(0, 7); // "YYYY-MM"
      if (!groups[key]) groups[key] = [];
      groups[key]!.push(p);
    }
    return Object.entries(groups).sort(([a], [b]) => b.localeCompare(a));
  }

  const periodGroups = computed(() => groupPeriodsByMonth(periods.value));

  function getStatusBadge({ status }: { status: string }): { label: string; class: string } {
    switch (status) {
      case SUBSCRIPTION_PERIOD_STATUSES.paid:
        return {
          label: t('planned.subscriptions.periods.status.paid'),
          class: 'bg-success-text/20 text-success-text',
        };
      case SUBSCRIPTION_PERIOD_STATUSES.overdue:
        return {
          label: t('planned.subscriptions.periods.status.overdue'),
          class: 'bg-destructive/10 text-destructive-text',
        };
      case SUBSCRIPTION_PERIOD_STATUSES.skipped:
        return {
          label: t('planned.subscriptions.periods.status.skipped'),
          class: 'bg-muted text-muted-foreground',
        };
      case SUBSCRIPTION_PERIOD_STATUSES.upcoming:
        return {
          label: t('planned.subscriptions.periods.status.upcoming'),
          class: 'border border-border text-foreground',
        };
      default:
        return { label: status, class: 'border border-border text-foreground' };
    }
  }

  const nextDue = computed(() => {
    const period = upcomingPeriod.value;
    if (!period) return null;
    const days = daysUntilDue({ dueDate: period.dueDate, now: now.value });
    return {
      period,
      days,
      isOverdue: statusForDisplay(period.status, days) === SUBSCRIPTION_PERIOD_STATUSES.overdue,
    };
  });

  const history = computed(() =>
    periodGroups.value.map(([monthKey, rows]) => ({
      monthKey,
      rows: rows.map((period) => {
        const { status, dueDate } = period;
        const days = daysUntilDue({ dueDate, now: now.value });
        return {
          period,
          badge: getStatusBadge({ status: statusForDisplay(status, days) }),
          // Action visibility follows the stored status, not the clock-adjusted label.
          canPayOrSkip:
            status === SUBSCRIPTION_PERIOD_STATUSES.upcoming || status === SUBSCRIPTION_PERIOD_STATUSES.overdue,
          canRevert: status === SUBSCRIPTION_PERIOD_STATUSES.paid || status === SUBSCRIPTION_PERIOD_STATUSES.skipped,
        };
      }),
    })),
  );

  const timeline = computed(() => ({
    installmentProgress: installmentProgress.value,
    isCompleted: isCompleted.value,
    isInstallment: isInstallment.value,
    isScheduled: isScheduled.value,
    hasPeriods: periods.value.length > 0,
    nextDue: nextDue.value,
    history: history.value,
  }));

  return { isCompleted, timeline };
}

export type SubscriptionPeriodTimelineView = ReturnType<typeof useSubscriptionPeriodPresentation>['timeline']['value'];
