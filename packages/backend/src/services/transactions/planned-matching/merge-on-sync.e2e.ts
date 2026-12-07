import {
  ACCOUNT_TYPES,
  TRANSACTION_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  RESOURCE_TYPES,
  SUBSCRIPTION_FREQUENCIES,
  SUBSCRIPTION_PERIOD_STATUSES,
  type RecordId,
  SHARE_PERMISSIONS,
  TRANSACTIONS_WRITE_SCOPES,
} from '@bt/shared/types';
import { describe, expect, it, jest } from '@jest/globals';
import ResourceShares from '@models/resource-shares.model';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';
import { useSelfHost } from '@tests/helpers/self-host';
import { addDays, format, startOfDay, subDays } from 'date-fns';
import { Money } from '@common/types/money';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { createTransaction } from '@services/transactions/create-transaction';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';
import { linkAndEmitSyncedTransactions } from '@services/bank-data-providers/utils/link-and-emit-synced-transactions';
import { seedSyntheticExternalLedger } from '@tests/helpers/synthetic-bank';

import { DOMAIN_EVENTS, eventBus } from '../../common/event-bus';

const readExternalData = async ({ id }: { id: string }) => {
  const row = await Transactions.findByPk(id);
  return (row!.externalData ?? {}) as {
    plannedMerge?: { mergedAt?: string };
    rawTransaction?: { status?: string };
  };
};

const nonDefaultCategoryId = async () => {
  const categories = await helpers.getCategoriesList();
  const other = categories.find((category) => category.id !== global.DEFAULT_CATEGORY_ID);
  if (!other) throw new Error('Expected the test user to have more than one category');
  return other.id;
};

type NormalizedFeed = { id: string; amount: number; time: Date; description: string; receiptId?: string; balance?: number };
const buildIncoming = (row: Omit<NormalizedFeed, 'id'>): NormalizedFeed => ({ ...row, id: generateRandomRecordId() });
const syncAccount = async ({ accountId, transactions }: { accountId: RecordId; connectionId: string; transactions: NormalizedFeed[] }) => {
  const owner = await helpers.getUserInfo({ raw: true });
  const transactionIds: RecordId[] = [];
  for (const tx of transactions) {
    const result = await createTransaction({
      userId: owner.id,
      accountId,
      accountType: ACCOUNT_TYPES.monobank,
      categoryId: owner.defaultCategoryId,
      amount: Money.fromCents(Math.abs(tx.amount)),
      transactionType: tx.amount < 0 ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income,
      transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
      originalId: tx.id,
      note: tx.description,
      externalReference: tx.receiptId,
      externalData: tx.balance === undefined ? {} : { balance: tx.balance },
      time: tx.time,
      matchPlanned: true,
    });
    if (!result.mergedIntoPlanned) transactionIds.push(result[0]!.id);
  }
  await linkAndEmitSyncedTransactions({ userId: owner.id, accountId, transactionIds });
};

const listAccountTransactions = ({ accountId }: { accountId: RecordId }) =>
  helpers.getTransactions({ accountIds: [accountId], raw: true });

/**
 * Matching requires the provider account to already hold one real transaction. A sync into an
 * account without one counts as an initial pull and never merges.
 */
const anchoredAccount = async ({ anchorTime }: { anchorTime: Date }) => {
  const { account, connectionId, transactions } = await seedSyntheticExternalLedger({ currencyCode: 'UAH', entries: [{ amount: '12.34', transactionType: TRANSACTION_TYPES.expense, time: anchorTime, note: 'ANCHOR CHARGE' }] });
  expect(transactions).toHaveLength(1);
  return { connectionId, accountId: account.id };
};

const seedHouseholdMember = async ({ ownerUserId }: { ownerUserId: number }) => {
  const member = await helpers.provisionSecondUserWithBaseCurrency();
  const memberApp = await helpers.findAppUserByEmail({ email: member.email });

  await ResourceShares.create({
    ownerUserId,
    sharedWithUserId: memberApp.id,
    resourceType: RESOURCE_TYPES.household,
    resourceId: String(ownerUserId),
    permission: SHARE_PERMISSIONS.write,
    policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.all },
    acceptedAt: new Date(),
  });

  return member;
};

useSelfHost();

