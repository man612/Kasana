import { ACCOUNT_CATEGORIES, type GetNetWorthHistoryResponse, type NetWorthHistoryPoint } from '@bt/shared/types';
import { differenceInCalendarMonths, parseISO } from 'date-fns';
import { sum } from 'lodash-es';

import type { ResolvedFireSettings } from './resolve-fire-settings';

type FireBalanceInclusion = Pick<ResolvedFireSettings, 'includeVentures' | 'includeVehicles' | 'includeLoans'>;
export type FireBuckets = Record<'accounts' | 'portfolios' | 'ventures' | 'vehicles' | 'loans', number>;

const ZERO_BUCKETS: FireBuckets = {
  accounts: 0,
  portfolios: 0,
  ventures: 0,
  vehicles: 0,
  loans: 0,
};

const toFireBuckets = ({ point }: { point: NetWorthHistoryPoint }): FireBuckets => ({
  accounts:
    point.assets.cash +
    point.liabilities[ACCOUNT_CATEGORIES.creditCard] +
    point.liabilities[ACCOUNT_CATEGORIES.overdraft],
  portfolios: point.assets.investments,
  ventures: point.assets.ventures,
  vehicles: point.assets.vehicles,
  loans: point.liabilities[ACCOUNT_CATEGORIES.loan],
});

const includedValues = ({ buckets, settings }: { buckets: FireBuckets; settings: FireBalanceInclusion }) => [
  buckets.accounts,
  buckets.portfolios,
  ...(settings.includeVentures ? [buckets.ventures] : []),
  ...(settings.includeVehicles ? [buckets.vehicles] : []),
  ...(settings.includeLoans ? [buckets.loans] : []),
];

/** Current included balance and the active suffix of the same net-worth history. */
export function readFireHistorySnapshot({
  history,
  settings,
}: {
  history: GetNetWorthHistoryResponse | undefined;
  settings: FireBalanceInclusion;
}) {
  const allPoints = history?.points ?? [];
  const lastPoint = allPoints[allPoints.length - 1];
  const buckets = lastPoint ? toFireBuckets({ point: lastPoint }) : ZERO_BUCKETS;
  const firstActive = allPoints.findIndex((point) =>
    includedValues({ buckets: toFireBuckets({ point }), settings }).some((v) => v !== 0),
  );
  const points = firstActive === -1 ? [] : allPoints.slice(firstActive);

  const included = includedValues({ buckets, settings });
  const assets = sum(included.filter((v) => v > 0));
  const liabilities = sum(included.filter((v) => v < 0).map((v) => -v));
  const balance = assets - liabilities;
  return { buckets, points, assets, liabilities, balance };
}

/** The historical chart in today's money, using the same balance inputs as the simulation. */
export function buildFireChartHistory({
  points,
  settings,
  now,
}: {
  points: readonly NetWorthHistoryPoint[];
  settings: FireBalanceInclusion & Pick<ResolvedFireSettings, 'effectiveInflationPct'>;
  now: Date;
}) {
  const nominalHistory = points.map((point) => ({
    date: parseISO(point.date),
    nominal: sum(includedValues({ buckets: toFireBuckets({ point }), settings })),
  }));
  // A leading flat run is the balance before any tracked activity (e.g. an initial balance), not history.
  const historyStart = nominalHistory.findIndex(({ nominal }, i) => nominal !== nominalHistory[i + 1]?.nominal);
  return nominalHistory.slice(Math.max(historyStart, 0)).map(({ date, nominal }) => ({
    date,
    value: nominal * Math.pow(1 + settings.effectiveInflationPct / 100, differenceInCalendarMonths(now, date) / 12),
  }));
}
