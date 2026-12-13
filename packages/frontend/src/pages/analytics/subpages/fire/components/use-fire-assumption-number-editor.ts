import type { FirePlan } from '@/composable/fire/build-fire-plan';
import type { ResolvedFireSettings } from '@/composable/fire/resolve-fire-settings';
import { FIRE_DEFAULTS, FIRE_LIMITS, type FireSettings } from '@bt/shared/types';
import { reactive } from 'vue';

export type FireAssumptionNumberKey =
  | 'annualSpendingOverride'
  | 'monthlyContributionOverride'
  | 'baristaMonthlyIncome'
  | 'withdrawalRatePct'
  | 'leanMultiplier'
  | 'fatMultiplier'
  | 'birthYear'
  | 'coastTargetAge';
type LimitedKey = Extract<FireAssumptionNumberKey, keyof typeof FIRE_LIMITS>;

const INTEGER_KEYS: FireAssumptionNumberKey[] = ['birthYear', 'coastTargetAge'];

const isLimitedKey = (key: FireAssumptionNumberKey): key is LimitedKey => key in FIRE_LIMITS;

export const clampFireAssumptionLimit = ({ key, value }: { key: keyof typeof FIRE_LIMITS; value: number }) =>
  Math.min(FIRE_LIMITS[key].max, Math.max(FIRE_LIMITS[key].min, value));

export function useFireAssumptionNumberEditor({
  readModel,
  readSettings,
  readSeed,
  commit,
}: {
  readModel: () => Pick<FireSettings, FireAssumptionNumberKey>;
  readSettings: () => Pick<ResolvedFireSettings, FireAssumptionNumberKey>;
  readSeed: () => Pick<FirePlan['inputs']['seed'], 'contribution' | 'spending'>;
  commit: (change: { patch: Partial<Pick<FireSettings, FireAssumptionNumberKey>> }) => void;
}) {
  const pending = reactive<Partial<Record<FireAssumptionNumberKey, number | null>>>({});

  const fallbackValue = ({ key }: { key: FireAssumptionNumberKey }): number | null => {
    if (key === 'annualSpendingOverride') {
      const spending = readSeed().spending;
      return spending === null ? null : Math.round(spending);
    }
    if (key === 'monthlyContributionOverride') return Math.round(readSeed().contribution);
    return readSettings()[key];
  };

  const displayValue = ({ key }: { key: FireAssumptionNumberKey }) =>
    key in pending ? (pending[key] ?? null) : (readModel()[key] ?? fallbackValue({ key }));

  const isValid = ({ key, value }: { key: FireAssumptionNumberKey; value: number }) => {
    if (INTEGER_KEYS.includes(key) && !Number.isInteger(value)) return false;
    if (isLimitedKey(key)) return value >= FIRE_LIMITS[key].min && value <= FIRE_LIMITS[key].max;
    return key === 'monthlyContributionOverride' || value >= 0;
  };

  const emptyValue = ({ key }: { key: FireAssumptionNumberKey }): number | null =>
    key === 'withdrawalRatePct' || key === 'leanMultiplier' || key === 'fatMultiplier' || key === 'coastTargetAge'
      ? FIRE_DEFAULTS[key]
      : null;

  const clampValue = ({ key, value }: { key: FireAssumptionNumberKey; value: number }) => {
    const rounded = INTEGER_KEYS.includes(key) ? Math.round(value) : value;
    if (isLimitedKey(key)) return clampFireAssumptionLimit({ key, value: rounded });
    return key === 'monthlyContributionOverride' ? rounded : Math.max(0, rounded);
  };

  // Out-of-range values stay local until blur: the backend rejects them, and the draft autosaves mid-typing.
  const onNumberInput = ({ key, value }: { key: FireAssumptionNumberKey; value: string | number | null }) => {
    const numeric = value === null || value === '' ? null : Number(value);
    if (numeric !== null && !Number.isNaN(numeric) && isValid({ key, value: numeric })) {
      delete pending[key];
      commit({ patch: { [key]: numeric } });
    } else {
      pending[key] = numeric;
    }
  };

  const onNumberBlur = ({ key }: { key: FireAssumptionNumberKey }) => {
    if (!(key in pending)) return;
    const value = pending[key] ?? null;
    delete pending[key];
    commit({
      patch: {
        [key]: value === null || Number.isNaN(value) ? emptyValue({ key }) : clampValue({ key, value }),
      },
    });
  };

  return { displayValue, onNumberInput, onNumberBlur };
}
