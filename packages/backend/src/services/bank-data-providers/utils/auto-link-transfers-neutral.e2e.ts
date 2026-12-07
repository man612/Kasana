import {
  ACCOUNT_TYPES,
  type RecordId,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type UserInfoResponse,
} from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import Transactions from '@models/transactions.model';
import { DOMAIN_EVENTS, type TransactionsSyncedPayload, eventBus } from '@root/services/common/event-bus';
import { createTransaction } from '@services/transactions/create-transaction';
import {
  seedSyntheticBankAccount,
  seedSyntheticBankConnection,
  withSyntheticBankOwner,
} from '@tests/helpers/synthetic-bank';

import { autoLinkTransfers } from './auto-link-transfers';
import { linkAndEmitSyncedTransactions } from './link-and-emit-synced-transactions';

const createAccounts = async (owner: UserInfoResponse) => {
  const connection = await seedSyntheticBankConnection({ userId: owner.id });
  const source = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id, iban: 'FI-SOURCE' });
  const target = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id, iban: 'FI-TARGET' });
  return { source, target };
};

// Write through the real shared transaction service at the normalized input
// boundary. No provider class, mock HTTP payload or queue registration.
const writeLeg = async ({
  owner,
  accountId,
  transactionType,
  amount = '150.25',
  counterparty,
  status = 'BOOK',
  time = new Date('2026-01-15T10:00:00.000Z'),
}: {
  owner: UserInfoResponse;
  accountId: RecordId;
  transactionType: TRANSACTION_TYPES;
  amount?: string;
  counterparty?: string;
  status?: 'BOOK' | 'PDNG';
  time?: Date;
}) => {
  const [row] = await createTransaction({
    userId: owner.id,
    accountId,
    accountType: ACCOUNT_TYPES.monobank,
    categoryId: owner.defaultCategoryId,
    transactionType,
    transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
    amount: Money.fromDecimal(amount),
    time,
    note: 'Synthetic transfer',
    originalId: generateRandomRecordId(),
    externalData: {
      ...(transactionType === TRANSACTION_TYPES.expense
        ? { creditorAccount: counterparty }
        : { debtorAccount: counterparty }),
      rawTransaction: { status },
    },
  });
  return row;
};

