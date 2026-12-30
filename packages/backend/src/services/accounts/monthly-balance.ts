import { centsToApiDecimal } from '@common/types/money';
import { hours as offsets } from '@common/utils/indonesia-zone';
import { NotFoundError } from '@js/errors';
import { connection } from '@models/connection';
import { QueryTypes } from 'sequelize';

// One snapshot, even if a second device posts while the journal is open.
// Reverse all later real movements in the wallet, including refunds, transfers
// and hidden expenses. Never infer cash from reporting filters or plans.
export async function monthlyBalance({
  userId,
  accountId,
  month,
  zone,
}: {
  userId: number;
  accountId: string;
  month: string;
  zone: keyof typeof offsets;
}) {
  const [year, index] = month.split('-').map(Number);
  const hours = offsets[zone];
  const from = new Date(Date.UTC(year!, index! - 1, 1, -hours));
  const until = new Date(Date.UTC(year!, index!, 1, -hours));
  const rows: { day: string | null; balance: string; delta: string }[] = await connection.sequelize.query(
    `SELECT a."currentBalance"::text AS balance,
       CASE WHEN t.time < $until THEN to_char((t.time AT TIME ZONE 'UTC') + make_interval(hours => $hours), 'YYYY-MM-DD') END AS day,
       COALESCE(SUM(CASE WHEN t."transactionType"='income' THEN t.amount ELSE -t.amount END), 0)::text AS delta
     FROM "Accounts" a
     LEFT JOIN real_transactions t ON t."accountId"=a.id AND t.time >= $from
     WHERE a.id=$accountId AND a."userId"=$userId AND a.type='system' AND a.status='active'
       AND a."currencyCode"='IDR' AND a."accountCategory" NOT IN ('loan','vehicle','investment')
     GROUP BY a.id, day ORDER BY day DESC NULLS FIRST`,
    { bind: { userId, accountId, hours, from, until }, type: QueryTypes.SELECT },
  );
  if (!rows[0]) throw new NotFoundError({ message: 'Rekening tidak tersedia.' });
  const decimal = (cents: bigint) => {
    const value = Number(cents);
    if (!Number.isSafeInteger(value)) throw new RangeError('Saldo di luar batas aman.');
    return centsToApiDecimal(value);
  };
  let running = BigInt(rows[0].balance);
  const days = rows.flatMap(({ day, delta }) => {
    const change = BigInt(delta);
    const balance = decimal(running);
    running -= change;
    return day ? [{ day, delta: decimal(change), balance }] : [];
  });
  return { opening: decimal(running), days };
}
