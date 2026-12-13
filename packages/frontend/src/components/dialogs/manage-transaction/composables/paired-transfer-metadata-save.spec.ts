import { VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { useManageTransactionDialog } from '@/components/transactions-list/use-manage-transaction-dialog';
import {
  ACCOUNT_CATEGORIES,
  PAYMENT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type RecordId,
  type TransactionModel,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { ACCOUNTS, USER_CATEGORIES, buildSystemTransferExpenseTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { captureHydratedTransferPair } from '../utils/prepare-transfer-metadata-update';
import { prepareTxUpdationParams } from '../utils/prepare-tx-updation-params';
import { prepopulateForm } from '../utils/prepopulate-transaction-form';
import { useSubmitTransaction } from './use-submit-transaction';

const mocks = vi.hoisted(() => ({
  edit: vi.fn(),
  readPair: vi.fn(),
  create: vi.fn(),
  link: vi.fn(),
  error: vi.fn(),
}));
vi.mock('@/api', () => ({
  editTransaction: mocks.edit,
  loadTransactionsByTransferId: mocks.readPair,
  createTransaction: mocks.create,
  linkTransactions: mocks.link,
}));
vi.mock('@/api/transactions', () => ({ loadTransactionById: vi.fn() }));
vi.mock('@/api/attachments', () => ({ uploadTransactionAttachment: vi.fn() }));
vi.mock('@/api/portfolios', () => ({ accountToPortfolioTransfer: vi.fn(), linkTransactionToPortfolio: vi.fn() }));
vi.mock('@/composable/data-queries/portfolio-transfers', () => ({ invalidateTransferRelatedQueries: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: mocks.error }),
}));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: vi.fn() }));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));
vi.mock('@/stores/onboarding', () => ({ useOnboardingStore: () => ({ completeTask: vi.fn() }) }));
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useAccountsStore: defineStore('metadata-save-accounts', () => ({ accountsRecord: ref({}) })) };
});

const time = new Date('2026-12-04T12:00:00.123Z');
const updatedAt = new Date('2026-12-04T13:00:00.456Z');
const category = { ...USER_CATEGORIES[0]!, subCategories: [] };
const cleanup: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.restoreAllMocks();
});

const pair = ({ cross = true, zero = false }: { cross?: boolean; zero?: boolean } = {}) => {
  const from = { ...ACCOUNTS[2]!, currencyCode: 'IDR' };
  const to = { ...ACCOUNTS[3]!, currencyCode: cross ? 'USD' : 'IDR', userId: cross ? from.userId + 1 : from.userId };
  const common = {
    time,
    updatedAt,
    note: 'Saved note',
    paymentType: PAYMENT_TYPES.cash,
    categoryId: null as unknown as RecordId,
    splits: [],
    tags: [],
    payeeId: null,
    paymentParentId: null,
  };
  const source = buildSystemTransferExpenseTransaction({
    ...common,
    accountId: from.id,
    userId: from.userId,
    currencyCode: from.currencyCode,
    refCurrencyCode: 'IDR',
    amount: zero ? 0 : cross ? 165000 : 125.25,
    refAmount: zero ? 0 : cross ? 165000 : 125.25,
  });
  const opposite = buildSystemTransferExpenseTransaction({
    ...common,
    transferId: source.transferId,
    transactionType: TRANSACTION_TYPES.income,
    accountId: to.id,
    userId: to.userId,
    currencyCode: to.currencyCode,
    refCurrencyCode: to.currencyCode,
    amount: zero ? 0 : cross ? 10 : 125.25,
    refAmount: zero ? 0 : cross ? 10 : 125.25,
  });
  return { from, to, source, opposite };
};

type SubmitParams = Parameters<ReturnType<typeof useSubmitTransaction>['mutateAsync']>[0];
const setup = () => {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const onSuccess = vi.fn();
  let mutation!: ReturnType<typeof useSubmitTransaction>;
  let dialog!: ReturnType<typeof useManageTransactionDialog>;
  const wrapper = mount(
    defineComponent({
      setup() {
        mutation = useSubmitTransaction({ onSuccess });
        dialog = useManageTransactionDialog();
        return () => null;
      },
    }),
    { global: { plugins: [createPinia(), [VueQueryPlugin, { queryClient }]] } },
  );
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { mutation, dialog, queryClient, onSuccess };
};

