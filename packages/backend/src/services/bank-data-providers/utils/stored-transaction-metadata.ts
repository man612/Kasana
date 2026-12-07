import { TRANSACTION_TYPES } from '@bt/shared/types';

interface StoredRow {
  externalData: Record<string, unknown> | null;
}

export interface CounterpartyRow extends StoredRow {
  transactionType: TRANSACTION_TYPES;
}

export function getCounterpartyIban({ tx }: { tx: CounterpartyRow }): string | null {
  const { externalData } = tx;
  if (!externalData) return null;
  const field = tx.transactionType === TRANSACTION_TYPES.expense ? 'creditorAccount' : 'debtorAccount';
  const iban = externalData[field];
  return typeof iban === 'string' && iban.length > 0 ? iban : null;
}

/** Only accounted money is linkable; absent upstream status is normal for manual/other rows. */
export function hasSettledStatus({ tx }: { tx: StoredRow }): boolean {
  const rawTransaction = tx.externalData?.rawTransaction as { status?: unknown } | null | undefined;
  const status = rawTransaction?.status ?? null;
  return status === null || status === 'BOOK' || status === 'OTHR';
}
