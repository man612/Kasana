import type { editTransaction } from '@/api';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';

type EditParams = Parameters<typeof editTransaction>[0];

// A canonical API timestamp has millisecond precision. Do not compare rounded dates or
// coerce an absent value to the epoch.
const exactTime = (value: Date | string | undefined): string | undefined => {
  if (!(value instanceof Date) && typeof value !== 'string') return undefined;
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return undefined;
  const iso = date.toISOString();
  return typeof value === 'string' && value !== iso ? undefined : iso;
};

const isFiniteAmount = (value: unknown): value is number => typeof value === 'number' && Number.isFinite(value);
const tagKey = (ids: readonly string[]) => JSON.stringify([...ids].sort());

// The detail and transfer reads include tags and splits. Missing associations are not
// evidence that they are empty. Restrict to ordinary manual rows, not legacy or loan shapes.
const legSnapshot = (tx: TransactionModel): string | undefined => {
  const time = exactTime(tx.time);
  const updatedAt = exactTime(tx.updatedAt);
  if (
    !tx.id ||
    !tx.accountId ||
    !tx.transferId ||
    !tx.currencyCode ||
    !tx.refCurrencyCode ||
    !time ||
    !updatedAt ||
    !isFiniteAmount(tx.amount) ||
    !isFiniteAmount(tx.refAmount) ||
    tx.transferNature !== TRANSACTION_TRANSFER_NATURE.common_transfer ||
    tx.accountType !== ACCOUNT_TYPES.system ||
    tx.isPlanned !== false ||
    tx.refundLinked !== false ||
    tx.isBalanceAdjustment ||
    tx.isPending ||
    tx.paymentParentId != null ||
    tx.paymentParts?.length ||
    tx.originalAmount != null ||
    tx.originalCurrencyCode != null ||
    !Array.isArray(tx.splits) ||
    tx.splits.length ||
    !Array.isArray(tx.tags)
  ) {
    return undefined;
  }
  return JSON.stringify([
    tx.id,
    tx.transferId,
    tx.accountId,
    tx.userId,
    tx.transactionType,
    tx.currencyCode,
    tx.refCurrencyCode,
    tx.amount,
    tx.refAmount,
    time,
    updatedAt,
    tx.paymentType,
    tx.categoryId ?? null,
    tx.payeeId ?? null,
    tx.payeeLocked ?? null,
    tagKey(tx.tags.map((tag) => tag.id)),
    tx.note,
    tx.externalUrl,
    tx.externalReference,
    tx.location?.latitude,
    tx.location?.longitude,
  ]);
};

export interface HydratedTransferPair {
  transferId: string;
  sourceId: string;
  oppositeId: string;
  sourceSnapshot: string;
  oppositeSnapshot: string;
  // prepopulateForm deliberately supplies a hidden fallback category for category-less transfers.
  categoryId: string | null;
}

/** Called once when the form actually receives both saved legs. */
export const captureHydratedTransferPair = ({
  transaction,
  oppositeTransaction,
  form,
}: {
  transaction?: TransactionModel;
  oppositeTransaction?: TransactionModel;
  form: UI_FORM_STRUCT;
}): HydratedTransferPair | undefined => {
  if (
    !transaction ||
    !oppositeTransaction ||
    transaction.transactionType !== TRANSACTION_TYPES.expense ||
    oppositeTransaction.transactionType !== TRANSACTION_TYPES.income ||
    transaction.id === oppositeTransaction.id ||
    transaction.accountId === oppositeTransaction.accountId ||
    !transaction.transferId ||
    transaction.transferId !== oppositeTransaction.transferId ||
    form.type !== FORM_TYPES.transfer ||
    form.account?.id !== transaction.accountId ||
    form.toAccount?.id !== oppositeTransaction.accountId ||
    form.account?.currencyCode !== transaction.currencyCode ||
    form.toAccount?.currencyCode !== oppositeTransaction.currencyCode ||
    form.amount !== transaction.amount ||
    form.targetAmount !== oppositeTransaction.amount
  ) {
    return undefined;
  }
  const sourceSnapshot = legSnapshot(transaction);
  const oppositeSnapshot = legSnapshot(oppositeTransaction);
  if (!sourceSnapshot || !oppositeSnapshot) return undefined;
  return {
    transferId: transaction.transferId,
    sourceId: transaction.id,
    oppositeId: oppositeTransaction.id,
    sourceSnapshot,
    oppositeSnapshot,
    categoryId: form.category?.id ?? null,
  };
};