// Exercise real list orientation and prepopulateForm, including the hidden category fallback.
const hydrated = (ctx: ReturnType<typeof setup>, fixture: ReturnType<typeof pair>, income = false): SubmitParams => {
  const { from, to, source, opposite } = fixture;
  ctx.dialog.handleRecordClick(income ? [opposite, source] : [source, opposite]);
  const { transaction, oppositeTransaction } = ctx.dialog.dialogProps.value;
  expect(transaction?.id).toBe(source.id);
  expect(oppositeTransaction?.id).toBe(opposite.id);
  const form = prepopulateForm({
    transaction,
    oppositeTransaction,
    accounts: { [from.id]: from, [to.id]: to },
    categories: { [category.id]: category },
    formattedCategories: [category],
    systemCurrencies: [],
  })!;
  const hydratedTransferPair = captureHydratedTransferPair({ transaction, oppositeTransaction, form });
  expect(hydratedTransferPair).toBeDefined();
  return {
    form: { ...form, note: 'Edited note' },
    transaction,
    oppositeTransaction,
    hydratedTransferPair,
    isFormCreation: false,
    isTransferTx: true,
    isCurrenciesDifferent: from.currencyCode !== to.currencyCode,
    isRecordExternal: false,
    isOriginalRefundsOverriden: false,
  };
};

const expectedFull = (params: SubmitParams) => prepareTxUpdationParams({ ...params, transaction: params.transaction! });

const expectFullSave = async (ctx: ReturnType<typeof setup>, params: SubmitParams) => {
  const expected = expectedFull(params);
  await ctx.mutation.mutateAsync(params);
  expect(mocks.edit).toHaveBeenCalledExactlyOnceWith(expected);
  expect(mocks.create).not.toHaveBeenCalled();
  expect(mocks.link).not.toHaveBeenCalled();
  expect(ctx.onSuccess).toHaveBeenCalledExactlyOnceWith({});
};

