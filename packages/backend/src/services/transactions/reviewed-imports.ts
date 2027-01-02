import { NotFoundError } from '@js/errors';
import Transactions from '@models/transactions.model';
import { QueryTypes } from 'sequelize';

// Import receipts already contain the exact IDs for old and new Flutter imports.
// Re-authorize live rows on the original IDR account before exposing any details.
const visibleRows = `
  FROM "BookCommands" command
  JOIN "Accounts" account ON account.id = (command.accounts->>0)::uuid
  CROSS JOIN LATERAL jsonb_array_elements_text(command.receipt->'ids') AS member(id)
  JOIN "Transactions" entry ON entry.id = member.id::uuid AND entry."accountId" = account.id
  WHERE command.actor = $actor AND command.receipt->>'operation' = 'import'
    AND account."userId" = $actor AND account."currencyCode" = 'IDR' AND account.type = 'system'
    AND entry."userId" = $actor AND entry."currencyCode" = 'IDR'
    AND entry."deletedAt" IS NULL AND entry."isPlanned" IS NOT TRUE
`;

const database = () => Transactions.sequelize!;
const pageSize = 20;

export async function listReviewedImports(actor: number, offset: number) {
  const rows = await database().query<{
    batch: string;
    account: string;
    recordedAt: Date;
    count: number;
    originalCount: number;
  }>(
    `SELECT command.command AS batch, account.name AS account, MIN(entry."createdAt") AS "recordedAt",
        COUNT(*)::int AS count, jsonb_array_length(command.receipt->'ids') AS "originalCount"
      ${visibleRows}
      GROUP BY command.actor, command.command, account.name
      ORDER BY "recordedAt" DESC, batch DESC
      LIMIT $limit OFFSET $offset`,
    { bind: { actor, limit: pageSize + 1, offset }, type: QueryTypes.SELECT },
  );
  return { items: rows.slice(0, pageSize), next: rows.length > pageSize ? offset + pageSize : null };
}

export async function reviewedImportEntries(actor: number, batch: string) {
  const rows = await database().query(
    `SELECT entry.* ${visibleRows} AND command.command = $batch ORDER BY entry.time DESC, entry.id DESC`,
    { bind: { actor, batch }, model: Transactions, mapToModel: true },
  );
  if (!rows.length) throw new NotFoundError({ message: 'Kelompok impor tidak tersedia.' });
  return rows.map(({ id, time, note, amount, transactionType }) => ({
    id,
    time,
    note,
    amount: amount.toNumber(),
    transactionType,
  }));
}
