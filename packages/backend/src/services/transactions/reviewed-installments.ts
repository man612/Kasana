import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  isDedicatedFlowAccountCategory,
  TRANSACTION_TRASH_RETENTION_DAYS,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import { ConflictError, NotFoundError } from '@js/errors';
import Accounts from '@models/accounts.model';
import LoanDetails from '@models/loan-details.model';
import { findTransactions } from '@models/transactions-query';
import Transactions from '@models/transactions.model';
import { isOnOrAfterAnchorDay } from '@services/loans/anchor-day';
import { addDays } from 'date-fns';
import { QueryTypes } from 'sequelize';

type Proof = { linked: boolean; command: string; ids: string[] };
const conflict = () => new ConflictError({ message: 'Review the complete installment again.' });

// The receipt, never a matching note, time or amount, identifies the original rows.
// Interest-free principal was issued through the keyed transfer route.
async function proofs(actor: number, loanId: string, offset: number, original?: string) {
  return Transactions.sequelize!.query<Proof>(
    `-- planned-ok: include trashed payments for restoration and exclude plans explicitly
    SELECT c.command, c.ids, c.linked FROM (
      SELECT command,receipt->'ids' AS ids,receipt->>'operation'='linkPrincipal' AS linked FROM "BookCommands"
       WHERE actor=$actor AND receipt->>'operation' IN ('installment','linkPrincipal') AND accounts->>1=$loanId::text
      UNION ALL
      SELECT command,jsonb_build_array(debit,credit),false FROM "TransferCommands"
       WHERE actor=$actor AND receipt IS NOT NULL
    ) c JOIN "Transactions" t ON t.id=(c.ids->>1)::uuid
    WHERE t."isPlanned" IS FALSE AND t."accountId"=$loanId::uuid AND t."userId"=$actor AND t."transferNature"='transfer_to_loan'
    AND ($original::uuid IS NULL OR c.command=$original::uuid)
    ORDER BY t.time DESC,t.id DESC LIMIT 11 OFFSET $offset`,
    { bind: { actor, loanId, offset, original: original ?? null }, type: QueryTypes.SELECT },
  );
}

// Called only after access checks. Do not expose the other IDs on a shared account.
export async function installmentParts(actors: number[], ids: string[], requireComplete = false) {
  const parts = new Set<string>();
  if (!ids.length) return parts;
  const matches = await Transactions.sequelize!.query<Pick<Proof, 'ids'>>(
    `-- planned-ok: match only a live loan credit created by the reviewed split
     SELECT receipt->'ids' AS ids FROM "BookCommands"
     WHERE actor=ANY($actors::integer[]) AND jsonb_exists_any(receipt->'ids',$ids::text[])
       AND (receipt->>'operation'='installment' OR (
          receipt->>'operation'='linkPrincipal' AND jsonb_array_length(receipt->'ids')=3
          AND EXISTS (SELECT 1 FROM "Transactions" t WHERE t.id=(receipt->'ids'->>1)::uuid
            AND t."userId"=actor AND t."isPlanned" IS FALSE AND t."deletedAt" IS NULL
            AND t."transferNature"='transfer_to_loan')))`,
    { bind: { actors: [...new Set(actors)], ids }, type: QueryTypes.SELECT },
  );
  const requested = new Set(ids);
  for (const match of matches)
    for (const id of match.ids) {
      if (requested.has(id)) parts.add(id);
      else if (requireComplete) throw conflict();
    }
  return parts;
}

