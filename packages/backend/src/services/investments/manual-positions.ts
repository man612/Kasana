import { ConflictError, NotFoundError, ValidationError } from '@js/errors';
import Portfolios from '@models/investments/portfolios.model';
import { withTransaction } from '@services/common/with-transaction';
import { QueryTypes } from 'sequelize';

// Adapted from MoneyMatter f3f04c61. Keep manually priced instruments private to
// each owned IDR portfolio. No global ticker lookup and no automated price writes.
type Owner = { userId: number; portfolioId: string };
export type Quote = {
  version: string;
  previous: string | null;
  symbol: string;
  name: string;
  units: number;
  cost: number;
  price: number;
};
type Snapshot = Quote & { recordedAt: Date };
export const portfolioDatabase = () => {
  if (!Portfolios.sequelize) throw new Error('Portfolio storage unavailable');
  return Portfolios.sequelize;
};
const conflict = () => new ConflictError({ message: 'Periksa kembali nilai aset terakhir.' });
const missing = () => new NotFoundError({ message: 'Portofolio tidak tersedia.' });

// units are millionths. Round once to the nearest rupiah, including exact halves.
export function marketValue(units: number, price: number) {
  const value = Number((BigInt(units) * BigInt(price) + 500000n) / 1000000n);
  if (!Number.isSafeInteger(value) || value > 999_999_999_999)
    throw new ValidationError({ message: 'Nilai aset terlalu besar.' });
  return value;
}

export async function latestPositions({ userId, portfolioId, date }: Owner & { date?: Date }) {
  const rows = await portfolioDatabase().query<Snapshot>(
    `
   SELECT DISTINCT ON (m.symbol) m.* FROM "ManualPositions" m
   JOIN "Portfolios" p ON p.id=m."portfolioId"
   WHERE p.id=$portfolioId AND p."userId"=$userId AND p."deletedAt" IS NULL
    AND m."recordedAt" <= COALESCE($date::timestamptz,clock_timestamp())
   ORDER BY m.symbol,m."recordedAt" DESC`,
    { bind: { userId, portfolioId, date: date ?? null }, type: QueryTypes.SELECT },
  );
  return rows.map((row) => ({ ...row, value: marketValue(row.units, row.price) }));
}
async function requireOwner({ userId, portfolioId }: Owner, lock = false) {
  const portfolio = await Portfolios.findOne({ where: { id: portfolioId, userId }, lock });
  if (!portfolio || (portfolio.displayCurrencyCode && portfolio.displayCurrencyCode !== 'IDR')) throw missing();
}
export async function listPositions(owner: Owner) {
  await requireOwner(owner);
  return latestPositions(owner);
}

export const recordPosition = withTransaction(async (owner: Owner, quote: Quote) => {
  await requireOwner(owner, true);
  marketValue(quote.units, quote.price);
  const bind = { portfolioId: owner.portfolioId, ...quote };
  const prior = await portfolioDatabase().query<Snapshot>(
    `SELECT * FROM "ManualPositions"
   WHERE "portfolioId"=$portfolioId AND (version=$version OR symbol=$symbol)
   ORDER BY (version=$version) DESC,"recordedAt" DESC LIMIT 1`,
    { bind, type: QueryTypes.SELECT },
  );
  const replay = prior.find((r) => r.version === quote.version);
  if (replay) {
    if ((Object.keys(quote) as (keyof Quote)[]).some((key) => quote[key] !== replay[key])) throw conflict();
    return { version: quote.version };
  }
  const current = prior[0];
  if (
    (current?.version ?? null) !== quote.previous ||
    (current && (quote.units !== current.units || quote.name !== current.name || quote.cost !== current.cost))
  )
    throw conflict();
  await portfolioDatabase().query(
    `INSERT INTO "ManualPositions" ("portfolioId",version,previous,symbol,name,units,cost,price)
   VALUES ($portfolioId,$version,$previous,$symbol,$name,$units,$cost,$price)`,
    { bind },
  );
  return { version: quote.version };
});
