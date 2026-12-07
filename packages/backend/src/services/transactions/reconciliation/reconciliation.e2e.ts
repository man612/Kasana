import {
  RECONCILIATION_MERGE_MAX,
  ACCOUNT_TYPES,
  BANK_PROVIDER_TYPE,
  RecordId,
  SUBSCRIPTION_FREQUENCIES,
  SUBSCRIPTION_PERIOD_STATUSES,
  TRANSACTION_TRASH_RETENTION_DAYS,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  TransactionModel,
} from '@bt/shared/types';
import { NONEXISTENT_ID, generateRandomRecordId } from '@common/lib/record-id-helpers';
import Accounts from '@models/accounts.model';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import { transactionsTrashPurgeCron } from '@root/crons/transactions-trash-purge';
import { createTransaction } from '@services/transactions/create-transaction';
import * as helpers from '@tests/helpers';
import { useSelfHost } from '@tests/helpers/self-host';
import { seedSyntheticBankAccount, seedSyntheticBankConnection } from '@tests/helpers/synthetic-bank';
import { format, subDays } from 'date-fns';

const daysAgo = ({ days }: { days: number }) => format(subDays(new Date(), days), 'yyyy-MM-dd');

const booked = ({ ref, amount, days = 3 }: { ref: string; amount: string; days?: number }): StoredReconciliationFixture => ({
  entryReference: ref,
  amount,
  currency: 'EUR',
  isExpense: true,
  bookingDate: daysAgo({ days }),
  counterpartyIban: null,
});

const pending = ({ amount, days }: { amount: string; days: number }): StoredReconciliationFixture => ({
  amount,
  currency: 'EUR',
  isExpense: true,
  transactionDate: daysAgo({ days }),
  counterpartyIban: null,
  status: 'PDNG',
});

const STUCK_FIXTURES = [
  pending({ amount: '12.00', days: 20 }),
  booked({ ref: 'booked-copy', amount: '12.50', days: 18 }),
  pending({ amount: '30.00', days: 100 }),
  pending({ amount: '7.00', days: 2 }),
];

const listIds = async ({ accountId }: { accountId: RecordId }) =>
  (await helpers.getTransactions({ accountIds: [accountId], raw: true })).map((tx) => tx.id).toSorted();

const liveIdsWithAmount = async ({ accountId, amount }: { accountId: RecordId; amount: number }) =>
  ((await helpers.getTransactions({ accountIds: [accountId], raw: true })) as unknown as TransactionModel[])
    .filter((tx) => tx.amount === amount)
    .map((tx) => tx.id);

const accountTypesById = async ({ accountId }: { accountId: RecordId }) =>
  new Map(
    ((await helpers.getTransactions({ accountIds: [accountId], raw: true })) as unknown as TransactionModel[]).map(
      (tx) => [tx.id, tx.accountType],
    ),
  );

type StoredReconciliationFixture = {
  amount: string;
  isExpense: boolean;
  entryReference?: string;
  currency?: string;
  counterpartyIban?: string | null;
  bookingDate?: string;
  transactionDate?: string;
  status?: string;
};

/** Seed normalized rows through the real ledger service, not OAuth or a bank client. */
async function setupStoredRows({
  transactions,
  accountCount = 1,
}: {
  transactions: StoredReconciliationFixture[];
  accountCount?: number;
}) {
  const owner = await helpers.getUserInfo({ raw: true });
  await helpers.addUserCurrencies({ currencyCodes: ['EUR'], raw: true });
  const connection = await seedSyntheticBankConnection({ userId: owner.id, providerType: BANK_PROVIDER_TYPE.ENABLE_BANKING });
  const accountIds: RecordId[] = [];
  const rowsByAccount: Array<Awaited<ReturnType<typeof createTransaction>>[0][]> = [];

  for (let index = 0; index < accountCount; index++) {
    const accountId = await seedSyntheticBankAccount({
      userId: owner.id,
      connectionId: connection.id,
      currencyCode: 'EUR',
    });
    accountIds.push(accountId);
    const rows: Awaited<ReturnType<typeof createTransaction>>[0][] = [];
    for (const tx of transactions) {
      const day = tx.bookingDate ?? tx.transactionDate;
      if (!day) throw new Error('Expected a normalized transaction date');
      const [row] = await createTransaction({
        userId: owner.id,
        accountId,
        accountType: ACCOUNT_TYPES.enableBanking,
        categoryId: owner.defaultCategoryId,
        amount: Money.fromDecimal(tx.amount),
        transactionType: tx.isExpense ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income,
        transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
        time: new Date(`${day}T00:00:00.000Z`),
        note: 'Synthetic reconciliable row',
        originalId: generateRandomRecordId(),
        externalData: { merchantName: 'Synthetic merchant', rawTransaction: { status: tx.status ?? 'BOOK' } },
      });
      rows.push(row);
    }
    rowsByAccount.push(rows);
  }

  const byAmount = ({ amount }: { amount: number }) => {
    const row = rowsByAccount[0]?.find((tx) => tx.amount.toNumber() === amount);
    if (!row) throw new Error(`No normalized fixture with amount ${amount}`);
    return row;
  };

  return { connectionId: connection.id, accountId: accountIds[0]!, accountIds, byAmount };
}

const trackerTxIds = async ({ trackerId }: { trackerId: RecordId }) =>
  (await helpers.getTransactions({ trackerIds: [trackerId], raw: true })).map((tx) => tx.id);