function describe(
  proof: Proof,
  byId: Map<string, Transactions>,
  accounts: Map<string, Accounts>,
  loanId: string,
  details: LoanDetails,
) {
  const legs = proof.ids.map((id) => byId.get(id));
  const [debit, credit, fee] = legs;
  if (!debit || !credit || (legs.length !== 2 && legs.length !== 3) || (legs.length === 3 && !fee)) return null;
  const source = accounts.get(debit.accountId);
  const cancelled = Boolean(debit.deletedAt);
  if (
    !source ||
    isDedicatedFlowAccountCategory(source.accountCategory) ||
    source.accountCategory === ACCOUNT_CATEGORIES.investment ||
    credit.accountId !== loanId ||
    accounts.get(loanId)?.accountCategory !== ACCOUNT_CATEGORIES.loan ||
    debit.transferNature !== TRANSACTION_TRANSFER_NATURE.transfer_to_loan ||
    credit.transferNature !== debit.transferNature ||
    !debit.transferId ||
    debit.transferId !== credit.transferId ||
    !debit.amount.equals(credit.amount) ||
    debit.transactionType !== TRANSACTION_TYPES.expense ||
    credit.transactionType !== TRANSACTION_TYPES.income ||
    !isOnOrAfterAnchorDay({ time: debit.time, anchorDate: details.balanceAnchorDate }) ||
    (fee &&
      (fee.accountId !== source.id ||
        fee.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer ||
        fee.transferId ||
        fee.transactionType !== TRANSACTION_TYPES.expense)) ||
    legs.some(
      (row) =>
        !row ||
        row.isPlanned ||
        row.currencyCode !== 'IDR' ||
        row.refundLinked ||
        row.paymentParentId ||
        row.paymentLinkSnapshot ||
        row.externalData?.balanceAdjustment ||
        row.time.getTime() !== debit.time.getTime() ||
        !Number.isSafeInteger(row.amount.toNumber()) ||
        row.amount.toNumber() <= 0 ||
        Boolean(row.deletedAt) !== cancelled ||
        (row.deletedAt &&
          (row.deletionReason !== 'trash' ||
            addDays(row.deletedAt, TRANSACTION_TRASH_RETENTION_DAYS).getTime() <= Date.now())),
    )
  )
    return null;
  const principal = debit.amount.toNumber(),
    interest = fee?.amount.toNumber() ?? 0;
  if (principal + interest > 999_999_999_999) return null;
  return {
    original: proof.command,
    linked: proof.linked,
    source: source.id,
    loanId,
    principal,
    interest,
    time: debit.time,
    note: debit.note ?? '',
    cancelled,
    rows: legs.map((row) => ({ id: row!.id, version: row!.reviewVersion })),
  };
}

export async function listInstallments(actor: number, loanId: string, offset: number) {
  const details = await LoanDetails.findOne({ where: { accountId: loanId, userId: actor } });
  if (!details) throw new NotFoundError({ message: 'Loan unavailable.' });
  const page = await proofs(actor, loanId, offset);
  const group = page.slice(0, 10);
  const ids = group.flatMap((p) => p.ids);
  const rows = ids.length
    ? await findTransactions({
        where: { id: ids },
        access: { creator: actor },
        planned: 'exclude',
        balanceAdjustments: 'exclude',
        completeness: 'all',
        paranoid: false,
      })
    : [];
  const accounts = await Accounts.findAll({
    where: {
      id: [loanId, ...rows.map((r) => r.accountId)],
      userId: actor,
      type: ACCOUNT_TYPES.system,
      status: 'active',
      currencyCode: 'IDR',
    },
  });
  const owned = new Map<string, Accounts>(accounts.map((a) => [a.id, a]));
  if (owned.get(loanId)?.accountCategory !== ACCOUNT_CATEGORIES.loan)
    throw new NotFoundError({ message: 'Loan unavailable.' });
  const byId = new Map(rows.map((r) => [r.id, r]));
  const items = group.map((p) => describe(p, byId, owned, loanId, details)).filter(Boolean);
  return { items, hasNext: page.length > 10, unavailable: group.length - items.length };
}

// All current balances and row versions are already checked under locks by runBookCommand.
export async function checkInstallment(
  actor: number,
  original: string,
  ids: string[],
  accounts: Accounts[],
  rows: Transactions[],
  linked = false,
) {
  const loanId = ids[1];
  if (ids.length !== 2 || !loanId) throw conflict();
  const matches = await proofs(actor, loanId, 0, original);
  const proof = matches.find((p) => p.ids.length === rows.length && p.ids.every((id, i) => rows[i]?.id === id));
  if (!proof || proof.linked !== linked) throw conflict();
  const details = await LoanDetails.findOne({ where: { accountId: loanId, userId: actor }, lock: true });
  if (!details) throw conflict();
  const owned = new Map<string, Accounts>(accounts.map((a) => [a.id, a]));
  const item = describe(proof, new Map(rows.map((r) => [r.id, r])), owned, loanId, details);
  if (
    !item ||
    item.source !== ids[0] ||
    (item.cancelled && owned.get(loanId)!.currentBalance.toNumber() + item.principal > 0)
  )
    throw conflict();
}
