import { asCents, type Cents } from '@bt/shared/types';
import { calendarDay, midnight, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { ValidationError } from '@js/errors';
import { QueryTypes } from 'sequelize';

import { marketValue, portfolioDatabase } from './manual-positions';

// Anchor each private instrument at its last known quote before the window.
// Replay later prices in order once, including prices between sparse snapshots.
export async function manualHistory({ userId, dates, zone }: { userId: number; dates: string[]; zone: IndonesiaZone }) {
  const result = new Map<string, Cents>();
  const first = dates[0],
    last = dates.at(-1);
  if (!first || !last) return result;
  const from = midnight(zone, first);
  const until = new Date(midnight(zone, last).getTime() + 86400000);
  const rows = await portfolioDatabase().query<{
    portfolioId: string;
    symbol: string;
    recordedAt: Date;
    units: number;
    price: number;
  }>(
    `
 WITH owned AS (
   SELECT id FROM "Portfolios" WHERE "userId"=$userId AND "isEnabled" AND "deletedAt" IS NULL
 ), snapshots AS (
   (SELECT DISTINCT ON ("portfolioId",symbol) "portfolioId",symbol,"recordedAt",units,price
    FROM "ManualPositions" JOIN owned ON id="portfolioId"
    WHERE "recordedAt"<$from
    ORDER BY "portfolioId",symbol,"recordedAt" DESC)
   UNION ALL
   SELECT "portfolioId",symbol,"recordedAt",units,price FROM "ManualPositions" JOIN owned ON id="portfolioId"
    WHERE "recordedAt">=$from AND "recordedAt"<$until
 )
 SELECT * FROM snapshots ORDER BY "recordedAt" ASC`,
    { bind: { userId, from, until }, type: QueryTypes.SELECT },
  );
  if (!rows.length) return result;
  const previous = new Map<string, number>();
  let total = 0n,
    index = 0;
  for (const day of dates) {
    while (index < rows.length) {
      const row = rows[index]!;
      if (calendarDay(zone, row.recordedAt) > day) break;
      const key = row.portfolioId + ':' + row.symbol;
      const value = marketValue(row.units, row.price);
      total += BigInt(value - (previous.get(key) ?? 0));
      previous.set(key, value);
      index++;
    }
    const cents = Number(total * 100n);
    if (!Number.isSafeInteger(cents)) throw new ValidationError({ message: 'Total portofolio melebihi batas.' });
    result.set(day, asCents(cents));
  }
  return result;
}