const groupTxIds = async ({ groupId }: { groupId: RecordId }) =>
  ((await helpers.getTransactionGroupById({ id: groupId, raw: true })).transactions ?? [])
    .map((tx) => tx.id)
    .toSorted();

const subscriptionTxIds = async ({ subscriptionId }: { subscriptionId: RecordId }) =>
  (await helpers.getSubscriptionById({ id: subscriptionId, raw: true })).transactions.map((tx) => tx.id);

const createTracker = async ({ name, transactionIds }: { name: string; transactionIds: RecordId[] }) => {
  const tracker = await helpers.createTracker({ name, raw: true });
  await helpers.addTransactionsToTracker({ id: tracker.id, payload: { transactionIds } });
  return tracker.id as RecordId;
};

const createGroup = async ({ transactionIds }: { transactionIds: RecordId[] }) =>
  (await helpers.createTransactionGroup({ payload: { name: 'Group', transactionIds }, raw: true })).id as RecordId;

const createSubscription = async ({
  name,
  transactionIds,
  dueDate,
}: {
  name: string;
  transactionIds: RecordId[];
  dueDate?: string;
}) => {
  const subscription = await helpers.createSubscription({
    name,
    frequency: SUBSCRIPTION_FREQUENCIES.monthly,
    startDate: daysAgo({ days: 60 }),
    dueDate,
    expectedAmount: 10,
    expectedCurrencyCode: 'EUR',
    raw: true,
  });
  if (transactionIds.length) {
    const linked = await helpers.linkTransactionsToSubscription({ id: subscription.id, transactionIds });
    expect(linked.statusCode).toBe(200);
  }
  return subscription.id as RecordId;
};

const payNextPeriod = async ({
  subscriptionId,
  transactionId,
}: {
  subscriptionId: RecordId;
  transactionId: RecordId;
}) => {
  const { periods } = await helpers.getSubscriptionPeriods({ id: subscriptionId, raw: true });
  const period = periods.find(
    (p) => p.status !== SUBSCRIPTION_PERIOD_STATUSES.paid && p.status !== SUBSCRIPTION_PERIOD_STATUSES.skipped,
  )!;
  await helpers.markSubscriptionPeriodPaid({ id: subscriptionId, periodId: period.id, transactionId, raw: true });
  return period.id;
};

const periodTxId = async ({ subscriptionId, periodId }: { subscriptionId: RecordId; periodId: string }) =>
  (await helpers.getSubscriptionPeriods({ id: subscriptionId, raw: true })).periods.find((p) => p.id === periodId)!
    .transactionId;

const historyEvents = async () =>
  (await helpers.getReconciliationHistory({ raw: true })).map((event) => ({
    type: event.type,
    survivorId: event.survivor?.id ?? null,
    ids: event.transactions.map((tx) => tx.id).toSorted(),
  }));

useSelfHost();

