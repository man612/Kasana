import {
  API_ERROR_CODES,
  API_RESPONSE_STATUS,
  type RecordId,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import RefundTransactions from '@models/refund-transactions.model';
import * as helpers from '@tests/helpers';

const createTx = async ({
  amount,
  transactionType,
  accountId,
}: {
  amount: number;
  transactionType: TRANSACTION_TYPES;
  accountId?: RecordId;
}) => {
  const account = accountId ? { id: accountId } : await helpers.createAccount({ raw: true });
  const [tx] = await helpers.createTransaction({
    payload: helpers.buildTransactionPayload({ accountId: account.id, amount, transactionType }),
    raw: true,
  });
  return tx;
};

const errorMessage = ({ response }: { response: unknown }) =>
  (response as helpers.CustomResponse<{ message?: string }>).body.response?.message;

const linkAmounts = async ({ transactionId }: { transactionId: string }) =>
  (await helpers.getRefundsForTransaction({ transactionId, raw: true }))
    .map((link) => link.amount)
    .sort((a, b) => (a ?? 0) - (b ?? 0));

const getTx = async ({ id }: { id: string }) => (await helpers.getTransactionById({ id, raw: true }))!;

const listTransactions = async (params: { includeRefundedAmount?: boolean }) =>
  (await helpers.getTransactions({ raw: true, ...params })) as unknown as TransactionModel[];

const createUahIncome = async ({ amount }: { amount: number }) => {
  const uahAccount = await helpers.createAccount({
    payload: { ...helpers.buildAccountPayload(), currencyCode: 'UAH' },
    raw: true,
  });
  return createTx({ amount, transactionType: TRANSACTION_TYPES.income, accountId: uahAccount.id });
};

const createPurchaseWithSplit = async ({ amount, splitAmount }: { amount: number; splitAmount: number }) => {
  const account = await helpers.createAccount({ raw: true });
  const [primaryCategory, splitCategory] = await helpers.getCategoriesList();
  const [purchase] = await helpers.createTransaction({
    payload: helpers.buildTransactionPayload({
      accountId: account.id,
      categoryId: primaryCategory!.id,
      amount,
      transactionType: TRANSACTION_TYPES.expense,
      splits: [{ categoryId: splitCategory!.id, amount: splitAmount }],
    }),
    raw: true,
  });
  const split = (await helpers.getTransactions({ raw: true }))!.find((tx) => tx.id === purchase.id)!.splits![0]!;
  return { account, purchase, split };
};

const setupSplitRefund = async () => {
  const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
  const purchaseA = await createTx({ amount: 30, transactionType: TRANSACTION_TYPES.expense });
  const purchaseB = await createTx({ amount: 20, transactionType: TRANSACTION_TYPES.expense });
  return { income, purchaseA, purchaseB };
};

describe('Partial refund links', () => {
  describe('POST /transactions/refund with amount', () => {
    it('splits one refund across two purchases and returns each share', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();

      const first = await helpers.createSingleRefund(
        { originalTxId: purchaseA.id, refundTxId: income.id, amount: 30 },
        true,
      );
      const second = await helpers.createSingleRefund(
        { originalTxId: purchaseB.id, refundTxId: income.id, amount: 20 },
        true,
      );

      expect(first.amount).toBe(30);
      expect(second.amount).toBe(20);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([20, 30]);
      expect((await getTx({ id: income.id })).refundLinked).toBe(true);
      expect((await getTx({ id: purchaseA.id })).refundLinked).toBe(true);
      expect((await getTx({ id: purchaseB.id })).refundLinked).toBe(true);
    });

    it('rejects shares that add up to more than the refund transaction', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();

      await helpers.createSingleRefund({ originalTxId: purchaseA.id, refundTxId: income.id, amount: 30 }, true);
      const response = await helpers.createSingleRefund({
        originalTxId: purchaseB.id,
        refundTxId: income.id,
        amount: 30,
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('cannot be greater than the refund transaction amount');
      expect(await linkAmounts({ transactionId: income.id })).toEqual([30]);
    });

    it('stores a share equal to the whole refund as a whole-refund link', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 60, transactionType: TRANSACTION_TYPES.expense });

      const link = await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: income.id, amount: 50 },
        true,
      );

      expect(link.amount).toBeNull();
      expect(await linkAmounts({ transactionId: income.id })).toEqual([null]);
    });

    it('rejects a zero share', async () => {
      const { income, purchaseA } = await setupSplitRefund();

      const response = await helpers.createSingleRefund({
        originalTxId: purchaseA.id,
        refundTxId: income.id,
        amount: 0,
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
    });

    it('rejects a share that rounds to zero cents', async () => {
      const { income, purchaseA } = await setupSplitRefund();

      const response = await helpers.createSingleRefund({
        originalTxId: purchaseA.id,
        refundTxId: income.id,
        amount: 0.004,
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([]);
    });

    it('rejects any second link next to a link to a purchase outside the app, in either order', async () => {
      const { income, purchaseA } = await setupSplitRefund();

      const outside = await helpers.createSingleRefund({ originalTxId: null, refundTxId: income.id });
      expect(outside.statusCode).toBe(200);

      const afterOutside = await helpers.createSingleRefund({
        originalTxId: purchaseA.id,
        refundTxId: income.id,
        amount: 10,
      });

      expect(afterOutside.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: afterOutside })).toContain('purchase outside the app');

      const other = await setupSplitRefund();

      await helpers.createSingleRefund(
        { originalTxId: other.purchaseA.id, refundTxId: other.income.id, amount: 10 },
        true,
      );
      const outsideAfterShare = await helpers.createSingleRefund({ originalTxId: null, refundTxId: other.income.id });

      expect(outsideAfterShare.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: outsideAfterShare })).toContain('purchase outside the app');
      expect(await linkAmounts({ transactionId: other.income.id })).toEqual([10]);
    });

    it('caps a same-currency share by the purchase, but not a cross-currency one', async () => {
      const { income, purchaseA } = await setupSplitRefund();

      const sameCurrency = await helpers.createSingleRefund({
        originalTxId: purchaseA.id,
        refundTxId: income.id,
        amount: 40,
      });

      expect(sameCurrency.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: sameCurrency })).toContain(
        'cannot be greater than the original transaction amount',
      );

      const uahAccount = await helpers.createAccount({
        payload: { ...helpers.buildAccountPayload(), currencyCode: 'UAH' },
        raw: true,
      });
      const uahIncome = await createTx({
        amount: 50,
        transactionType: TRANSACTION_TYPES.income,
        accountId: uahAccount.id,
      });

      expect(uahIncome.currencyCode).not.toBe(purchaseA.currencyCode);

      const crossCurrency = await helpers.createSingleRefund(
        { originalTxId: purchaseA.id, refundTxId: uahIncome.id, amount: 40 },
        true,
      );
      expect(crossCurrency.amount).toBe(40);
    });

    it('rejects any second link next to a whole-refund link, in either order', async () => {
      const { income, purchaseB } = await setupSplitRefund();
      const bigPurchase = await createTx({ amount: 60, transactionType: TRANSACTION_TYPES.expense });

      const whole = await helpers.createSingleRefund({ originalTxId: bigPurchase.id, refundTxId: income.id });
      expect(whole.statusCode).toBe(200);

      const afterWhole = await helpers.createSingleRefund({
        originalTxId: purchaseB.id,
        refundTxId: income.id,
        amount: 10,
      });

      expect(afterWhole.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: afterWhole })).toContain(
        'A whole-refund link cannot be combined with partial links',
      );
      expect(await linkAmounts({ transactionId: income.id })).toEqual([null]);

      const other = await setupSplitRefund();

      await helpers.createSingleRefund(
        { originalTxId: other.purchaseA.id, refundTxId: other.income.id, amount: 10 },
        true,
      );
      const wholeAfterShare = await helpers.createSingleRefund({
        originalTxId: other.purchaseB.id,
        refundTxId: other.income.id,
      });

      expect(wholeAfterShare.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: wholeAfterShare })).toContain(
        'A whole-refund link cannot be combined with partial links',
      );
      expect(await linkAmounts({ transactionId: other.income.id })).toEqual([10]);
    });

    it('rejects a share on a link to a purchase outside the app', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });

      const response = await helpers.createSingleRefund({ originalTxId: null, refundTxId: income.id, amount: 10 });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('outside the app cannot have a partial amount');
      expect(await linkAmounts({ transactionId: income.id })).toEqual([]);
    });

    it('lets only one of two concurrent shares through when together they exceed the refund', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchaseA = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const purchaseB = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      const responses = await Promise.all(
        [purchaseA, purchaseB].map((purchase) =>
          helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }),
        ),
      );

      expect(responses.map((response) => response.statusCode).toSorted((a, b) => a - b)).toEqual([
        200,
        ERROR_CODES.ValidationError,
      ]);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([30]);
    });

    it('rejects a second link to the same purchase when the first targets the primary and the second a split', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 10 }, true);
      const response = await helpers.createSingleRefund({
        originalTxId: purchase.id,
        refundTxId: income.id,
        splitId: split.id,
        amount: 10,
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('This refund is already linked to that transaction');
      const links = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(links).toHaveLength(1);
      expect(links[0]).toMatchObject({ originalTxId: purchase.id, splitId: null, amount: 10 });
    });

    it('rejects a second link to the same purchase when the links target different splits', async () => {
      const account = await helpers.createAccount({ raw: true });
      const [primaryCategory, splitCategoryA, splitCategoryB] = await helpers.getCategoriesList();
      const [purchase] = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: account.id,
          categoryId: primaryCategory!.id,
          amount: 100,
          transactionType: TRANSACTION_TYPES.expense,
          splits: [
            { categoryId: splitCategoryA!.id, amount: 30 },
            { categoryId: splitCategoryB!.id, amount: 20 },
          ],
        }),
        raw: true,
      });
      const [splitA, splitB] = (await helpers.getTransactions({ raw: true }))!.find(
        (tx) => tx.id === purchase.id,
      )!.splits!;
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: income.id, splitId: splitA!.id, amount: 10 },
        true,
      );
      const response = await helpers.createSingleRefund({
        originalTxId: purchase.id,
        refundTxId: income.id,
        splitId: splitB!.id,
        amount: 10,
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('This refund is already linked to that transaction');
      const links = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(links).toHaveLength(1);
      expect(links[0]).toMatchObject({ originalTxId: purchase.id, splitId: splitA!.id, amount: 10 });
    });
  });

  describe('PUT /transactions/:id refund write phases', () => {
    it.each(['original', 'refund'] as const)(
      'links against the updated amount and preserves links across direction-specific HTTP edits (%s)',
      async (direction) => {
        const account = await helpers.createAccount({ raw: true });
        const purchase = await createTx({
          accountId: account.id,
          amount: direction === 'original' ? 40 : 100,
          transactionType: TRANSACTION_TYPES.expense,
        });
        const refund = await createTx({
          accountId: account.id,
          amount: direction === 'refund' ? 40 : 100,
          transactionType: TRANSACTION_TYPES.income,
        });
        const edited = direction === 'original' ? purchase : refund;
        const fields =
          direction === 'original'
            ? { refundedByTxIds: [{ txId: refund.id, amount: 75 }] }
            : { refundsTargets: [{ txId: purchase.id, amount: 75 }] };

        // The 75 share cannot fit the old amount of 40. The row must be
        // updated to 100 before link creation validates either direction.
        const updated = await helpers.updateTransaction({
          id: edited.id,
          payload: { amount: 100, ...fields },
        });
        expect(updated.statusCode).toBe(200);
        for (const id of [purchase.id, refund.id]) {
          expect(await getTx({ id })).toMatchObject({ amount: 100, refundLinked: true });
        }
        const links = await helpers.getRefundsForTransaction({ transactionId: edited.id, raw: true });
        expect(links).toHaveLength(1);
        expect(links[0]).toMatchObject({ originalTxId: purchase.id, refundTxId: refund.id, amount: 75 });
        expect(Number((await helpers.getAccount({ id: account.id, raw: true })).currentBalance)).toBe(
          Number(account.currentBalance),
        );

        // The existing HTTP schema accepts [] only in the original direction.
        // The refund-direction service still treats [] as a no-op, but HTTP
        // rejects it before the controller can mutate anything.
        if (direction === 'refund') {
          const purchaseBefore = await getTx({ id: purchase.id });
          const refundBefore = await getTx({ id: refund.id });
          const rejected = await helpers.makeRequest({
            method: 'put',
            url: `/transactions/${edited.id}`,
            payload: { note: 'Rejected refund metadata edit', refundsTargets: [] },
          });
          expect(rejected.statusCode).toBe(ERROR_CODES.ValidationError);
          expect(rejected.body).toMatchObject({
            status: API_RESPONSE_STATUS.error,
            response: {
              code: API_ERROR_CODES.validationError,
              message: expect.stringContaining('body.refundsTargets:'),
              validationErrors: [
                {
                  code: 'too_small',
                  origin: 'array',
                  minimum: 1,
                  path: ['body', 'refundsTargets'],
                },
              ],
            },
          });
          expect(await getTx({ id: purchase.id })).toEqual(purchaseBefore);
          expect(await getTx({ id: refund.id })).toEqual(refundBefore);
          expect(await helpers.getRefundsForTransaction({ transactionId: edited.id, raw: true })).toEqual(links);
          expect(Number((await helpers.getAccount({ id: account.id, raw: true })).currentBalance)).toBe(
            Number(account.currentBalance),
          );
        }

        // Preserve the link identity, not just its amount: a remove/recreate
        // would change its id. Refund-side metadata must omit the target field.
        const metadataEdit = await helpers.updateTransaction({
          id: edited.id,
          payload: {
            note: 'Keep the existing refund link',
            ...(direction === 'original' ? { refundedByTxIds: [] } : {}),
          },
        });
        expect(metadataEdit.statusCode).toBe(200);
        expect(await getTx({ id: edited.id })).toMatchObject({
          amount: 100,
          refundLinked: true,
          note: 'Keep the existing refund link',
        });
        const after = await helpers.getRefundsForTransaction({ transactionId: edited.id, raw: true });
        expect(after).toHaveLength(1);
        expect(after[0]).toMatchObject({
          id: links[0]!.id,
          originalTxId: purchase.id,
          refundTxId: refund.id,
          amount: 75,
        });
        expect((await getTx({ id: direction === 'original' ? refund.id : purchase.id })).refundLinked).toBe(true);
        expect(Number((await helpers.getAccount({ id: account.id, raw: true })).currentBalance)).toBe(
          Number(account.currentBalance),
        );
      },
    );
  });

  describe('PUT /transactions/:id refund replacement ownership', () => {
    it.each(['original', 'refund'] as const)(
      'rolls back an owned relink when the next target belongs to another user (%s)',
      async (direction) => {
        const editedType = direction === 'original' ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income;
        const targetType = direction === 'original' ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense;
        const account = await helpers.createAccount({ raw: true });
        const edited = await createTx({ accountId: account.id, amount: 100, transactionType: editedType });
        const oldTarget = await createTx({ accountId: account.id, amount: 40, transactionType: targetType });
        const validTarget = await createTx({ accountId: account.id, amount: 40, transactionType: targetType });
        const pair = (targetId: RecordId) =>
          direction === 'original'
            ? { originalTxId: edited.id, refundTxId: targetId }
            : { originalTxId: targetId, refundTxId: edited.id };

        const initial = await helpers.createSingleRefund({ ...pair(oldTarget.id), amount: 20 });
        expect(initial.statusCode).toBe(200);
        const localIds = [edited.id, oldTarget.id, validTarget.id];
        const localSnapshot = async () => ({
          rows: await Promise.all(localIds.map((id) => getTx({ id }))),
          links: await helpers.getRefundsForTransaction({ transactionId: edited.id, raw: true }),
          balance: (await helpers.getAccount({ id: account.id, raw: true })).currentBalance,
        });
        const before = await localSnapshot();
        expect(before.links).toHaveLength(1);
        expect(before.links[0]).toMatchObject({ ...pair(oldTarget.id), amount: 20 });
        expect(before.rows.map((row) => row.refundLinked)).toEqual([true, true, false]);

        const foreign = await helpers.provisionSecondUserWithBaseCurrency();
        const { foreignAccount, foreignTx } = await helpers.asUser({
          cookies: foreign.cookies,
          fn: async () => {
            const foreignAccount = await helpers.createAccount({ raw: true });
            const [category] = await helpers.getCategoriesList();
            const [foreignTx] = await helpers.createTransaction({
              payload: helpers.buildTransactionPayload({
                accountId: foreignAccount.id,
                categoryId: category!.id,
                amount: 40,
                transactionType: targetType,
              }),
              raw: true,
            });
            return { foreignAccount, foreignTx };
          },
        });
        expect(foreignTx.userId).not.toBe(edited.userId);
        const foreignSnapshot = () =>
          helpers.asUser({
            cookies: foreign.cookies,
            fn: async () => ({
              row: await getTx({ id: foreignTx.id }),
              links: await helpers.getRefundsForTransaction({ transactionId: foreignTx.id, raw: true }),
              balance: (await helpers.getAccount({ id: foreignAccount.id, raw: true })).currentBalance,
            }),
          });
        const foreignBefore = await foreignSnapshot();
        expect(foreignBefore.row.refundLinked).toBe(false);
        expect(foreignBefore.links).toEqual([]);

        const updateWithTargets = (targets: { txId: RecordId; amount: number }[]) =>
          helpers.updateTransaction({
            id: edited.id,
            payload: {
              amount: 110,
              note: 'Replacement with ownership validation',
              ...(direction === 'original' ? { refundedByTxIds: targets } : { refundsTargets: targets }),
            },
          });
        const owned = { txId: validTarget.id, amount: 25 };
        // The first replacement is valid. The second must fail its creator-scoped lookup
        // after the unlink, base write and first relink have occurred in the outer transaction.
        const denied = await updateWithTargets([owned, { txId: foreignTx.id, amount: 25 }]);
        expect(denied.statusCode).toBe(ERROR_CODES.NotFoundError);
        expect(errorMessage({ response: denied })).toBe(
          direction === 'original' ? 'Refund transaction not found' : 'Original transaction not found',
        );
        expect(await localSnapshot()).toEqual(before);
        expect(await foreignSnapshot()).toEqual(foreignBefore);
        expect(await RefundTransactions.count({ where: pair(foreignTx.id) })).toBe(0);
        expect(await RefundTransactions.count({ where: pair(validTarget.id) })).toBe(0);

        // Positive control: the owned replacement alone is permitted, including the base edit.
        const accepted = await updateWithTargets([owned]);
        expect(accepted.statusCode).toBe(200);
        const after = await localSnapshot();
        expect(after.rows[0]).toMatchObject({ amount: 110, note: 'Replacement with ownership validation' });
        expect(after.rows.map((row) => row.refundLinked)).toEqual([true, false, true]);
        expect(after.links).toHaveLength(1);
        expect(after.links[0]).toMatchObject({ ...pair(validTarget.id), amount: 25 });
        expect(Number(after.balance)).toBe(Number(before.balance) + (direction === 'original' ? -10 : 10));
        expect(await foreignSnapshot()).toEqual(foreignBefore);
      },
    );
  });

  describe('PUT /transactions/:id with refundsTargets', () => {
    it('creates one link per target, and removes them all on null', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();

      const created = await helpers.updateTransaction({
        id: income.id,
        payload: {
          refundsTargets: [
            { txId: purchaseA.id, amount: 30 },
            { txId: purchaseB.id, amount: 20 },
          ],
        },
      });

      expect(created.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([20, 30]);
      expect((await getTx({ id: income.id })).refundLinked).toBe(true);

      const removed = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTargets: null },
      });

      expect(removed.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([]);
      for (const id of [income.id, purchaseA.id, purchaseB.id]) {
        expect((await getTx({ id })).refundLinked).toBe(false);
      }
    });

    it('rejects refundsTargets combined with refundsTxId, and several targets without amounts', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchaseA = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.expense });
      const purchaseB = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.expense });

      const combined = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTxId: purchaseA.id, refundsTargets: [{ txId: purchaseB.id, amount: 20 }] },
      });
      const missingAmount = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTargets: [{ txId: purchaseA.id }, { txId: purchaseB.id, amount: 20 }] },
      });

      expect(combined.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(missingAmount.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: missingAmount })).toContain(
        'A whole-refund link cannot be combined with partial links',
      );
      expect(await linkAmounts({ transactionId: income.id })).toEqual([]);
    });

    it('replaces the shares of the same targets', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchaseA = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.expense });
      const purchaseB = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.expense });

      const first = await helpers.updateTransaction({
        id: income.id,
        payload: {
          refundsTargets: [
            { txId: purchaseA.id, amount: 30 },
            { txId: purchaseB.id, amount: 20 },
          ],
        },
      });
      const second = await helpers.updateTransaction({
        id: income.id,
        payload: {
          refundsTargets: [
            { txId: purchaseA.id, amount: 25 },
            { txId: purchaseB.id, amount: 25 },
          ],
        },
      });

      expect(first.statusCode).toBe(200);
      expect(second.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([25, 25]);
    });

    it('links a target to a split and caps its share by the split amount', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      const accepted = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTargets: [{ txId: purchase.id, splitId: split.id, amount: 30 }] },
      });

      expect(accepted.statusCode).toBe(200);
      const links = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(links).toHaveLength(1);
      expect(links[0]).toMatchObject({ originalTxId: purchase.id, splitId: split.id, amount: 30 });

      const overSplit = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTargets: [{ txId: purchase.id, splitId: split.id, amount: 45 }] },
      });

      expect(overSplit.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: overSplit })).toContain('cannot be greater than the split amount');
      expect(await linkAmounts({ transactionId: income.id })).toEqual([30]);
    });

    it('rejects a share that rounds to zero cents and a repeated target', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();

      const subCent = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTargets: [{ txId: purchaseA.id, amount: 0.004 }] },
      });
      const repeated = await helpers.updateTransaction({
        id: income.id,
        payload: {
          refundsTargets: [
            { txId: purchaseA.id, amount: 10 },
            { txId: purchaseA.id, amount: 10 },
            { txId: purchaseB.id, amount: 10 },
          ],
        },
      });

      expect(subCent.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(repeated.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: repeated })).toContain('Each transaction can appear only once');
      expect(await linkAmounts({ transactionId: income.id })).toEqual([]);
    });

    it('keeps the existing links when one target goes over', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();
      const bigPurchase = await createTx({ amount: 60, transactionType: TRANSACTION_TYPES.expense });

      const whole = await helpers.createSingleRefund({ originalTxId: bigPurchase.id, refundTxId: income.id });
      expect(whole.statusCode).toBe(200);
      const before = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(before).toHaveLength(1);
      const beforeTx = await getTx({ id: income.id });
      const accountBefore = await helpers.getAccount({ id: income.accountId, raw: true });

      const response = await helpers.updateTransaction({
        id: income.id,
        payload: {
          note: 'must roll back',
          amount: 55,
          refundsTargets: [
            { txId: purchaseA.id, amount: 30 },
            { txId: purchaseB.id, amount: 26 },
          ],
        },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([null]);
      const after = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(after).toHaveLength(1);
      expect(after[0]).toMatchObject({
        id: before[0]!.id,
        originalTxId: bigPurchase.id,
        refundTxId: income.id,
        amount: null,
      });
      expect(await getTx({ id: income.id })).toMatchObject({
        amount: beforeTx.amount,
        note: beforeTx.note,
        refundLinked: true,
      });
      expect((await helpers.getAccount({ id: income.accountId, raw: true })).currentBalance).toBe(
        accountBefore.currentBalance,
      );
      expect((await getTx({ id: bigPurchase.id })).refundLinked).toBe(true);
      expect((await getTx({ id: purchaseA.id })).refundLinked).toBe(false);
      expect((await getTx({ id: purchaseB.id })).refundLinked).toBe(false);
      expect(await linkAmounts({ transactionId: purchaseA.id })).toEqual([]);
      expect(await linkAmounts({ transactionId: purchaseB.id })).toEqual([]);
    });
  });

  describe('PUT /transactions/:id with refundsTxId', () => {
    it('links the refund to the given split', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const income = await createTx({ amount: 30, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      const response = await helpers.updateTransaction({
        id: income.id,
        payload: { refundsTxId: purchase.id, refundsSplitId: split.id },
      });

      expect(response.statusCode).toBe(200);
      const links = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(links).toHaveLength(1);
      expect(links[0]).toMatchObject({ originalTxId: purchase.id, splitId: split.id, amount: null });
    });
  });

  describe('PUT /transactions/:id with refundedByTxIds', () => {
    it('rejects a repeated refund', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [income.id, { txId: income.id, amount: 10 }] },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('Each transaction can appear only once');
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([]);
    });

    it('keeps the share of a refund that stays linked', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const otherIncome = await createTx({ amount: 20, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [income.id, otherIncome.id] },
      });

      expect(response.statusCode).toBe(200);
      const links = await helpers.getRefundsForTransaction({ transactionId: purchase.id, raw: true });
      expect(links.find((link) => link.refundTxId === income.id)!.amount).toBe(30);
      expect(links.find((link) => link.refundTxId === otherIncome.id)!.amount).toBeNull();
    });

    it('drops unlisted refunds and keeps the share and split of a listed one', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const shareRefund = await createTx({
        amount: 50,
        transactionType: TRANSACTION_TYPES.income,
        accountId: account.id,
      });
      const wholeRefund = await createTx({
        amount: 20,
        transactionType: TRANSACTION_TYPES.income,
        accountId: account.id,
      });

      await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: shareRefund.id, splitId: split.id, amount: 30 },
        true,
      );
      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: wholeRefund.id }, true);

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [shareRefund.id] },
      });

      expect(response.statusCode).toBe(200);
      const links = await helpers.getRefundsForTransaction({ transactionId: purchase.id, raw: true });
      expect(links).toHaveLength(1);
      expect(links[0]).toMatchObject({ refundTxId: shareRefund.id, splitId: split.id, amount: 30 });
      expect((await getTx({ id: wholeRefund.id })).refundLinked).toBe(false);
      expect((await getTx({ id: purchase.id })).refundLinked).toBe(true);
    });

    it('re-checks the listed refunds against the updated transaction type', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { transactionType: TRANSACTION_TYPES.income, refundedByTxIds: [income.id] },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('opposite transaction type');
      expect((await getTx({ id: purchase.id })).transactionType).toBe(TRANSACTION_TYPES.expense);
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([30]);
    });
  });

  describe('editing a linked transaction', () => {
    it('allows metadata edits on a legacy over-allocated refund but rolls back a relevant amount edit', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);
      const link = await RefundTransactions.findOne({ where: { refundTxId: income.id, originalTxId: purchase.id } });
      if (!link) throw new Error('Missing refund fixture');
      // Deliberately represent a link saved under older rules. No public API
      // should be able to create this over-allocation today.
      await link.update({ amount: Money.fromDecimal('60') });

      const accountBefore = await helpers.getAccount({ id: income.accountId, raw: true });
      const metadataEdit = await helpers.updateTransaction({ id: income.id, payload: { note: 'legacy note' } });
      expect(metadataEdit.statusCode).toBe(200);
      expect((await getTx({ id: income.id })).note).toBe('legacy note');
      expect(await linkAmounts({ transactionId: income.id })).toEqual([60]);

      const amountEdit = await helpers.updateTransaction({
        id: income.id,
        payload: { amount: 55, note: 'rejected note' },
      });
      expect(amountEdit.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response: amountEdit })).toContain('cannot be greater than the refund transaction amount');
      expect(await getTx({ id: income.id })).toMatchObject({ amount: 50, note: 'legacy note', refundLinked: true });
      expect((await helpers.getAccount({ id: income.accountId, raw: true })).currentBalance).toBe(
        accountBefore.currentBalance,
      );
      const after = await helpers.getRefundsForTransaction({ transactionId: income.id, raw: true });
      expect(after).toHaveLength(1);
      expect(after[0]).toMatchObject({ id: link.id, originalTxId: purchase.id, refundTxId: income.id, amount: 60 });
    });

    it('rejects shrinking the refund below its shares, and a purchase below its share', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();

      await helpers.createSingleRefund({ originalTxId: purchaseA.id, refundTxId: income.id, amount: 30 }, true);
      await helpers.createSingleRefund({ originalTxId: purchaseB.id, refundTxId: income.id, amount: 20 }, true);

      const shrinkRefund = await helpers.updateTransaction({ id: income.id, payload: { amount: 40 } });

      expect(shrinkRefund.statusCode).toBe(ERROR_CODES.ValidationError);
      expect((await getTx({ id: income.id })).amount).toBe(50);

      const shrinkPurchase = await helpers.updateTransaction({ id: purchaseA.id, payload: { amount: 20 } });

      expect(shrinkPurchase.statusCode).toBe(ERROR_CODES.ValidationError);
      expect((await getTx({ id: purchaseA.id })).amount).toBe(30);

      const growRefund = await helpers.updateTransaction({ id: income.id, payload: { amount: 60 } });

      expect(growRefund.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([20, 30]);
    });

    it('rejects shrinking a split below the shares linked to it', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: income.id, splitId: split.id, amount: 30 },
        true,
      );

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { splits: [{ categoryId: split.categoryId, amount: 20 }] },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('cannot be greater than the split amount');
      const splits = (await helpers.getTransactions({ raw: true }))!.find((tx) => tx.id === purchase.id)!.splits!;
      expect(splits.map((item) => item.amount)).toEqual([40]);
    });

    it('rejects changing a linked refund to the type of its original', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const response = await helpers.updateTransaction({
        id: income.id,
        payload: { transactionType: TRANSACTION_TYPES.expense },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('opposite transaction type');
      expect((await getTx({ id: income.id })).transactionType).toBe(TRANSACTION_TYPES.income);
    });

    it('re-checks a cross-currency link when the refund moves to the purchase currency', async () => {
      const purchase = await createTx({ amount: 30, transactionType: TRANSACTION_TYPES.expense });
      const uahAccount = await helpers.createAccount({
        payload: { ...helpers.buildAccountPayload(), currencyCode: 'UAH' },
        raw: true,
      });
      const sameCurrencyAccount = await helpers.createAccount({ raw: true });
      const income = await createTx({
        amount: 50,
        transactionType: TRANSACTION_TYPES.income,
        accountId: uahAccount.id,
      });

      expect(sameCurrencyAccount.currencyCode).toBe(purchase.currencyCode);
      expect(income.currencyCode).not.toBe(purchase.currencyCode);

      const linked = await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id });
      expect(linked.statusCode).toBe(200);

      const response = await helpers.updateTransaction({
        id: income.id,
        payload: { accountId: sameCurrencyAccount.id },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain(
        'Total refund amount cannot be greater than the original transaction amount',
      );
      expect((await getTx({ id: income.id })).accountId).toBe(uahAccount.id);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([null]);
    });

    it('rejects turning a linked original into a transfer', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const destination = await helpers.createAccount({ raw: true });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);
      const before = await getTx({ id: purchase.id });
      const sourceBefore = await helpers.getAccount({ id: purchase.accountId, raw: true });
      const destinationCount = await helpers.getAccountTransactionCount({ id: destination.id, raw: true });
      const linksBefore = await helpers.getRefundsForTransaction({ transactionId: purchase.id, raw: true });

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: {
          transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
          destinationAmount: 100,
          destinationAccountId: destination.id,
        },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('cannot be transfer one');
      expect(await getTx({ id: purchase.id })).toMatchObject({
        transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
        transferId: before.transferId,
        amount: before.amount,
        refundLinked: true,
      });
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([30]);
      const linksAfter = await helpers.getRefundsForTransaction({ transactionId: purchase.id, raw: true });
      expect(linksAfter).toHaveLength(1);
      expect(linksAfter[0]).toMatchObject({
        id: linksBefore[0]!.id,
        originalTxId: purchase.id,
        refundTxId: income.id,
        amount: 30,
      });
      expect((await helpers.getAccount({ id: purchase.accountId, raw: true })).currentBalance).toBe(
        sourceBefore.currentBalance,
      );
      expect((await helpers.getAccount({ id: destination.id, raw: true })).currentBalance).toBe(
        destination.currentBalance,
      );
      expect(await helpers.getAccountTransactionCount({ id: destination.id, raw: true })).toEqual(destinationCount);
    });
  });

  describe('PUT /transactions/:id with refundedByTxIds amounts', () => {
    it('stores the amount given for a refund', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [{ txId: income.id, amount: 30 }] },
      });

      expect(response.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([30]);
      expect((await getTx({ id: purchase.id })).refundLinked).toBe(true);
    });

    it('accepts bare ids next to objects', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const otherIncome = await createTx({ amount: 20, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [otherIncome.id, { txId: income.id, amount: 10 }] },
      });

      expect(response.statusCode).toBe(200);
      const links = await helpers.getRefundsForTransaction({ transactionId: purchase.id, raw: true });
      expect(links.find((link) => link.refundTxId === otherIncome.id)!.amount).toBeNull();
      expect(links.find((link) => link.refundTxId === income.id)!.amount).toBe(10);
    });

    it('rejects an amount larger than a same-currency purchase', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 30, transactionType: TRANSACTION_TYPES.expense });

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [{ txId: income.id, amount: 40 }] },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('cannot be greater than the original transaction amount');
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([]);
    });

    it('keeps the previous share of a refund split across purchases when re-listed without an amount', async () => {
      const { income, purchaseA, purchaseB } = await setupSplitRefund();

      await helpers.createSingleRefund({ originalTxId: purchaseA.id, refundTxId: income.id, amount: 30 }, true);
      await helpers.createSingleRefund({ originalTxId: purchaseB.id, refundTxId: income.id, amount: 20 }, true);

      const response = await helpers.updateTransaction({
        id: purchaseA.id,
        payload: { refundedByTxIds: [{ txId: income.id }] },
      });

      expect(response.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: income.id })).toEqual([20, 30]);
    });

    it('links the whole refund for a null amount', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [{ txId: income.id, amount: null }] },
      });

      expect(response.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([null]);
    });

    it('rejects a null amount when the whole refund exceeds the purchase', async () => {
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const purchase = await createTx({ amount: 40, transactionType: TRANSACTION_TYPES.expense });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const response = await helpers.updateTransaction({
        id: purchase.id,
        payload: { refundedByTxIds: [{ txId: income.id, amount: null }] },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('cannot be greater than the original transaction amount');
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([30]);
    });
  });

  describe('POST /transactions with refundForAmount', () => {
    it('links the given share of the new refund', async () => {
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const account = await helpers.createAccount({ raw: true });

      const response = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: account.id,
          amount: 50,
          transactionType: TRANSACTION_TYPES.income,
          refundForTxId: purchase.id,
          refundForAmount: 30,
        }),
      });

      expect(response.statusCode).toBe(200);
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([30]);
    });

    it('rejects refundForAmount without refundForTxId', async () => {
      const account = await helpers.createAccount({ raw: true });

      const response = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: account.id,
          amount: 50,
          transactionType: TRANSACTION_TYPES.income,
          refundForAmount: 30,
        }),
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
    });

    it('rejects a refundForAmount that rounds to zero cents and creates no transaction', async () => {
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const account = await helpers.createAccount({ raw: true });

      const response = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: account.id,
          amount: 50,
          transactionType: TRANSACTION_TYPES.income,
          refundForTxId: purchase.id,
          refundForAmount: 0.004,
        }),
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect((await listTransactions({})).filter((tx) => tx.accountId === account.id)).toEqual([]);
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([]);
    });

    it('rejects a whole refund larger than a same-currency purchase', async () => {
      const purchase = await createTx({ amount: 30, transactionType: TRANSACTION_TYPES.expense });
      const account = await helpers.createAccount({ raw: true });

      const response = await helpers.createTransaction({
        payload: helpers.buildTransactionPayload({
          accountId: account.id,
          amount: 50,
          transactionType: TRANSACTION_TYPES.income,
          refundForTxId: purchase.id,
        }),
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(errorMessage({ response })).toContain('cannot be greater than the original transaction amount');
      expect(await linkAmounts({ transactionId: purchase.id })).toEqual([]);
    });
  });

  describe('GET /transactions with includeRefundedAmount', () => {
    it('sums the whole and partial same-currency refunds linked to a purchase', async () => {
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const untouched = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const wholeRefund = await createTx({ amount: 60, transactionType: TRANSACTION_TYPES.income });
      const shareRefund = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: wholeRefund.id }, true);
      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: shareRefund.id, amount: 15 }, true);

      const transactions = await listTransactions({ includeRefundedAmount: true });

      expect(transactions.find((tx) => tx.id === purchase.id)!.refundedAmount).toBe(75);
      expect(transactions.find((tx) => tx.id === untouched.id)!.refundedAmount).toBe(0);
    });

    it('leaves out refunds in another currency', async () => {
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const sameCurrencyRefund = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });
      const uahRefund = await createUahIncome({ amount: 50 });

      await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: sameCurrencyRefund.id, amount: 20 },
        true,
      );
      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: uahRefund.id, amount: 40 }, true);

      const transactions = await listTransactions({ includeRefundedAmount: true });

      expect(transactions.find((tx) => tx.id === purchase.id)!.refundedAmount).toBe(20);
    });

    it('reports split-level amounts and the total on the transaction', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const splitRefund = await createTx({
        amount: 50,
        transactionType: TRANSACTION_TYPES.income,
        accountId: account.id,
      });
      const txRefund = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: splitRefund.id, splitId: split.id, amount: 30 },
        true,
      );
      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: txRefund.id, amount: 10 }, true);

      const withSplits = (await listTransactions({ includeRefundedAmount: true })).find((tx) => tx.id === purchase.id)!;

      expect(withSplits.refundedAmount).toBe(40);
      expect(withSplits.splits!.find((item) => item.id === split.id)!.refundedAmount).toBe(30);
    });

    it('omits the field without the flag', async () => {
      const purchase = await createTx({ amount: 100, transactionType: TRANSACTION_TYPES.expense });
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const tx = (await listTransactions({})).find((item) => item.id === purchase.id)!;

      expect(tx).not.toHaveProperty('refundedAmount');
    });

    it('returns refunded amounts on refund recommendations', async () => {
      const account = await helpers.createAccount({ raw: true });
      const purchase = await createTx({
        amount: 100,
        transactionType: TRANSACTION_TYPES.expense,
        accountId: account.id,
      });
      const income = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: income.id, amount: 30 }, true);

      const recommendations = await helpers.getRefundRecommendations({
        transactionType: TRANSACTION_TYPES.income,
        originAmount: 100,
        accountId: account.id,
        includeRefundedAmount: true,
        raw: true,
      });

      expect(recommendations.find((tx) => tx.id === purchase.id)!.refundedAmount).toBe(30);
    });
  });

  describe('GET /transactions/:id/refunds refundedAmount', () => {
    it('returns the total refunded amount on the original transaction', async () => {
      const account = await helpers.createAccount({ raw: true });
      const purchase = await createTx({
        amount: 100,
        transactionType: TRANSACTION_TYPES.expense,
        accountId: account.id,
      });
      const refundA = await createTx({ amount: 60, transactionType: TRANSACTION_TYPES.income, accountId: account.id });
      const refundB = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: refundA.id }, true);
      await helpers.createSingleRefund({ originalTxId: purchase.id, refundTxId: refundB.id, amount: 15 }, true);

      const [link] = await helpers.getRefundsForTransaction({ transactionId: refundA.id, raw: true });

      expect(link!.originalTransaction!.refundedAmount).toBe(75);
    });

    it('returns split-level refunded amounts on the original transaction splits', async () => {
      const { account, purchase, split } = await createPurchaseWithSplit({ amount: 100, splitAmount: 40 });
      const refund = await createTx({ amount: 50, transactionType: TRANSACTION_TYPES.income, accountId: account.id });

      await helpers.createSingleRefund(
        { originalTxId: purchase.id, refundTxId: refund.id, splitId: split.id, amount: 30 },
        true,
      );

      const [link] = await helpers.getRefundsForTransaction({ transactionId: refund.id, raw: true });

      expect(link!.originalTransaction!.refundedAmount).toBe(30);
      expect(link!.originalTransaction!.splits!.find((item) => item.id === split.id)!.refundedAmount).toBe(30);
    });
  });
});
