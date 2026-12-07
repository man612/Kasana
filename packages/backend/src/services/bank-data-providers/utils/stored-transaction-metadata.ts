import { TRANSACTION_TYPES } from '@bt/shared/types';
import { Op, Sequelize } from 'sequelize';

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

const storedStatus = ({ tx }: { tx: StoredRow }): unknown => {
  const rawTransaction = tx.externalData?.rawTransaction;
  if (rawTransaction === null || typeof rawTransaction !== 'object' || !('status' in rawTransaction)) return null;
  return rawTransaction.status ?? null;
};

/** Only accounted money is linkable; absent upstream status is normal for manual/other rows. */
export function hasSettledStatus({ tx }: { tx: StoredRow }): boolean {
  const status = storedStatus({ tx });
  return status === null || status === 'BOOK' || status === 'OTHR';
}

/** Read the persisted pending/hold contract, independent of the network adapter. */
const PRE_BOOKING_STATUSES = ['PDNG', 'HOLD'];

export function isPreBookingStatus({ status }: { status: unknown }): boolean {
  return typeof status === 'string' && PRE_BOOKING_STATUSES.includes(status);
}

export function isPreBookingRow({ tx }: { tx: StoredRow }): boolean {
  return isPreBookingStatus({ status: storedStatus({ tx }) });
}

export function wherePreBookingStatus() {
  return Sequelize.where(Sequelize.literal(`"externalData"->'rawTransaction'->>'status'`), {
    [Op.in]: PRE_BOOKING_STATUSES,
  });
}

/** Keep-as-booked is a local ledger operation, not an upstream request. */
export function setStoredTransactionBooked() {
  return Sequelize.literal(`jsonb_set("externalData", '{rawTransaction,status}', '"BOOK"')`);
}