describe('Transactions reconciliation', () => {
  describe('POST /transactions/reconciliation/remove', () => {
    it('hides locally removed rows and retains the other ledger row', async () => {
      const { accountId, byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '20.00' })] });
      const removed = byAmount({ amount: 10 });
      const result = await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });
      expect(result.removedIds).toEqual([removed.id]);
      expect(await listIds({ accountId })).toEqual([byAmount({ amount: 20 }).id]);
    });

    it('detaches tracker, group and subscription links, and restore does not bring them back', async () => {
      const fixed = [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '20.00' })];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const target = byAmount({ amount: 10 });

      const trackerId = await createTracker({ name: 'Trip', transactionIds: [target.id] });
      const groupId = await createGroup({ transactionIds: [target.id, byAmount({ amount: 20 }).id] });
      const subscriptionId = await createSubscription({ name: 'Gym', transactionIds: [target.id] });

      await helpers.reconciliationRemove({ transactionIds: [target.id], raw: true });

      expect((await helpers.getTransactionGroupById({ id: groupId })).statusCode).toBe(404);
      expect(await subscriptionTxIds({ subscriptionId })).toEqual([]);

      await helpers.reconciliationRestore({ transactionIds: [target.id], raw: true });

      expect(await trackerTxIds({ trackerId })).toEqual([]);
      expect(await subscriptionTxIds({ subscriptionId })).toEqual([]);
    });

    it('rejects system, planned, transfer and refund-linked rows', async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '30.00' }),
        booked({ ref: 'r2', amount: '40.00' }),
        { ...booked({ ref: 'r3', amount: '5.00' }), isExpense: false },
      ];
      const { accountId, byAmount } = await setupStoredRows({ transactions: fixed });

      const systemAccount = await helpers.createAccount({ raw: true });
      const [systemTx] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({ accountId: systemAccount.id }),
        raw: true,
      });
      const [systemIncome] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: systemAccount.id,
          amount: 30,
          transactionType: TRANSACTION_TYPES.income,
        }),
        raw: true,
      });
      const [planned] = await helpers.createPlannedTransaction({
        payload: { accountId, amount: 50, time: new Date().toISOString() },
        raw: true,
      });
      await helpers.linkTransactions({ payload: { ids: [[byAmount({ amount: 30 }).id, systemIncome.id]] }, raw: true });
      await helpers.createSingleRefund({
        originalTxId: byAmount({ amount: 40 }).id,
        refundTxId: byAmount({ amount: 5 }).id,
      });

      for (const id of [
        systemTx.id,
        planned.id,
        byAmount({ amount: 30 }).id,
        byAmount({ amount: 40 }).id,
        byAmount({ amount: 5 }).id,
      ]) {
        const res = await helpers.reconciliationRemove({ transactionIds: [id as RecordId] });
        expect(res.statusCode).toBe(422);
      }
    });

    it('rejects a refund whose original is in the Trash', async () => {
      const { byAmount } = await setupStoredRows({
        transactions: [{ ...booked({ ref: 'r1', amount: '5.00' }), isExpense: false }],
      });
      const systemAccount = await helpers.createAccount({ raw: true });
      const [purchase] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({ accountId: systemAccount.id, amount: 30 }),
        raw: true,
      });
      const refund = byAmount({ amount: 5 });
      expect((await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: refund.id })).statusCode).toBe(
        200,
      );
      expect((await helpers.deleteTransaction({ id: purchase.id })).statusCode).toBe(200);

      const res = await helpers.reconciliationRemove({ transactionIds: [refund.id as RecordId] });
      expect(res.statusCode).toBe(422);
    });

    it('validates the payload and unknown ids', async () => {
      expect((await helpers.reconciliationRemove({ transactionIds: [] })).statusCode).toBe(422);
      expect((await helpers.reconciliationRemove({ transactionIds: [NONEXISTENT_ID] })).statusCode).toBe(404);
    });

    it('rejects a row linked to a portfolio', async () => {
      const { byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' })] });
      const portfolio = await helpers.createPortfolio({
        payload: helpers.buildPortfolioPayload({ name: 'Broker' }),
        raw: true,
      });
      const linked = await helpers.linkTransactionToPortfolio({
        transactionId: byAmount({ amount: 10 }).id,
        payload: { portfolioId: portfolio.id },
      });
      expect(linked.statusCode).toBe(200);

      expect((await helpers.reconciliationRemove({ transactionIds: [byAmount({ amount: 10 }).id] })).statusCode).toBe(
        422,
      );
    });

    it('clears the subscription period the removed row paid', async () => {
      const { byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' })] });
      const removed = byAmount({ amount: 10 });
      const subscriptionId = await createSubscription({
        name: 'Gym',
        transactionIds: [],
        dueDate: daysAgo({ days: 60 }),
      });
      const periodId = await payNextPeriod({ subscriptionId, transactionId: removed.id });
      expect(await periodTxId({ subscriptionId, periodId })).toBe(removed.id);

      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });

      expect(await periodTxId({ subscriptionId, periodId })).toBeNull();
    });

    it('returns 404 for an already removed row and leaves history unchanged', async () => {
      const fixed = [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '11.00' })];
      const { accountId, byAmount } = await setupStoredRows({ transactions: fixed });
      const [removed, live] = [byAmount({ amount: 10 }), byAmount({ amount: 11 })];
      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });
      const historyBefore = await historyEvents();

      expect((await helpers.reconciliationRemove({ transactionIds: [removed.id] })).statusCode).toBe(404);
      expect(
        (await helpers.reconciliationMerge({ transactionIds: [live.id, removed.id], survivorId: live.id })).statusCode,
      ).toBe(404);
      expect(
        (await helpers.reconciliationMerge({ transactionIds: [live.id, removed.id], survivorId: removed.id }))
          .statusCode,
      ).toBe(404);

      expect(await historyEvents()).toEqual(historyBefore);
      expect(await listIds({ accountId })).toEqual([live.id]);
    });
  });

  describe('POST /transactions/reconciliation/merge', () => {
    it('keeps the survivor, removes the rest and records a merge in history', async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '10.00' }),
        booked({ ref: 'r2', amount: '11.00' }),
        booked({ ref: 'r3', amount: '12.00' }),
      ];
      const { accountId, byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, a, b] = [byAmount({ amount: 10 }), byAmount({ amount: 11 }), byAmount({ amount: 12 })];

      const result = await helpers.reconciliationMerge({
        transactionIds: [survivor.id, a.id, b.id],
        survivorId: survivor.id,
        raw: true,
      });

      expect(result.removedIds.toSorted()).toEqual([a.id, b.id].toSorted());
      expect(await listIds({ accountId })).toEqual([survivor.id]);

      const history = await helpers.getReconciliationHistory({ raw: true });
      expect(history).toHaveLength(1);
      expect(history[0]!.type).toBe('merge');
      expect(history[0]!.survivor?.id).toBe(survivor.id);
      expect(history[0]!.transactions.map((tx) => tx.id).toSorted()).toEqual([a.id, b.id].toSorted());
    });

    it('moves links of removed rows onto a survivor that has none', async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '10.00' }),
        booked({ ref: 'r2', amount: '11.00' }),
        booked({ ref: 'r3', amount: '12.00' }),
      ];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, removed, other] = [byAmount({ amount: 10 }), byAmount({ amount: 11 }), byAmount({ amount: 12 })];

      const trackerId = await createTracker({ name: 'Trip', transactionIds: [removed.id] });
      const groupId = await createGroup({ transactionIds: [removed.id, other.id] });
      const subscriptionId = await createSubscription({ name: 'Gym', transactionIds: [removed.id] });

      await helpers.reconciliationMerge({
        transactionIds: [survivor.id, removed.id],
        survivorId: survivor.id,
        raw: true,
      });

      expect(await trackerTxIds({ trackerId })).toEqual([survivor.id]);
      expect(await groupTxIds({ groupId })).toEqual([survivor.id, other.id].toSorted());
      expect(await subscriptionTxIds({ subscriptionId })).toEqual([survivor.id]);
    });

    it('drops links the survivor already shares with the removed rows', async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '10.00' }),
        booked({ ref: 'r2', amount: '11.00' }),
        booked({ ref: 'r3', amount: '12.00' }),
      ];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, removed, other] = [byAmount({ amount: 10 }), byAmount({ amount: 11 }), byAmount({ amount: 12 })];

      const trackerId = await createTracker({ name: 'Trip', transactionIds: [survivor.id, removed.id] });
      const groupId = await createGroup({ transactionIds: [survivor.id, removed.id, other.id] });
      const subscriptionId = await createSubscription({ name: 'Gym', transactionIds: [survivor.id, removed.id] });

      await helpers.reconciliationMerge({
        transactionIds: [survivor.id, removed.id],
        survivorId: survivor.id,
        raw: true,
      });

      expect(await trackerTxIds({ trackerId })).toEqual([survivor.id]);
      expect(await groupTxIds({ groupId })).toEqual([survivor.id, other.id].toSorted());
      expect(await subscriptionTxIds({ subscriptionId })).toEqual([survivor.id]);
    });

    it('rejects merges whose links conflict', async () => {
      const fixed = Array.from({ length: 8 }, (_, i) => booked({ ref: `r${i + 1}`, amount: `${i + 1}0.00` }));
      const { accountId, byAmount } = await setupStoredRows({ transactions: fixed });
      const t = ({ n }: { n: number }) => byAmount({ amount: n * 10 }).id;

      await createTracker({ name: 'B1', transactionIds: [t({ n: 1 })] });
      await createTracker({ name: 'B2', transactionIds: [t({ n: 2 })] });
      await createGroup({ transactionIds: [t({ n: 3 }), t({ n: 5 })] });
      await createGroup({ transactionIds: [t({ n: 4 }), t({ n: 6 })] });
      await createSubscription({ name: 'S1', transactionIds: [t({ n: 7 })] });
      await createSubscription({ name: 'S2', transactionIds: [t({ n: 8 })] });

      const cases: [RecordId[], RecordId][] = [
        [[t({ n: 1 }), t({ n: 2 })], t({ n: 1 })],
        [[t({ n: 3 }), t({ n: 4 })], t({ n: 3 })],
        [[t({ n: 1 }), t({ n: 5 }), t({ n: 6 })], t({ n: 1 })],
        [[t({ n: 7 }), t({ n: 8 })], t({ n: 7 })],
      ];
      for (const [transactionIds, survivorId] of cases) {
        expect((await helpers.reconciliationMerge({ transactionIds, survivorId })).statusCode).toBe(422);
      }

      expect(await listIds({ accountId })).toHaveLength(8);
    });

    it('adds the survivor to every tracker of the removed rows', async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '10.00' }),
        booked({ ref: 'r2', amount: '11.00' }),
        booked({ ref: 'r3', amount: '12.00' }),
      ];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, a, b] = [byAmount({ amount: 10 }), byAmount({ amount: 11 }), byAmount({ amount: 12 })];
      const trackerA = await createTracker({ name: 'A', transactionIds: [a.id] });
      const trackerB = await createTracker({ name: 'B', transactionIds: [b.id] });

      await helpers.reconciliationMerge({
        transactionIds: [survivor.id, a.id, b.id],
        survivorId: survivor.id,
        raw: true,
      });

      expect(await trackerTxIds({ trackerId: trackerA })).toEqual([survivor.id]);
      expect(await trackerTxIds({ trackerId: trackerB })).toEqual([survivor.id]);
    });

    it('moves an active subscription link onto a survivor that was unlinked from that subscription', async () => {
      const fixed = [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '11.00' })];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, removed] = [byAmount({ amount: 10 }), byAmount({ amount: 11 })];
      const subscriptionId = await createSubscription({ name: 'Gym', transactionIds: [survivor.id, removed.id] });
      await helpers.unlinkTransactionsFromSubscription({
        id: subscriptionId,
        transactionIds: [survivor.id],
        raw: true,
      });

      const res = await helpers.reconciliationMerge({
        transactionIds: [survivor.id, removed.id],
        survivorId: survivor.id,
      });

      expect(res.statusCode).toBe(200);
      expect(await subscriptionTxIds({ subscriptionId })).toEqual([survivor.id]);
    });

    it('moves the subscription period a removed row paid onto the survivor', async () => {
      const fixed = [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '11.00' })];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, removed] = [byAmount({ amount: 10 }), byAmount({ amount: 11 })];
      const subscriptionId = await createSubscription({
        name: 'Gym',
        transactionIds: [],
        dueDate: daysAgo({ days: 60 }),
      });
      const periodId = await payNextPeriod({ subscriptionId, transactionId: removed.id });

      await helpers.reconciliationMerge({
        transactionIds: [survivor.id, removed.id],
        survivorId: survivor.id,
        raw: true,
      });

      expect(await periodTxId({ subscriptionId, periodId })).toBe(survivor.id);
    });

    it('rejects a merge when the survivor and a removed row pay different periods', async () => {
      const fixed = [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '11.00' })];
      const { byAmount } = await setupStoredRows({ transactions: fixed });
      const [survivor, removed] = [byAmount({ amount: 10 }), byAmount({ amount: 11 })];
      const subscriptionId = await createSubscription({
        name: 'Gym',
        transactionIds: [],
        dueDate: daysAgo({ days: 60 }),
      });
      const survivorPeriodId = await payNextPeriod({ subscriptionId, transactionId: survivor.id });
      const removedPeriodId = await payNextPeriod({ subscriptionId, transactionId: removed.id });

      const res = await helpers.reconciliationMerge({
        transactionIds: [survivor.id, removed.id],
        survivorId: survivor.id,
      });

      expect(res.statusCode).toBe(422);
      expect(await periodTxId({ subscriptionId, periodId: survivorPeriodId })).toBe(survivor.id);
      expect(await periodTxId({ subscriptionId, periodId: removedPeriodId })).toBe(removed.id);
    });

    it('rejects a pending survivor when a removed row is settled', async () => {
      const { byAmount } = await setupStoredRows({ transactions: STUCK_FIXTURES });
      const [pendingTx, bookedTx] = [byAmount({ amount: 12 }), byAmount({ amount: 12.5 })];
      const transactionIds = [pendingTx.id, bookedTx.id];

      expect((await helpers.reconciliationMerge({ transactionIds, survivorId: pendingTx.id })).statusCode).toBe(422);
      expect((await helpers.reconciliationMerge({ transactionIds, survivorId: bookedTx.id })).statusCode).toBe(200);
    });

    it('rejects an invalid selection', async () => {
      const overCap = RECONCILIATION_MERGE_MAX + 1;
      const fixed = Array.from({ length: overCap }, (_, i) => booked({ ref: `r${i + 1}`, amount: `${10 + i}.00` }));
      const { byAmount, accountIds } = await setupStoredRows({
        transactions: fixed,
        accountCount: 2,
      });
      const [a, b] = [byAmount({ amount: 10 }), byAmount({ amount: 11 })];
      const [otherAccountTx] = await helpers.getTransactions({ accountIds: [accountIds[1]!], raw: true });
      const [systemTx] = await helpers.createTransaction({ raw: true });

      const invalid: [RecordId[], RecordId, number][] = [
        [[a.id], a.id, 422],
        [[a.id, b.id], systemTx.id as RecordId, 422],
        [[a.id, systemTx.id as RecordId], a.id, 422],
        [[a.id, otherAccountTx!.id as RecordId], a.id, 422],
        [[a.id, NONEXISTENT_ID], a.id, 404],
        [Array.from({ length: overCap }, (_, i) => byAmount({ amount: 10 + i }).id), a.id, 422],
      ];
      for (const [transactionIds, survivorId, status] of invalid) {
        expect((await helpers.reconciliationMerge({ transactionIds, survivorId })).statusCode).toBe(status);
      }
    });
  });

  describe('POST /transactions/reconciliation/restore', () => {
    it('brings removed and merged rows back and clears them from history', async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '10.00' }),
        booked({ ref: 'r2', amount: '11.00' }),
        booked({ ref: 'r3', amount: '12.00' }),
      ];
      const { accountId, byAmount } = await setupStoredRows({ transactions: fixed });
      const [a, b, c] = [byAmount({ amount: 10 }), byAmount({ amount: 11 }), byAmount({ amount: 12 })];
      const balance = async () => (await helpers.getAccount({ id: accountId, raw: true })).currentBalance;
      const balanceBefore = await balance();

      await helpers.reconciliationRemove({ transactionIds: [a.id], raw: true });
      await helpers.reconciliationMerge({ transactionIds: [b.id, c.id], survivorId: b.id, raw: true });
      expect(await helpers.getReconciliationHistory({ raw: true })).toHaveLength(2);
      expect(await balance()).toEqual(balanceBefore);

      const result = await helpers.reconciliationRestore({ transactionIds: [a.id, c.id], raw: true });

      expect(result.restoredIds.toSorted()).toEqual([a.id, c.id].toSorted());
      expect(await listIds({ accountId })).toEqual([a.id, b.id, c.id].toSorted());
      expect(await helpers.getReconciliationHistory({ raw: true })).toEqual([]);
      expect(await balance()).toEqual(balanceBefore);
    });

    it('restores a removed row after its account is unlinked from the bank', async () => {
      const { accountId, byAmount } = await setupStoredRows({
        transactions: [booked({ ref: 'r1', amount: '10.00' }), booked({ ref: 'r2', amount: '20.00' })],
      });
      const removed = byAmount({ amount: 10 });
      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });
      await helpers.unlinkAccountFromBankConnection({ id: accountId, raw: true });
      const balance = async () => (await helpers.getAccount({ id: accountId, raw: true })).currentBalance;
      const balanceBefore = await balance();

      expect((await helpers.reconciliationRestore({ transactionIds: [removed.id] })).statusCode).toBe(200);

      const restored = (
        (await helpers.getTransactions({ accountIds: [accountId], raw: true })) as unknown as TransactionModel[]
      ).find((tx) => tx.id === removed.id);
      expect(restored?.accountType).toBe(ACCOUNT_TYPES.system);
      expect(await helpers.getReconciliationHistory({ raw: true })).toEqual([]);
      expect(await balance()).toEqual(balanceBefore);
    });

    it('restores a removed row with its payee merged and its category replaced while it was removed', async () => {
      const { byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' })] });
      const removed = byAmount({ amount: 10 });
      const sourcePayee = await helpers.createPayee({ payload: { name: 'Old Payee' }, raw: true });
      const targetPayee = await helpers.createPayee({ payload: { name: 'New Payee' }, raw: true });
      const category = await helpers.addCustomCategory({ name: 'Old Category', color: '#FF0000', raw: true });
      const replacement = await helpers.addCustomCategory({ name: 'New Category', color: '#0000FF', raw: true });
      const updated = await helpers.updateTransaction({
        id: removed.id,
        payload: { payeeId: sourcePayee.id, categoryId: category.id },
      });
      expect(updated.statusCode).toBe(200);

      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });
      expect((await helpers.mergePayees({ sourceId: sourcePayee.id, targetId: targetPayee.id })).statusCode).toBe(200);
      const deleted = await helpers.deleteCustomCategory({
        categoryId: category.id,
        replaceWithCategoryId: replacement.id,
        raw: false,
      });
      expect(deleted.statusCode).toBe(200);
      await helpers.reconciliationRestore({ transactionIds: [removed.id], raw: true });

      const restored = await helpers.getTransactionById({ id: removed.id, raw: true });
      expect(restored!.payeeId).toBe(targetPayee.id);
      expect(restored!.categoryId).toBe(replacement.id);
    });

    it('restores a row removed before a base-currency change with ref values in the new base currency', async () => {
      const { byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' })] });
      const removed = byAmount({ amount: 10 });
      expect(removed.refCurrencyCode).not.toBe('EUR');
      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });

      const status = await helpers.changeBaseCurrencyAndWait({ newCurrencyCode: 'EUR' });
      helpers.expectBaseCurrencyChangeCompleted(status);
      await helpers.reconciliationRestore({ transactionIds: [removed.id], raw: true });

      const restored = (await helpers.getTransactionById({ id: removed.id, raw: true }))!;
      expect(restored.refCurrencyCode).toBe('EUR');
      expect(restored.refAmount).toEqual(restored.amount);
    });

    it('rejects rows that are not removed and an empty payload', async () => {
      const { byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' })] });

      expect((await helpers.reconciliationRestore({ transactionIds: [byAmount({ amount: 10 }).id] })).statusCode).toBe(
        404,
      );
      expect((await helpers.reconciliationRestore({ transactionIds: [] })).statusCode).toBe(422);
    });
  });

  describe('GET /transactions/reconciliation/history', () => {
    it('returns an empty list when nothing was removed', async () => {
      expect(await helpers.getReconciliationHistory({ raw: true })).toEqual([]);
    });

    it('records a plain removal', async () => {
      const { byAmount } = await setupStoredRows({ transactions: [booked({ ref: 'r1', amount: '10.00' })] });
      await helpers.reconciliationRemove({ transactionIds: [byAmount({ amount: 10 }).id], raw: true });

      const [event] = await helpers.getReconciliationHistory({ raw: true });
      expect(event!.type).toBe('remove');
      expect(event!.survivor).toBeNull();
      expect(event!.transactions.map((tx) => tx.id)).toEqual([byAmount({ amount: 10 }).id]);
    });

    it('sends a normal delete to the Trash, never to reconciliation history', async () => {
      const [tx] = await helpers.createTransaction({ raw: true });

      expect((await helpers.deleteTransaction({ id: tx.id })).statusCode).toBe(200);

      expect(await helpers.getReconciliationHistory({ raw: true })).toEqual([]);
      expect((await helpers.reconciliationRestore({ transactionIds: [tx.id as RecordId] })).statusCode).toBe(404);
      expect((await helpers.getTrash({ raw: true })).map((entry) => entry.id)).toEqual([tx.id]);
    });

    it('keeps removed rows out of the Trash and away from its purge', async () => {
      const fixture = booked({ ref: 'trash-1', amount: '14.00' });
      const { accountId, byAmount } = await setupStoredRows({ transactions: [fixture] });
      const removed = byAmount({ amount: 14 });
      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });

      expect(await helpers.getTrash({ raw: true })).toEqual([]);
      expect((await helpers.restoreTrash({ transactionIds: [removed.id] })).statusCode).toBe(404);
      expect((await helpers.deleteTrash({ transactionIds: [removed.id] })).statusCode).toBe(404);

      await helpers.backdateTrashedTransaction({ id: removed.id, days: TRANSACTION_TRASH_RETENTION_DAYS + 1 });
      expect(await transactionsTrashPurgeCron.triggerManualSync()).toEqual({ purged: 0 });

      expect(await historyEvents()).toEqual([{ type: 'remove', survivorId: null, ids: [removed.id] }]);
      expect((await helpers.reconciliationRestore({ transactionIds: [removed.id] })).statusCode).toBe(200);
      expect(await listIds({ accountId })).toEqual([removed.id]);
    });
  });

  describe('cross-user isolation', () => {
    it("hides another user's rows from every reconciliation endpoint", async () => {
      const fixed = [
        booked({ ref: 'r1', amount: '10.00' }),
        booked({ ref: 'r2', amount: '11.00' }),
        booked({ ref: 'r3', amount: '12.00' }),
        pending({ amount: '30.00', days: 20 }),
      ];
      const { accountId, byAmount } = await setupStoredRows({ transactions: fixed });
      const [removed, a, b, stuck] = [
        byAmount({ amount: 10 }),
        byAmount({ amount: 11 }),
        byAmount({ amount: 12 }),
        byAmount({ amount: 30 }),
      ];
      await helpers.reconciliationRemove({ transactionIds: [removed.id], raw: true });

      const userB = await helpers.signUpSecondUser();
      await helpers.asUser({
        cookies: userB.cookies,
        fn: async () => {
          expect((await helpers.reconciliationRemove({ transactionIds: [a.id] })).statusCode).toBe(404);
          expect(
            (await helpers.reconciliationMerge({ transactionIds: [a.id, b.id], survivorId: a.id })).statusCode,
          ).toBe(404);
          expect((await helpers.reconciliationRestore({ transactionIds: [removed.id] })).statusCode).toBe(404);
          expect(await helpers.getReconciliationHistory({ raw: true })).toEqual([]);
          expect((await helpers.keepAsBooked({ transactionIds: [stuck.id] })).statusCode).toBe(404);
          expect((await helpers.checkStuckPending({ accountId })).statusCode).toBe(404);
          expect(await helpers.getStuckPending({ raw: true })).toEqual([]);
        },
      });

      const [event] = await helpers.getReconciliationHistory({ raw: true });
      expect(event!.transactions.map((tx) => tx.id)).toEqual([removed.id]);
      const stuckItems = await helpers.getStuckPending({ raw: true });
      expect(stuckItems.map((item) => item.transaction.id)).toEqual([stuck.id]);
    });
  });

  describe('stuck pending', () => {
    it('lists pending rows older than 7 days with their best booked candidate', async () => {
      const { byAmount } = await setupStoredRows({ transactions: STUCK_FIXTURES });

      const items = await helpers.getStuckPending({ raw: true });

      expect(items).toHaveLength(2);
      const recent = items.find((item) => item.transaction.id === byAmount({ amount: 12 }).id)!;
      const old = items.find((item) => item.transaction.id === byAmount({ amount: 30 }).id)!;
      expect(recent.candidate?.id).toBe(byAmount({ amount: 12.5 }).id);
      expect(recent.canCheckWithBank).toBe(false);
      expect(recent.pendingDays).toBeGreaterThanOrEqual(19);
      expect(recent.pendingDays).toBeLessThanOrEqual(21);
      expect(old.candidate).toBeNull();
      expect(old.canCheckWithBank).toBe(false);
    });

    it('offers no candidate when the booked copy is linked as a transfer', async () => {
      const { byAmount } = await setupStoredRows({ transactions: STUCK_FIXTURES });
      const systemAccount = await helpers.createAccount({ raw: true });
      const [systemIncome] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: systemAccount.id,
          amount: 12.5,
          transactionType: TRANSACTION_TYPES.income,
        }),
        raw: true,
      });
      await helpers.linkTransactions({
        payload: { ids: [[byAmount({ amount: 12.5 }).id, systemIncome.id]] },
        raw: true,
      });

      const items = await helpers.getStuckPending({ raw: true });

      expect(items.find((item) => item.transaction.id === byAmount({ amount: 12 }).id)!.candidate).toBeNull();
    });

    it('offers no candidate when the booked copy is refund-linked', async () => {
      const { byAmount } = await setupStoredRows({
        transactions: [...STUCK_FIXTURES, { ...booked({ ref: 'refund', amount: '1.00', days: 17 }), isExpense: false }],
      });
      const refund = await helpers.createSingleRefund({
        originalTxId: byAmount({ amount: 12.5 }).id,
        refundTxId: byAmount({ amount: 1 }).id,
      });
      expect(refund.statusCode).toBe(200);

      const items = await helpers.getStuckPending({ raw: true });

      expect(items.find((item) => item.transaction.id === byAmount({ amount: 12 }).id)!.candidate).toBeNull();
    });

    it('returns an empty list without pending rows', async () => {
      expect(await helpers.getStuckPending({ raw: true })).toEqual([]);
    });

    it('keeps a pending row as booked', async () => {
      const { byAmount } = await setupStoredRows({ transactions: STUCK_FIXTURES });

      const result = await helpers.keepAsBooked({ transactionIds: [byAmount({ amount: 12 }).id], raw: true });

      expect(result.updatedIds).toEqual([byAmount({ amount: 12 }).id]);
      const items = await helpers.getStuckPending({ raw: true });
      expect(items.map((item) => item.transaction.id)).toEqual([byAmount({ amount: 30 }).id]);

      expect((await helpers.keepAsBooked({ transactionIds: [byAmount({ amount: 12.5 }).id] })).statusCode).toBe(422);
      const [systemTx] = await helpers.createTransaction({ raw: true });
      expect((await helpers.keepAsBooked({ transactionIds: [systemTx.id as RecordId] })).statusCode).toBe(422);
      expect((await helpers.keepAsBooked({ transactionIds: [NONEXISTENT_ID] })).statusCode).toBe(404);
      expect((await helpers.keepAsBooked({ transactionIds: [] })).statusCode).toBe(422);
    });

    it('denies a retired bank refresh before changing the account or pending rows', async () => {
      const { accountId } = await setupStoredRows({ transactions: STUCK_FIXTURES });
      const before = await Accounts.findByPk(accountId);
      const ids = await listIds({ accountId });
      expect((await helpers.checkStuckPending({ accountId })).statusCode).toBe(422);
      expect((await Accounts.findByPk(accountId))!.externalData).toEqual(before!.externalData);
      expect(await listIds({ accountId })).toEqual(ids);
    });

    it('rejects checking a non-bank or unknown account', async () => {
      const systemAccount = await helpers.createAccount({ raw: true });

      expect((await helpers.checkStuckPending({ accountId: systemAccount.id as RecordId })).statusCode).toBe(422);
      expect((await helpers.checkStuckPending({ accountId: NONEXISTENT_ID })).statusCode).toBe(404);
    });

    it('lists, removes and restores a stored pending row without bank access', async () => {
      const { accountId, byAmount } = await setupStoredRows({ transactions: STUCK_FIXTURES });
      const stuck = byAmount({ amount: 12 });
      expect((await helpers.getStuckPending({ raw: true })).map((item) => item.transaction.id)).toContain(stuck.id);
      expect((await helpers.reconciliationRemove({ transactionIds: [stuck.id] })).statusCode).toBe(200);
      expect(await liveIdsWithAmount({ accountId, amount: 12 })).toEqual([]);
      expect((await helpers.reconciliationRestore({ transactionIds: [stuck.id] })).statusCode).toBe(200);
      expect(await liveIdsWithAmount({ accountId, amount: 12 })).toEqual([stuck.id]);
    });
  });

  describe('local ledger after unlink', () => {
    it('keeps a formerly synced row as a system row after it moves to another manual account', async () => {
      await helpers.addUserCurrencies({ currencyCodes: ['EUR'] });
      const { accountId, byAmount } = await setupStoredRows({
        transactions: [booked({ ref: 'r1', amount: '10.00' })],
      });
      const moved = byAmount({ amount: 10 });
      await helpers.unlinkAccountFromBankConnection({ id: accountId, raw: true });
      const otherAccount = await helpers.createAccount({
        payload: helpers.buildAccountPayload({ currencyCode: 'EUR' }),
        raw: true,
      });
      const update = await helpers.updateTransaction({ id: moved.id, payload: { accountId: otherAccount.id } });
      expect(update.statusCode).toBe(200);


      expect((await accountTypesById({ accountId: otherAccount.id as RecordId })).get(moved.id)).toBe(
        ACCOUNT_TYPES.system,
      );
    });

    it('keeps a formerly synced row as a system row after a transfer edit moves it to another manual account', async () => {
      await helpers.addUserCurrencies({ currencyCodes: ['EUR'] });
      const { accountId, byAmount } = await setupStoredRows({
        transactions: [booked({ ref: 'r1', amount: '10.00' })],
      });
      const moved = byAmount({ amount: 10 });
      await helpers.unlinkAccountFromBankConnection({ id: accountId, raw: true });
      const [baseAccount, otherAccount] = await Promise.all(
        [1, 2].map(() =>
          helpers.createAccount({ payload: helpers.buildAccountPayload({ currencyCode: 'EUR' }), raw: true }),
        ),
      );
      const [base] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: baseAccount!.id,
          amount: 10,
          transactionType: TRANSACTION_TYPES.income,
        }),
        raw: true,
      });
      const transfer = await helpers.linkTransactions({ payload: { ids: [[moved.id, base.id]] } });
      expect(transfer.statusCode).toBe(200);
      const update = await helpers.updateTransaction({
        id: base.id,
        payload: { destinationAccountId: otherAccount!.id },
      });
      expect(update.statusCode).toBe(200);


      expect((await accountTypesById({ accountId: otherAccount!.id as RecordId })).get(moved.id)).toBe(
        ACCOUNT_TYPES.system,
      );
    });

    it('keeps manual and OFX-imported rows as system rows', async () => {
      const { accountId } = await setupStoredRows({
        transactions: [booked({ ref: 'r1', amount: '10.00' })],
      });
      await helpers.unlinkAccountFromBankConnection({ id: accountId, raw: true });
      const bankIds = await listIds({ accountId });

      const upload = await helpers.uploadOfxFixture({ filename: 'bank-v2.ofx' });
      const { jobId } = await helpers.executeOfx({
        payload: {
          uploadId: upload.uploadId,
          accountMapping: { [upload.result.accounts[0]!.sourceAccountKey]: { action: 'link-existing', accountId } },
        },
        raw: true,
      });
      const progress = await helpers.waitForOfxImportCompletion({ jobId });
      helpers.expectOfxCompleted(progress);
      const imported = (
        (await helpers.getTransactions({ accountIds: [accountId], raw: true })) as unknown as TransactionModel[]
      ).find((tx) => !bankIds.includes(tx.id));
      if (!imported) throw new Error('OFX import created no row on the account');
      expect(imported.originalId).toEqual(expect.any(String));
      const [manual] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({ accountId }),
        raw: true,
      });


      const types = await accountTypesById({ accountId });
      expect(types.get(imported.id)).toBe(ACCOUNT_TYPES.system);
      expect(types.get(manual.id)).toBe(ACCOUNT_TYPES.system);
      const importedAfter = await helpers.getTransactionById({ id: imported.id, raw: true });
      expect(importedAfter?.originalId).toBe(imported.originalId);
      const batchRows = await helpers.getTransactions({
        accountIds: [accountId],
        batchId: progress.summary.batchId,
        raw: true,
      });
      expect(batchRows.map((tx) => tx.id)).toContain(imported.id);
    }, 30_000);
  });

});
