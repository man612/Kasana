import { TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES, asCents } from '@bt/shared/types';
import { centsToApiDecimal } from '@common/types/money';
import { calendarDay, midnight } from '@common/utils/indonesia-zone';
import { NotFoundError, ValidationError } from '@js/errors';
import Accounts from '@models/accounts.model';
import { findWithFilters } from '@models/transactions.model';
import UsersCurrencies from '@models/users-currencies.model';
import { withTransaction } from '@services/common/with-transaction';
import { getUserSettings } from '@services/user-settings/get-user-settings';
import { addDays, differenceInCalendarMonths, format, parseISO, subDays } from 'date-fns';
import { Transaction } from 'sequelize';

import { getCashFlowReport } from './cash-flow.report';
import { getNetWorthDriversReport } from './net-worth-drivers.report';
import { getNetWorthHistoryReport } from './net-worth-history.report';

// Use one snapshot for the balance anchors, booked cash and investment drivers.
export const getNetWorthReconciliationReport = withTransaction(
  async ({ userId, from, to }: { userId: number; from: string; to: string }) => {
    const [settings, base, accounts] = await Promise.all([
      getUserSettings({ userId }),
      UsersCurrencies.findOne({
        where: { userId, isDefaultCurrency: true },
        attributes: ['currencyCode'],
      }),
      Accounts.findAll({
        where: { userId, excludeFromStats: false },
        attributes: ['id'],
      }),
    ]);
    if (base?.currencyCode !== 'IDR') throw new NotFoundError({ message: 'Laporan IDR tidak tersedia.' });
    const zone = settings.timezone ?? 'WIB';
    const first = parseISO(from);
    const last = parseISO(to);
    if (differenceInCalendarMonths(last, first) >= 24 || to > calendarDay(zone)) {
      throw new ValidationError({
        message: 'Periksa rentang laporan, maksimal 24 bulan.',
      });
    }
    const openingDay = format(subDays(first, 1), 'yyyy-MM-dd');
    const accountIds = accounts.map((account) => account.id);
    const range = { userId, from, to, granularity: 'monthly' } as const;
    const [opening, history, drivers, flow, ventureJournal] = await Promise.all([
      getNetWorthHistoryReport({
        userId,
        from: openingDay,
        to: openingDay,
        granularity: 'monthly',
      }),
      getNetWorthHistoryReport(range),
      getNetWorthDriversReport({ ...range, timezone: zone }),
      accountIds.length
        ? getCashFlowReport({
            ...range,
            timezone: zone,
            excludePlanned: true,
            accountIds,
          })
        : null,
      accountIds.length
        ? findWithFilters({
            accountIds,
            access: 'pre-scoped',
            balanceAdjustments: 'exclude',
            completeness: 'all',
            planned: 'exclude',
            statsOnly: true,
            transferNatures: [TRANSACTION_TRANSFER_NATURE.transfer_to_venture],
            startDate: midnight(zone, from).toISOString(),
            endDate: new Date(midnight(zone, format(addDays(last, 1), 'yyyy-MM-dd')).getTime() - 1).toISOString(),
            attributes: ['time', 'transactionType', 'refAmount'],
          })
        : [],
    ]);
    const ventureCash = new Map<string, number>();
    for (const row of ventureJournal) {
      const month = calendarDay(zone, row.time).slice(0, 7);
      const sign = row.transactionType === TRANSACTION_TYPES.expense ? -1 : 1;
      ventureCash.set(month, (ventureCash.get(month) ?? 0) + sign * row.refAmount.toCents());
    }
    return {
      zone,
      opening: opening.points[0],
      points: history.points,
      cash:
        flow?.periods.map(({ periodStart, periodEnd, income, expenses, netFlow }) => ({
          periodStart,
          periodEnd,
          income,
          expenses,
          netFlow,
        })) ??
        drivers.buckets.map(({ periodStart, periodEnd }) => ({
          periodStart,
          periodEnd,
          income: 0,
          expenses: 0,
          netFlow: 0,
        })),
      portfolio: drivers.buckets.map(({ periodEnd, investments }) => ({
        periodEnd,
        growth: investments.growth,
      })),
      venture: [...ventureCash].map(([month, cents]) => ({
        month,
        cash: centsToApiDecimal(asCents(cents)),
      })),
      warnings: [opening.degraded, history.degraded, drivers.degraded].filter(Boolean),
    };
  },
  {
    isolationLevel: Transaction.ISOLATION_LEVELS.REPEATABLE_READ,
    readOnly: true,
  },
);
