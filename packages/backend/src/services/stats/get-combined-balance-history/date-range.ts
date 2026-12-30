import { toUtcDateString } from '@common/utils/date';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import InvestmentTransaction from '@models/investments/investment-transaction.model';
import PortfolioTransfers from '@models/investments/portfolio-transfers.model';
import Portfolios from '@models/investments/portfolios.model';
import VentureDeals from '@models/venture/venture-deals.model';
import { portfolioDatabase } from '@services/investments/manual-positions';
import { QueryTypes } from 'sequelize';
import { Op } from 'sequelize';

/**
 * Resolve the oldest event date the chart window should reach back to when the
 * caller did not supply `from`. Considers: the user's oldest enabled-portfolio
 * investment transaction, oldest venture deal, oldest enabled-portfolio
 * transfer. A portfolio funded only with cash (no trades, no venture deals)
 * still needs the range to reach back to its first transfer — otherwise that
 * cash never charts.
 */
export const resolveOldestEventDate = async ({
  userId,
  zone = 'WIB',
  fallback,
}: {
  userId: number;
  zone?: IndonesiaZone;
  fallback: string;
}): Promise<string> => {
  const enabledPortfolios = await Portfolios.findAll({
    where: { userId, isEnabled: true },
    attributes: ['id'],
    raw: true,
  });
  const enabledPortfolioIds = enabledPortfolios.map((p: { id: string }) => p.id);

  const [oldestTransaction, oldestDeal, oldestTransfer, [manual]] = await Promise.all([
    InvestmentTransaction.findOne({
      where: { portfolioId: { [Op.in]: enabledPortfolioIds } },
      order: [['date', 'ASC']],
      attributes: ['date'],
      raw: true,
    }),
    VentureDeals.findOne({
      where: { userId },
      order: [['investmentDate', 'ASC']],
      attributes: ['investmentDate'],
      raw: true,
    }),
    PortfolioTransfers.findOne({
      where: {
        userId,
        [Op.or]: [
          { fromPortfolioId: { [Op.in]: enabledPortfolioIds } },
          { toPortfolioId: { [Op.in]: enabledPortfolioIds } },
        ],
      },
      order: [['date', 'ASC']],
      attributes: ['date'],
      raw: true,
    }),
    portfolioDatabase().query<{ first: Date | null }>(
      `SELECT MIN(m."recordedAt") AS first FROM "ManualPositions" m JOIN "Portfolios" p ON p.id=m."portfolioId"
    WHERE p."userId"=$userId AND p."isEnabled" AND p."deletedAt" IS NULL`,
      { bind: { userId }, type: QueryTypes.SELECT },
    ),
  ]);

  const candidates: string[] = [];
  if (manual?.first) candidates.push(calendarDay(zone, manual.first));
  if (oldestTransaction?.date) candidates.push(toUtcDateString(oldestTransaction.date));
  if (oldestDeal?.investmentDate) candidates.push(oldestDeal.investmentDate);
  if (oldestTransfer?.date) candidates.push(oldestTransfer.date);

  // Fixed-width `yyyy-MM-dd` strings compare correctly lexicographically.
  return candidates.length === 0 ? fallback : candidates.reduce((a, b) => (a < b ? a : b));
};