describe('full dialog paired transfer metadata save', () => {
  it.each([
    [true, false],
    [true, true],
    [false, false],
    [false, true],
  ])('uses a sparse edit for cross=%s, income entry=%s', async (cross, income) => {
    const ctx = setup();
    const fixture = pair({ cross });
    const params = hydrated(ctx, fixture, income);
    const invalidate = vi.spyOn(ctx.queryClient, 'invalidateQueries');
    const cancel = vi.spyOn(ctx.queryClient, 'cancelQueries');
    const key = [VUE_QUERY_GLOBAL_PREFIXES.transactionChange, 'metadata-pair'];
    ctx.queryClient.setQueryData(key, [fixture.source, fixture.opposite]);
    // The read order is not a direction signal.
    mocks.readPair.mockResolvedValueOnce([fixture.opposite, fixture.source]);
    await ctx.mutation.mutateAsync(params);
    expect(mocks.readPair).toHaveBeenCalledExactlyOnceWith(fixture.source.transferId, { silent: true });
    expect(mocks.edit).toHaveBeenCalledExactlyOnceWith({ txId: fixture.source.id, note: 'Edited note' });
    expect(mocks.create).not.toHaveBeenCalled();
    expect(mocks.link).not.toHaveBeenCalled();
    expect(ctx.onSuccess).toHaveBeenCalledExactlyOnceWith({});
    expect(cancel).toHaveBeenCalledExactlyOnceWith({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
    const [cachedSource, cachedOpposite] = ctx.queryClient.getQueryData<TransactionModel[]>(key)!;
    expect(cachedSource).toMatchObject({
      amount: fixture.source.amount,
      refAmount: fixture.source.refAmount,
      refCurrencyCode: fixture.source.refCurrencyCode,
      accountId: fixture.source.accountId,
      time,
    });
    expect(cachedOpposite).toEqual(fixture.opposite);
  });

  it('retains explicit metadata clearing and reference normalization; zero is a real saved amount', async () => {
    const ctx = setup();
    const fixture = pair({ cross: false, zero: true });
    const params = hydrated(ctx, fixture);
    Object.assign(params.form, {
      note: '',
      externalUrl: '  ',
      externalReference: '  ORDER-1  ',
      latitude: null,
      longitude: null,
    });
    mocks.readPair.mockResolvedValueOnce([fixture.source, fixture.opposite]);
    await ctx.mutation.mutateAsync(params);
    expect(mocks.edit).toHaveBeenCalledExactlyOnceWith({
      txId: fixture.source.id,
      note: '',
      externalUrl: null,
      externalReference: 'ORDER-1',
      location: null,
    });
  });

  it('keeps a non-empty normalized URL and explicitly cleared reference', async () => {
    const ctx = setup();
    const fixture = pair();
    const params = hydrated(ctx, fixture);
    Object.assign(params.form, {
      externalUrl: ' https://example.invalid/receipt ',
      externalReference: '  ',
      latitude: 0,
      longitude: 0,
    });
    mocks.readPair.mockResolvedValueOnce([fixture.source, fixture.opposite]);
    await ctx.mutation.mutateAsync(params);
    expect(mocks.edit).toHaveBeenCalledExactlyOnceWith({
      txId: fixture.source.id,
      note: 'Edited note',
      externalUrl: 'https://example.invalid/receipt',
      externalReference: null,
      location: { latitude: 0, longitude: 0 },
    });
  });

  const changes: Array<[string, (params: SubmitParams) => void]> = [
    [
      'source amount',
      (p) => {
        p.form.amount = 165000.01;
      },
    ],
    [
      'destination amount',
      (p) => {
        p.form.targetAmount = 10.01;
      },
    ],
    [
      'explicit source zero',
      (p) => {
        p.form.amount = 0;
      },
    ],
    [
      'explicit destination zero',
      (p) => {
        p.form.targetAmount = 0;
      },
    ],
    [
      'millisecond date change',
      (p) => {
        p.form.time = new Date(time.getTime() + 1);
      },
    ],
    [
      'destination account',
      (p) => {
        p.form.toAccount = { ...p.form.toAccount!, id: ACCOUNTS[0]!.id };
      },
    ],
    [
      'source account',
      (p) => {
        p.form.account = { ...p.form.account!, id: ACCOUNTS[0]!.id };
      },
    ],
    [
      'destination currency',
      (p) => {
        p.form.toAccount = { ...p.form.toAccount!, currencyCode: 'EUR' };
      },
    ],
    [
      'type conversion',
      (p) => {
        p.form.type = FORM_TYPES.expense;
        p.isTransferTx = false;
      },
    ],
    [
      'payment type',
      (p) => {
        p.form.paymentType = { value: PAYMENT_TYPES.creditCard, label: 'Card' };
      },
    ],
    [
      'refund clear',
      (p) => {
        p.form.refundsTx = null;
        p.isOriginalRefundsOverriden = true;
      },
    ],
    [
      'tag change',
      (p) => {
        p.form.tagIds = ['new-tag'];
      },
    ],
    [
      'payee change',
      (p) => {
        p.form.payeeId = 'new-payee';
      },
    ],
    [
      'category change',
      (p) => {
        p.form.category = null;
      },
    ],
    [
      'planned change',
      (p) => {
        p.form.isPlanned = true;
      },
    ],
    [
      'original amount change',
      (p) => {
        p.form.originalAmount = 0;
      },
    ],
    [
      'split form change',
      (p) => {
        p.form.splits = [{ category, amount: 10 }];
      },
    ],
    [
      'payment legs form change',
      (p) => {
        p.form.paymentLegs = [{ account: ACCOUNTS[0]!, amount: 10 }];
      },
    ],
    [
      'loan destination',
      (p) => {
        p.form.toAccount = { ...p.form.toAccount!, accountCategory: ACCOUNT_CATEGORIES.loan };
      },
    ],
    [
      'loan nature',
      (p) => {
        p.transaction = { ...p.transaction!, transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan };
      },
    ],
    [
      'missing hydration',
      (p) => {
        p.hydratedTransferPair = undefined;
      },
    ],
    [
      'missing opposite',
      (p) => {
        p.oppositeTransaction = undefined;
      },
    ],
    [
      'mismatched opposite',
      (p) => {
        p.oppositeTransaction = { ...p.oppositeTransaction!, transferId: 'other-pair' as RecordId };
      },
    ],
  ];
  it.each(changes)('keeps the exact full request for %s', async (_name, change) => {
    const ctx = setup();
    const params = hydrated(ctx, pair());
    change(params);
    await expectFullSave(ctx, params);
    expect(mocks.readPair).not.toHaveBeenCalled();
  });

  it('does not mistake an unchanged same-currency builder amount for an unchanged target field', async () => {
    const ctx = setup();
    const params = hydrated(ctx, pair({ cross: false }));
    params.form.targetAmount = 0;
    await expectFullSave(ctx, params);
    expect(mocks.edit.mock.calls[0]![0].destinationAmount).toBe(125.25);
    expect(mocks.readPair).not.toHaveBeenCalled();
  });

  it.each(['missing', 'wrong-id', 'wrong-pair', 'stale-amount', 'stale-version', 'extra-row', 'failed-read'])(
    'sends no write when the async counterpart is %s',
    async (mode) => {
      const ctx = setup();
      const fixture = pair();
      const params = hydrated(ctx, fixture, true);
      const { source, opposite } = fixture;
      const rows: TransactionModel[] = [source, opposite];
      if (mode === 'missing') rows.pop();
      if (mode === 'wrong-id') rows[1] = { ...opposite, id: 'wrong-id' as RecordId };
      if (mode === 'wrong-pair') rows[1] = { ...opposite, transferId: 'wrong-pair' as RecordId };
      if (mode === 'stale-amount') rows[1] = { ...opposite, amount: 11 };
      if (mode === 'stale-version') rows[1] = { ...opposite, updatedAt: new Date(updatedAt.getTime() + 1) };
      if (mode === 'extra-row') rows.push({ ...opposite, id: 'extra' as RecordId });
      if (mode === 'failed-read') mocks.readPair.mockRejectedValueOnce(new Error('offline'));
      else mocks.readPair.mockResolvedValueOnce(rows);
      const key = [VUE_QUERY_GLOBAL_PREFIXES.transactionChange, 'metadata-pair'];
      const cached = JSON.parse(JSON.stringify([source, opposite]));
      ctx.queryClient.setQueryData(key, cached);
      await expect(ctx.mutation.mutateAsync(params)).rejects.toBeInstanceOf(Error);
      expect(mocks.readPair).toHaveBeenCalledTimes(1);
      expect(mocks.edit).not.toHaveBeenCalled();
      expect(mocks.create).not.toHaveBeenCalled();
      expect(mocks.link).not.toHaveBeenCalled();
      expect(ctx.onSuccess).not.toHaveBeenCalled();
      expect(ctx.queryClient.getQueryData(key)).toEqual(cached);
      expect(params.form.note).toBe('Edited note');
      expect(mocks.error).toHaveBeenCalledExactlyOnceWith('common.transactions.submit.transferPairNotVerified');
    },
  );

  it('does not start a write while the counterpart check is pending, or retry a failed write as a full body', async () => {
    const ctx = setup();
    const fixture = pair();
    const params = hydrated(ctx, fixture, true);
    let resolve!: (rows: TransactionModel[]) => void;
    mocks.readPair.mockReturnValueOnce(
      new Promise<TransactionModel[]>((res) => {
        resolve = res;
      }),
    );
    const error = new Error('write rejected');
    mocks.edit.mockRejectedValueOnce(error);
    vi.spyOn(console, 'error').mockImplementation(() => {});
    const save = ctx.mutation.mutateAsync(params);
    await vi.waitFor(() => expect(mocks.readPair).toHaveBeenCalledTimes(1));
    expect(mocks.edit).not.toHaveBeenCalled();
    resolve([fixture.source, fixture.opposite]);
    await expect(save).rejects.toBe(error);
    expect(mocks.edit).toHaveBeenCalledExactlyOnceWith({ txId: fixture.source.id, note: 'Edited note' });
    expect(ctx.onSuccess).not.toHaveBeenCalled();
  });

  it('does not grant hydration proof to an income entry with no counterpart', async () => {
    const ctx = setup();
    const { from, to, source, opposite } = pair();
    ctx.dialog.handleRecordClick([opposite, undefined]);
    const { transaction, oppositeTransaction } = ctx.dialog.dialogProps.value;
    expect(transaction?.id).toBe(opposite.id);
    expect(oppositeTransaction).toBeUndefined();
    const form = prepopulateForm({
      transaction,
      oppositeTransaction,
      accounts: { [from.id]: from, [to.id]: to },
      categories: { [category.id]: category },
      formattedCategories: [category],
      systemCurrencies: [],
    })!;
    expect(captureHydratedTransferPair({ transaction, oppositeTransaction, form })).toBeUndefined();
    // Simulate the user filling a valid full form after the incomplete read; no invented pair proof.
    const filled: UI_FORM_STRUCT = {
      ...form,
      amount: source.amount,
      account: from,
      toAccount: to,
      targetAmount: opposite.amount,
    };
    await expectFullSave(ctx, {
      form: filled,
      transaction,
      oppositeTransaction,
      isFormCreation: false,
      isTransferTx: true,
      isCurrenciesDifferent: true,
      isRecordExternal: false,
      isOriginalRefundsOverriden: false,
    });
    expect(mocks.readPair).not.toHaveBeenCalled();
  });
});