const fullTransferFields = new Set([
  'txId',
  'amount',
  'destinationAmount',
  'accountId',
  'destinationAccountId',
  'time',
  'transactionType',
  'transferNature',
  'paymentType',
  'note',
  'externalUrl',
  'externalReference',
  'location',
]);

/** A sparse edit is only equivalent to the full save when every non-metadata value is unchanged.
 * Call first against hydrated rows, then against the fresh, exact two-row transfer read. */
export const prepareTransferMetadataUpdate = ({
  form,
  full,
  hydratedPair,
  transaction,
  oppositeTransaction,
  isCurrenciesDifferent,
  isOriginalRefundsOverriden,
}: {
  form: UI_FORM_STRUCT;
  full: EditParams;
  hydratedPair?: HydratedTransferPair;
  transaction?: TransactionModel;
  oppositeTransaction?: TransactionModel;
  isCurrenciesDifferent: boolean;
  isOriginalRefundsOverriden: boolean;
}): EditParams | undefined => {
  const source = transaction;
  const destination = oppositeTransaction;
  const from = form.account;
  const to = form.toAccount;
  if (
    !hydratedPair ||
    !source ||
    !destination ||
    !from ||
    !to ||
    source.id !== hydratedPair.sourceId ||
    destination.id !== hydratedPair.oppositeId ||
    source.transferId !== hydratedPair.transferId ||
    destination.transferId !== hydratedPair.transferId ||
    !Array.isArray(source.tags) ||
    legSnapshot(source) !== hydratedPair.sourceSnapshot ||
    legSnapshot(destination) !== hydratedPair.oppositeSnapshot ||
    form.type !== FORM_TYPES.transfer ||
    form.toPortfolio != null ||
    form.portfolioCashAlreadyReflected ||
    form.isPlanned ||
    form.paymentLegs !== undefined ||
    form.splits?.length ||
    isOriginalRefundsOverriden ||
    form.refundsTx !== undefined ||
    form.refundedByTxs !== undefined ||
    form.originalAmount != null ||
    form.originalCurrency != null ||
    (form.category?.id ?? null) !== hydratedPair.categoryId ||
    (source.categoryId != null && source.categoryId !== hydratedPair.categoryId) ||
    (form.payeeId ?? null) !== (source.payeeId ?? null) ||
    !Array.isArray(form.tagIds) ||
    tagKey(form.tagIds) !== tagKey(source.tags.map((tag) => tag.id)) ||
    from.type !== ACCOUNT_TYPES.system ||
    to.type !== ACCOUNT_TYPES.system ||
    [from.accountCategory, to.accountCategory].some(
      (kind) => kind === ACCOUNT_CATEGORIES.loan || kind === ACCOUNT_CATEGORIES.vehicle,
    ) ||
    from.id !== source.accountId ||
    to.id !== destination.accountId ||
    from.currencyCode !== source.currencyCode ||
    to.currencyCode !== destination.currencyCode ||
    isCurrenciesDifferent !== (source.currencyCode !== destination.currencyCode) ||
    !isFiniteAmount(form.amount) ||
    form.amount !== source.amount ||
    !isFiniteAmount(form.targetAmount) ||
    form.targetAmount !== destination.amount ||
    exactTime(form.time) !== exactTime(source.time) ||
    exactTime(source.time) !== exactTime(destination.time) ||
    form.paymentType?.value !== source.paymentType ||
    source.paymentType !== destination.paymentType ||
    full.txId !== source.id ||
    full.accountId !== source.accountId ||
    full.destinationAccountId !== destination.accountId ||
    full.amount !== source.amount ||
    full.destinationAmount !== destination.amount ||
    full.time !== exactTime(source.time) ||
    full.transactionType !== TRANSACTION_TYPES.expense ||
    full.transferNature !== TRANSACTION_TRANSFER_NATURE.common_transfer ||
    full.paymentType !== source.paymentType ||
    Object.entries(full).some(([key, value]) => value !== undefined && !fullTransferFields.has(key))
  ) {
    return undefined;
  }

  // Keep the existing builder's normalization and explicit nulls; never send a financial field.
  const { txId, note, externalUrl, externalReference, location } = full;
  return {
    txId,
    ...(note !== undefined ? { note } : {}),
    ...(externalUrl !== undefined ? { externalUrl } : {}),
    ...(externalReference !== undefined ? { externalReference } : {}),
    ...(location !== undefined ? { location } : {}),
  };
};
