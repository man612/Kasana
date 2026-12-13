import type { NetWorthComponentBalances } from './net-worth-composition';

const componentFields = {
  accounts: 'accountsBalance',
  portfolios: 'portfoliosBalance',
  ventures: 'venturesBalance',
  vehicles: 'vehiclesBalance',
  loans: 'loansBalance',
} as const satisfies Record<string, keyof NetWorthComponentBalances>;

export type BalanceTrendBreakdownKey = keyof typeof componentFields;
export type BalanceTypeValue = 'total' | BalanceTrendBreakdownKey;

const isComponent = (balanceType: BalanceTypeValue): balanceType is BalanceTrendBreakdownKey =>
  typeof balanceType === 'string' && Object.hasOwn(componentFields, balanceType);

/** The tooltip breakdown shows signed contributions, including debt as a liability. */
export const readBalanceTrendRawComponent = (point: NetWorthComponentBalances, key: BalanceTrendBreakdownKey) =>
  point[componentFields[key]];

// The selected debt metric shows amount owed, unlike the signed component in the total.
const orientComponent = (balance: number, key: BalanceTrendBreakdownKey) => (key === 'loans' ? -balance : balance);

/** Preserve non-finite data until the series applies its existing validity filter. */
export function readBalanceTrendSeriesValue({
  point,
  balanceType,
  effectiveTotal,
}: {
  point: NetWorthComponentBalances;
  balanceType: BalanceTypeValue;
  effectiveTotal: number;
}) {
  return isComponent(balanceType)
    ? orientComponent(readBalanceTrendRawComponent(point, balanceType), balanceType)
    : effectiveTotal;
}

/** The headline uses the last raw row, even if that row cannot appear in the chart. */
export function buildBalanceTrendHeadline({
  history,
  previousHistory,
  balanceType,
  getEffectiveTotal,
}: {
  history: readonly NetWorthComponentBalances[] | null | undefined;
  previousHistory: readonly NetWorthComponentBalances[] | null | undefined;
  balanceType: BalanceTypeValue;
  getEffectiveTotal: (point: NetWorthComponentBalances) => number;
}) {
  if (!history || history.length === 0) return { current: 0, previous: 0 };

  const current = history.at(-1)!;
  const previous = previousHistory?.at(-1);

  if (!isComponent(balanceType)) {
    return { current: getEffectiveTotal(current), previous: previous ? getEffectiveTotal(previous) : 0 };
  }

  // The headline's missing/falsey component fallback happens before loan sign inversion.
  const read = (point: NetWorthComponentBalances | undefined) =>
    orientComponent((point && readBalanceTrendRawComponent(point, balanceType)) || 0, balanceType);
  return { current: read(current), previous: read(previous) };
}
