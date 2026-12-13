import type { ResolvedFireSettings } from '@/composable/fire/resolve-fire-settings';
import { CUSTOM_INDICATOR_ID, getIndicatorById } from '@/pages/analytics/utils/market-indicators';
import { FIRE_DEFAULTS, type FireSettings, isPortfolioIndicatorId } from '@bt/shared/types';
import { computed, ref, watch } from 'vue';

import { clampFireAssumptionLimit } from './use-fire-assumption-number-editor';

const WITHDRAWAL_PRESETS = [3, 3.5, 4, 4.5];
export const CUSTOM_WITHDRAWAL = 'custom';

/** Interprets scenario control intents and emits one full draft per accepted command. */
export function useFireAssumptionScenario({
  readModel,
  readSettings,
  readCustomWithdrawalLabel,
  commit,
}: {
  readModel: () => FireSettings;
  readSettings: () => Pick<
    ResolvedFireSettings,
    'returnFallback' | 'returnIndicatorId' | 'customReturnPct' | 'withdrawalRatePct'
  >;
  readCustomWithdrawalLabel: () => string;
  commit: (next: FireSettings) => void;
}) {
  // Children can emit twice in one tick (indicator, then rate); props lag until the parent re-renders.
  let latest = readModel();
  watch(readModel, (value) => {
    latest = value;
  });
  const update = ({ patch }: { patch: Partial<FireSettings> }) => {
    latest = { ...latest, ...patch };
    commit(latest);
  };

  const isPresetReturn = computed(
    () =>
      readSettings().returnFallback !== null ||
      (!isPortfolioIndicatorId({ id: readSettings().returnIndicatorId }) &&
        readSettings().returnIndicatorId !== CUSTOM_INDICATOR_ID),
  );

  const onIndicatorChange = ({ id }: { id: string }) => {
    const seedCustom =
      id === CUSTOM_INDICATOR_ID && readSettings().customReturnPct === null
        ? {
            customReturnPct: clampFireAssumptionLimit({
              key: 'customReturnPct',
              value: (
                getIndicatorById({ id: readSettings().returnIndicatorId }) ??
                getIndicatorById({ id: FIRE_DEFAULTS.returnIndicatorId })!
              ).avgAnnualReturn,
            }),
          }
        : {};
    update({ patch: { returnIndicatorId: id, ...seedCustom } });
  };

  const onCustomRateChange = ({ value }: { value: number }) => {
    if ((latest.returnIndicatorId ?? FIRE_DEFAULTS.returnIndicatorId) !== CUSTOM_INDICATOR_ID) return;
    update({ patch: { customReturnPct: clampFireAssumptionLimit({ key: 'customReturnPct', value }) } });
  };

  const isCustomWithdrawalPicked = ref(false);
  const withdrawalMode = computed(() =>
    isCustomWithdrawalPicked.value || !WITHDRAWAL_PRESETS.includes(readSettings().withdrawalRatePct)
      ? CUSTOM_WITHDRAWAL
      : String(readSettings().withdrawalRatePct),
  );
  const withdrawalItems = computed(() => [
    ...WITHDRAWAL_PRESETS.map((value) => ({ value: String(value), label: `${value.toFixed(1)}%` })),
    { value: CUSTOM_WITHDRAWAL, label: readCustomWithdrawalLabel() },
  ]);

  const onWithdrawalModeChange = ({ value }: { value: string }) => {
    isCustomWithdrawalPicked.value = value === CUSTOM_WITHDRAWAL;
    if (value !== CUSTOM_WITHDRAWAL) update({ patch: { withdrawalRatePct: Number(value) } });
  };

  return {
    update,
    isPresetReturn,
    onIndicatorChange,
    onCustomRateChange,
    withdrawalMode,
    withdrawalItems,
    onWithdrawalModeChange,
  };
}