describe('Shared transfer matcher without provider protocol fixtures', () => {
  it('links confirmed settled legs and excludes the pair from the synced event', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const { source, target } = await createAccounts(owner);
      const expense = await writeLeg({
        owner,
        accountId: source,
        transactionType: TRANSACTION_TYPES.expense,
        counterparty: 'FI-TARGET',
      });
      const income = await writeLeg({
        owner,
        accountId: target,
        transactionType: TRANSACTION_TYPES.income,
        counterparty: 'FI-SOURCE',
      });
      const unrelated = await writeLeg({
        owner,
        accountId: target,
        transactionType: TRANSACTION_TYPES.expense,
        amount: '42.10',
      });
      const emitted: TransactionsSyncedPayload[] = [];
      const collect = (payload: TransactionsSyncedPayload) => emitted.push(payload);
      eventBus.on(DOMAIN_EVENTS.TRANSACTIONS_SYNCED, collect);
      try {
        await linkAndEmitSyncedTransactions({
          userId: owner.id,
          accountId: target,
          transactionIds: [income.id, unrelated.id],
        });
      } finally {
        eventBus.off(DOMAIN_EVENTS.TRANSACTIONS_SYNCED, collect);
      }

      await Promise.all([expense.reload(), income.reload(), unrelated.reload()]);
      expect(expense.amount.toCents()).toBe(15025);
      expect(income.amount.toCents()).toBe(15025);
      expect(expense.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
      expect(income.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
      expect(expense.transferId).toBeTruthy();
      expect(income.transferId).toBe(expense.transferId);
      expect(unrelated.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
      expect(emitted.flatMap((payload) => payload.transactionIds)).toEqual([unrelated.id]);
    });
  });

  it('keeps pending rows unlinked until the normalized row becomes settled', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const { source, target } = await createAccounts(owner);
      const expense = await writeLeg({ owner, accountId: source, transactionType: TRANSACTION_TYPES.expense });
      const income = await writeLeg({
        owner,
        accountId: target,
        transactionType: TRANSACTION_TYPES.income,
        status: 'PDNG',
      });

      expect(await autoLinkTransfers({ userId: owner.id, transactionIds: [income.id] })).toEqual(new Set());
      await Promise.all([expense.reload(), income.reload()]);
      expect(expense.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
      expect(income.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);

      // Only simulate the normalized state transition. Provider-specific
      // booking/dedup persistence remains covered by the original E2Es.
      await income.update({ externalData: { ...income.externalData, rawTransaction: { status: 'BOOK' } } });
      await linkAndEmitSyncedTransactions({
        userId: owner.id,
        accountId: target,
        transactionIds: [],
        extraAutoLinkCandidateIds: [income.id],
      });

      await Promise.all([expense.reload(), income.reload()]);
      expect(income.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
      expect(expense.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
      expect(income.transferId).toBeTruthy();
      expect(expense.transferId).toBe(income.transferId);
      expect(await Transactions.count({ where: { accountId: target, userId: owner.id } })).toBe(1);
    });
  });

  it('rejects ambiguous candidates without altering any ledger row', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const { source, target } = await createAccounts(owner);
      const first = await writeLeg({ owner, accountId: source, transactionType: TRANSACTION_TYPES.expense });
      const second = await writeLeg({ owner, accountId: source, transactionType: TRANSACTION_TYPES.expense });
      const income = await writeLeg({ owner, accountId: target, transactionType: TRANSACTION_TYPES.income });

      expect(await autoLinkTransfers({ userId: owner.id, transactionIds: [income.id] })).toEqual(new Set());
      for (const row of [first, second, income]) {
        await row.reload();
        expect(row.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
        expect(row.amount.toCents()).toBe(15025);
      }
    });
  });

  it('does not match a transaction belonging to a different owner', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const { source } = await createAccounts(owner);
      const expense = await writeLeg({ owner, accountId: source, transactionType: TRANSACTION_TYPES.expense });

      const foreign = await withSyntheticBankOwner(async (other) => {
        const { target } = await createAccounts(other);
        const income = await writeLeg({ owner: other, accountId: target, transactionType: TRANSACTION_TYPES.income });
        expect(await autoLinkTransfers({ userId: other.id, transactionIds: [income.id] })).toEqual(new Set());
        return income;
      });

      expect(await autoLinkTransfers({ userId: owner.id, transactionIds: [expense.id, foreign.id] })).toEqual(new Set());
      await Promise.all([expense.reload(), foreign.reload()]);
      expect(expense.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
      expect(foreign.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    });
  });

  it.each([TRANSACTION_TYPES.expense, TRANSACTION_TYPES.income])(
    'matches a confirmed normalized %s leg in either direction',
    async (transactionType) => {
      await withSyntheticBankOwner(async (owner) => {
        const { source, target } = await createAccounts(owner);
        const opposite =
          transactionType === TRANSACTION_TYPES.expense ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense;
        const first = await writeLeg({ owner, accountId: source, transactionType, counterparty: 'FI-TARGET' });
        const second = await writeLeg({
          owner,
          accountId: target,
          transactionType: opposite,
          counterparty: 'FI-SOURCE',
        });
        expect(await autoLinkTransfers({ userId: owner.id, transactionIds: [first.id] })).toEqual(
          new Set([first.id, second.id]),
        );
        await Promise.all([first.reload(), second.reload()]);
        expect(first.transferId).toBeTruthy();
        expect(first.transferId).toBe(second.transferId);
        expect(first.amount.toCents()).toBe(15025);
        expect(second.amount.toCents()).toBe(15025);
      });
    },
  );

  it.each(['amount', 'date', 'iban', 'pending', 'refund'] as const)(
    'does not link a normalized counterpart with incompatible %s',
    async (reason) => {
      await withSyntheticBankOwner(async (owner) => {
        const { source, target } = await createAccounts(owner);
        const first = await writeLeg({
          owner,
          accountId: source,
          transactionType: TRANSACTION_TYPES.expense,
          counterparty: reason === 'iban' ? 'FI-WRONG' : 'FI-TARGET',
        });
        const second = await writeLeg({
          owner,
          accountId: target,
          transactionType: TRANSACTION_TYPES.income,
          amount: reason === 'amount' ? '150.24' : '150.25',
          time: reason === 'date' ? new Date('2026-01-20T10:00:00.000Z') : undefined,
          status: reason === 'pending' ? 'PDNG' : 'BOOK',
        });
        if (reason === 'refund') await second.update({ refundLinked: true });
        expect(await autoLinkTransfers({ userId: owner.id, transactionIds: [first.id] })).toEqual(new Set());
        await Promise.all([first.reload(), second.reload()]);
        expect(first.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
        expect(second.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
        expect(first.transferId).toBeNull();
        expect(second.transferId).toBeNull();
        expect(first.amount.toCents()).toBe(15025);
        expect(second.amount.toCents()).toBe(reason === 'amount' ? 15024 : 15025);
      });
    },
  );

  it('matches the unique candidate and leaves a rival outside the date window unchanged', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const { source, target } = await createAccounts(owner);
      const near = await writeLeg({
        owner,
        accountId: source,
        transactionType: TRANSACTION_TYPES.expense,
        counterparty: 'FI-TARGET',
      });
      const far = await writeLeg({
        owner,
        accountId: source,
        transactionType: TRANSACTION_TYPES.expense,
        counterparty: 'FI-TARGET',
        time: new Date('2025-12-01T10:00:00.000Z'),
      });
      const income = await writeLeg({ owner, accountId: target, transactionType: TRANSACTION_TYPES.income });
      expect(await autoLinkTransfers({ userId: owner.id, transactionIds: [near.id, far.id] })).toEqual(
        new Set([near.id, income.id]),
      );
      await Promise.all([near.reload(), far.reload(), income.reload()]);
      expect(near.transferId).toBeTruthy();
      expect(near.transferId).toBe(income.transferId);
      expect(far.transferId).toBeNull();
    });
  });
});
