import {
  type FireMilestone,
  type FirePlan,
  type FireWarning,
  UNREACHABLE_PMT_MONTHS,
} from '@/composable/fire/build-fire-plan';
import { displayProgressPct } from '@/composable/fire/fire-display';
import { monthsToLabel } from '@/composable/fire/fire-math';
import type { FirePace } from '@/composable/fire/fire-pace';
import { paceChip } from '@/composable/fire/fire-pace-display';
import type { ResolvedFireSettings } from '@/composable/fire/resolve-fire-settings';
import type { useFormatCurrency } from '@/composable/formatters';
import type { useDateLocale } from '@/composable/use-date-locale';
import { formatDuration } from '@/js/helpers/format-duration';
import { computed, type Ref } from 'vue';
import type { ComposerTranslation } from 'vue-i18n';

export interface FireMilestoneNode {
  pct: FireMilestone['pct'];
  reached: boolean;
  label: string;
  month: string;
  eta: string | null;
}

interface FireProgressPresentationOptions {
  plan: Readonly<Ref<FirePlan>>;
  pace: Readonly<Ref<FirePace | null>>;
  settings: Readonly<Ref<ResolvedFireSettings>>;
  t: ComposerTranslation;
  format: ReturnType<typeof useDateLocale>['format'];
  compact: ReturnType<typeof useFormatCurrency>['formatCompactBaseCurrency'];
}

/** Formats the already-resolved plan for the widget without owning queries or settings. */
export function useFireProgressPresentation({
  plan,
  pace,
  settings,
  t,
  format,
  compact,
}: FireProgressPresentationOptions) {
  const paceLine = computed(() => {
    const chip = pace.value ? paceChip({ pace: pace.value, t }) : null;
    if (!pace.value || !chip) return null;
    return { ...chip, month: format(pace.value.anchor.date, 'LLL yyyy') };
  });

  const pct = computed(() =>
    Math.min(
      100,
      Math.floor(displayProgressPct({ ratio: plan.value.progress ?? 0, reached: plan.value.status === 'reached' })),
    ),
  );
  const tone = computed<'primary' | 'success' | 'warning'>(() => {
    if (plan.value.status === 'reached') return 'success';
    if (plan.value.status === 'unreachable') return 'warning';
    return 'primary';
  });

  const durationLeft = computed(() =>
    plan.value.eta === null ? '' : formatDuration({ months: plan.value.eta.months, t }),
  );
  const etaParts = computed(() => monthsToLabel({ months: plan.value.eta?.months ?? 0 }));
  const etaMonth = computed(() => (plan.value.eta === null ? '' : format(plan.value.eta.date, 'LLLL yyyy')));
  const age = computed(() =>
    plan.value.eta === null || plan.value.eta.ageAtDate === null ? null : Math.floor(plan.value.eta.ageAtDate),
  );

  const targetName = computed(() => t(`common.fire.targets.${settings.value.targetType}`));

  const ringLabel = computed(() => {
    const type = targetName.value;
    if (plan.value.status === 'reached') return t('widgets.fireProgress.ringLabelReachedFor', { type });
    if (plan.value.status === 'unreachable')
      return t('widgets.fireProgress.ringLabelUnreachableFor', { pct: pct.value, type });
    return t('widgets.fireProgress.ringLabelFor', { pct: pct.value, type, duration: durationLeft.value });
  });

  const nextMilestone = computed(() => {
    const next = plan.value.nextMilestone;
    if (next === null || next.hitMonth === null || next.date === null) return null;
    return {
      pct: next.pct,
      duration: formatDuration({ months: next.hitMonth, t }),
      month: format(next.date, 'LLL yyyy'),
    };
  });
  const reachedMilestones = computed(() => plan.value.milestones.filter((m) => m.reached).length);
  const isCoastReached = computed(() => plan.value.chips.some((c) => c.key === 'coast' && c.status === 'reached'));

  const milestoneMonth = ({ m }: { m: FireMilestone }) => {
    if (m.date !== null) return format(m.date, 'LLL yyyy');
    return m.reached ? t('widgets.fireProgress.reached') : '—';
  };

  const milestoneNodes = computed<FireMilestoneNode[]>(() =>
    plan.value.milestones.map((m) => ({
      pct: m.pct,
      reached: m.reached,
      label: m.pct === 100 ? targetName.value : `${m.pct}%`,
      month: milestoneMonth({ m }),
      eta:
        m.reached || m.hitMonth === null
          ? null
          : t('widgets.fireProgress.milestoneIn', { pct: m.pct, duration: formatDuration({ months: m.hitMonth, t }) }),
    })),
  );

  const segmentFill = ({ index }: { index: number }) => {
    const from = plan.value.milestones[index - 1]?.pct ?? 0;
    const to = plan.value.milestones[index]?.pct ?? 100;
    return Math.min(1, Math.max(0, (pct.value - from) / (to - from)));
  };

  const RETURN_WARNING_KEYS: Partial<Record<FireWarning, string>> = {
    'portfolio-unavailable': 'analytics.fire.callouts.portfolioUnavailable',
    'custom-missing': 'analytics.fire.callouts.customMissing',
  };
  const returnWarning = computed(() => {
    const key = plan.value.warnings.map((w) => RETURN_WARNING_KEYS[w]).find((k) => k !== undefined);
    return key === undefined ? null : t(key);
  });

  const balanceOfTarget = computed(() =>
    plan.value.target === null
      ? ''
      : t('widgets.fireProgress.balanceOfTarget', {
          balance: compact({ amount: plan.value.inputs.balance }),
          target: compact({ amount: plan.value.target }),
        }),
  );
  const milestonesSummary = computed(() =>
    t('widgets.fireProgress.milestonesReached', { n: reachedMilestones.value, total: plan.value.milestones.length }),
  );

  const pmtDuration = computed(() => formatDuration({ months: UNREACHABLE_PMT_MONTHS, t }));

  return {
    paceLine,
    pct,
    tone,
    etaParts,
    etaMonth,
    age,
    targetName,
    ringLabel,
    nextMilestone,
    isCoastReached,
    milestoneNodes,
    segmentFill,
    returnWarning,
    balanceOfTarget,
    milestonesSummary,
    pmtDuration,
  };
}
