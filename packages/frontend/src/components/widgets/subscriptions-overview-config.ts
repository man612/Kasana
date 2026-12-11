import {
  DEFAULT_INCOME_LOOKBACK_MONTHS,
  INCOME_LOOKBACK_MONTHS_OPTIONS,
  type IncomeLookbackMonths,
} from '@/api/subscriptions';

/** Read the persisted window without coercing legacy or malformed values. */
export function readSubscriptionsOverviewLookbackMonths(value: unknown): IncomeLookbackMonths {
  return INCOME_LOOKBACK_MONTHS_OPTIONS.find((months) => months === value) ?? DEFAULT_INCOME_LOOKBACK_MONTHS;
}