describe('Planned transactions – merge on sync', () => {
  describe('Normalized incoming ledger rows', () => {
    it('merges the incoming bank transaction into the plan, files its balance history and skips the categorization batch', async () => {
      const now = new Date();
      const anchorTime = subDays(startOfDay(now), 10);
      const { connectionId, accountId } = await anchoredAccount({ anchorTime });

      const categoryId = await nonDefaultCategoryId();
      const [plan] = await helpers.createPlannedTransaction({
        payload: {
          accountId,
          amount: 250,
          time: addDays(startOfDay(now), 2).toISOString(),
          note: 'Rent',
          categoryId,
        },
        raw: true,
      });

      const bankBalance = 54321;
      const mergeDay = subDays(startOfDay(now), 1);
      const plainDay = subDays(startOfDay(now), 2);

      const merging = buildIncoming({
        amount: -25000,
        balance: bankBalance,
        time: mergeDay,
        description: 'RENT LANDLORD',
      });
      // Reference value: a plain sync row carrying the same bank balance, converted by the
      // same per-transaction layer the merged row has to reach.
      const plain = buildIncoming({
        amount: -777,
        balance: bankBalance,
        time: plainDay,
        description: 'COFFEE',
      });

      const emitSpy = jest.spyOn(eventBus, 'emit');
      let syncedIds: string[] = [];
      try {
        await syncAccount({
          connectionId,
          accountId,
          transactions: [merging, plain],
        });

        syncedIds = emitSpy.mock.calls
          .filter((call) => call[0] === DOMAIN_EVENTS.TRANSACTIONS_SYNCED)
          .flatMap((call) => (call[1] as { transactionIds: string[] }).transactionIds);
      } finally {
        emitSpy.mockRestore();
      }

      const rows = await listAccountTransactions({ accountId });
      expect(rows).toHaveLength(3);

      const plainRow = rows.find((row) => row.originalId === plain.id)!;
      expect(syncedIds).toContain(plainRow.id);
      expect(syncedIds).not.toContain(plan.id);

      const merged = rows.find((row) => row.id === plan.id)!;
      expect(merged.isPlanned).toBe(false);
      expect(merged.accountType).toBe(ACCOUNT_TYPES.monobank);
      expect(merged.categoryId).toBe(categoryId);
      expect(merged.originalId).toBe(merging.id);
      expect(merged.amount).toBe(250);
      expect(merged.note).toBe('Rent | RENT LANDLORD');

      const { plannedMerge } = await readExternalData({ id: plan.id });
      expect(typeof plannedMerge?.mergedAt).toBe('string');

      const history = await helpers.getBalanceHistory({ accountId, raw: true });
      const amountOn = ({ day }: { day: Date }) =>
        history.find((entry) => String(entry.date) === format(day, 'yyyy-MM-dd'))?.amount;

      // Both ordinary and merged rows must file the supplied native cents,
      // measured at each row's historical FX rate (not a zero placeholder).
      const owner = await helpers.getUserInfo({ raw: true });
      const expectedBalance = async (day: Date) =>
        (await calculateRefAmount({
          userId: owner.id,
          amount: Money.fromCents(bankBalance),
          date: day,
          baseCode: 'UAH',
        })).toNumber();
      expect(amountOn({ day: plainDay })).toBeGreaterThan(0);
      expect(amountOn({ day: plainDay })).toBe(await expectedBalance(plainDay));
      expect(amountOn({ day: mergeDay })).toBe(await expectedBalance(mergeDay));
      expect((await Transactions.findByPk(plan.id))!.externalData?.balance).toBe(bankBalance);

      // TRANSACTIONS_SYNCED listeners run after the sync returns; the user's category must
      // survive them.
      await helpers.sleep(1000);
      expect((await helpers.getTransactionById({ id: plan.id, raw: true }))!.categoryId).toBe(categoryId);
    }, 30000);

    it('settles the subscription period a linked plan belongs to when the bank row confirms it', async () => {
      const now = new Date();
      const anchorTime = subDays(startOfDay(now), 10);
      const { connectionId, accountId } = await anchoredAccount({ anchorTime });

      const dueDate = format(addDays(startOfDay(now), 2), 'yyyy-MM-dd');
      const subscription = await helpers.createSubscription({
        name: 'Rent',
        frequency: SUBSCRIPTION_FREQUENCIES.monthly,
        startDate: dueDate,
        dueDate,
        accountId,
        expectedAmount: 250,
        expectedCurrencyCode: global.BASE_CURRENCY.code,
        raw: true,
      });

      const [plan] = await helpers.createPlannedTransaction({
        payload: { accountId, amount: 250, time: addDays(startOfDay(now), 2).toISOString(), note: 'Rent' },
        raw: true,
      });
      await helpers.linkTransactionsToSubscription({ id: subscription.id, transactionIds: [plan!.id], raw: true });

      const before = await helpers.getSubscriptionById({ id: subscription.id, raw: true });
      expect(before.periods.find((p) => p.dueDate === dueDate)!.status).not.toBe(SUBSCRIPTION_PERIOD_STATUSES.paid);

      const incoming = buildIncoming({
        amount: -25000,
        time: subDays(startOfDay(now), 1),
        description: 'RENT LANDLORD',
      });
      await syncAccount({ connectionId, accountId, transactions: [incoming] });

      const after = await helpers.getSubscriptionById({ id: subscription.id, raw: true });
      const period = after.periods.find((p) => p.dueDate === dueDate)!;
      expect(period.status).toBe(SUBSCRIPTION_PERIOD_STATUSES.paid);
      expect(period.transactionId).toBe(plan!.id);
    }, 30000);

    it('settles the subscription period with a synced row its matching rule picks up', async () => {
      const now = new Date();
      const { connectionId, accountId } = await anchoredAccount({ anchorTime: subDays(startOfDay(now), 10) });

      const dueDate = format(subDays(startOfDay(now), 1), 'yyyy-MM-dd');
      const subscription = await helpers.createSubscription({
        name: 'Netflix',
        frequency: SUBSCRIPTION_FREQUENCIES.monthly,
        startDate: dueDate,
        dueDate,
        accountId,
        expectedAmount: 10,
        expectedCurrencyCode: global.BASE_CURRENCY.code,
        matchingRules: { rules: [{ field: 'note', operator: 'contains_any', value: ['netflix'] }] },
        raw: true,
      });

      const incoming = buildIncoming({
        amount: -1000,
        time: subDays(startOfDay(now), 1),
        description: 'NETFLIX.COM',
      });
      await syncAccount({ connectionId, accountId, transactions: [incoming] });

      const synced = (await listAccountTransactions({ accountId })).find((tx) => tx.note === 'NETFLIX.COM')!;
      const after = await helpers.getSubscriptionById({ id: subscription.id, raw: true });
      const period = after.periods.find((p) => p.dueDate === dueDate)!;
      expect(period.status).toBe(SUBSCRIPTION_PERIOD_STATUSES.paid);
      expect(period.transactionId).toBe(synced.id);
    }, 30000);

    it('carries the bank receipt id onto the merged plan', async () => {
      const now = new Date();
      const anchorTime = subDays(startOfDay(now), 10);
      const { connectionId, accountId } = await anchoredAccount({ anchorTime });

      const [plan] = await helpers.createPlannedTransaction({
        payload: {
          accountId,
          amount: 250,
          time: addDays(startOfDay(now), 2).toISOString(),
          note: 'Rent',
        },
        raw: true,
      });

      const incoming = buildIncoming({
        amount: -25000,
        time: subDays(startOfDay(now), 1),
        description: 'RENT LANDLORD',
        receiptId: 'MRGE-1111-2222-3333',
      });
      await syncAccount({ connectionId, accountId, transactions: [incoming] });

      const merged = (await listAccountTransactions({ accountId })).find((row) => row.id === plan.id)!;
      expect(merged.isPlanned).toBe(false);
      expect(merged.externalReference).toBe('MRGE-1111-2222-3333');
    });

    it('keeps the reference the user put on the plan over the bank receipt id', async () => {
      const now = new Date();
      const anchorTime = subDays(startOfDay(now), 10);
      const { connectionId, accountId } = await anchoredAccount({ anchorTime });

      const [plan] = await helpers.createPlannedTransaction({
        payload: {
          accountId,
          amount: 250,
          time: addDays(startOfDay(now), 2).toISOString(),
          note: 'Rent',
          externalReference: 'PLAN-REF',
        },
        raw: true,
      });

      const incoming = buildIncoming({
        amount: -25000,
        time: subDays(startOfDay(now), 1),
        description: 'RENT LANDLORD',
        receiptId: 'MRGE-4444-5555-6666',
      });
      await syncAccount({ connectionId, accountId, transactions: [incoming] });

      const merged = (await listAccountTransactions({ accountId })).find((row) => row.id === plan.id)!;
      expect(merged.isPlanned).toBe(false);
      expect(merged.externalReference).toBe('PLAN-REF');
    });

    describe('shared accounts', () => {
      it('hides the owner plan from a member until the sync turns it into a real row', async () => {
        const now = new Date();
        const anchorTime = subDays(startOfDay(now), 10);
        const { connectionId, accountId } = await anchoredAccount({
          anchorTime,
        });

        const account = await helpers.getAccount({ id: accountId, raw: true });
        const member = await seedHouseholdMember({
          ownerUserId: account.userId,
        });

        const [plan] = await helpers.createPlannedTransaction({
          payload: {
            accountId,
            amount: 250,
            time: addDays(startOfDay(now), 2).toISOString(),
            note: 'Rent',
          },
          raw: true,
        });

        const beforeSync = await helpers.asUser({
          cookies: member.cookies,
          fn: () => listAccountTransactions({ accountId }),
        });
        expect(beforeSync.map((row) => row.id)).not.toContain(plan.id);

        const incoming = buildIncoming({
          amount: -25000,
          time: subDays(startOfDay(now), 1),
          description: 'RENT LANDLORD',
        });
        await syncAccount({
          connectionId,
          accountId,
          transactions: [incoming],
        });

        const afterSync = await helpers.asUser({
          cookies: member.cookies,
          fn: () => listAccountTransactions({ accountId }),
        });
        const visible = afterSync.find((row) => row.id === plan.id);
        expect(visible).toBeDefined();
        expect(visible!.isPlanned).toBe(false);
        expect(visible!.originalId).toBe(incoming.id);
      });
    });
  });

});
