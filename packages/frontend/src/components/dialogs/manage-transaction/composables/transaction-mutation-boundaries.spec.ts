import { OUT_OF_WALLET_ACCOUNT_MOCK, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { ApiErrorResponseError } from '@/js/errors';
import {
  API_ERROR_CODES,
  PAYMENT_TYPES,
  PORTFOLIO_TYPE,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type PortfolioModel,
  type TransactionModel,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import {
  ACCOUNTS,
  USER_CATEGORIES,
  buildSystemExpenseTransaction,
  buildSystemIncomeTransaction,
  buildExternalExpenseTransaction,
  buildExternalIncomeTransaction,
} from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useSubmitTransaction } from './use-submit-transaction';
import { useUnlinkTransactions } from './use-unlink-transactions';

const mocks = vi.hoisted(() => ({
  create: vi.fn(),
  edit: vi.fn(),
  link: vi.fn(),
  unlink: vi.fn(),
  upload: vi.fn(),
  portfolioTransfer: vi.fn(),
  portfolioLink: vi.fn(),
  invalidatePortfolio: vi.fn(),
  error: vi.fn(),
  task: vi.fn(),
  analytics: vi.fn(),
}));

vi.mock('@/api', () => ({
  createTransaction: mocks.create,
  editTransaction: mocks.edit,
  linkTransactions: mocks.link,
  unlinkTransactions: mocks.unlink,
}));
vi.mock('@/api/attachments', () => ({ uploadTransactionAttachment: mocks.upload }));
vi.mock('@/api/portfolios', () => ({
  accountToPortfolioTransfer: mocks.portfolioTransfer,
  linkTransactionToPortfolio: mocks.portfolioLink,
}));
vi.mock('@/composable/data-queries/portfolio-transfers', () => ({
  invalidateTransferRelatedQueries: mocks.invalidatePortfolio,
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: mocks.error }),
}));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: mocks.analytics }));
vi.mock('@/stores/onboarding', () => ({
  useOnboardingStore: () => ({ completeTask: mocks.task }),
}));

const source = ACCOUNTS[2]!;
const destination = ACCOUNTS[3]!;
const category = { ...USER_CATEGORIES[0]!, subCategories: [] };
const time = new Date('2026-12-04T12:00:00Z');
const form = (overrides: Partial<UI_FORM_STRUCT> = {}): UI_FORM_STRUCT => ({
  amount: 12000,
  account: source,
  category,
  time,
  paymentType: { value: PAYMENT_TYPES.cash, label: 'Cash' },
  note: 'Synthetic transaction',
  type: FORM_TYPES.expense,
  refundedByTxs: undefined,
  refundsTx: undefined,
  ...overrides,
});
type SubmitParams = Parameters<ReturnType<typeof useSubmitTransaction>['mutateAsync']>[0];
const params = (overrides: Partial<SubmitParams> = {}): SubmitParams => ({
  form: form(),
  isFormCreation: true,
  isTransferTx: false,
  isCurrenciesDifferent: false,
  isOriginalRefundsOverriden: false,
  isRecordExternal: false,
  ...overrides,
});
const portfolio: PortfolioModel = {
  id: 'portfolio-a',
  name: 'Synthetic portfolio',
  userId: 1,
  portfolioType: PORTFOLIO_TYPE.investment,
  description: null,
  displayCurrencyCode: null,
  isEnabled: true,
  createdAt: time,
  updatedAt: time,
  deletedAt: null,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
};
const cleanup: Array<() => void> = [];
const setup = <T>(useHook: (onSuccess: () => void) => T) => {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const onSuccess = vi.fn();
  const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
  let result: T | undefined;
  const wrapper = mount(
    defineComponent({
      setup() {
        result = useHook(onSuccess);
        return () => null;
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  );
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { mutation: result!, queryClient, invalidate, onSuccess };
};
const setupSubmit = () => setup((onSuccess) => useSubmitTransaction({ onSuccess }));
const setupUnlink = () => setup((onSuccess) => useUnlinkTransactions({ onSuccess }));

beforeEach(() => vi.resetAllMocks());
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.restoreAllMocks();
});

describe('transaction submission boundary', () => {
  it.each([
    [FORM_TYPES.expense, TRANSACTION_TYPES.expense],
    [FORM_TYPES.income, TRANSACTION_TYPES.income],
  ] as const)('creates %s through the actual payload builder', async (type, transactionType) => {
    const { mutation, invalidate, onSuccess } = setupSubmit();
    const created = buildSystemExpenseTransaction({ transactionType, amount: 12000 });
    mocks.create.mockResolvedValueOnce([created]);
    await mutation.mutateAsync(params({ form: form({ type }) }));
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith(
      expect.objectContaining({
        amount: 12000,
        transactionType,
        accountId: source.id,
        categoryId: category.id,
        paymentType: PAYMENT_TYPES.cash,
        time: time.toUTCString(),
        tagIds: [],
      }),
    );
    expect(mocks.edit).not.toHaveBeenCalled();
    expect(mocks.link).not.toHaveBeenCalled();
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
    expect(onSuccess).toHaveBeenCalledExactlyOnceWith({ created, attachmentsFailed: false });
    expect(mocks.task).toHaveBeenCalledWith('add-transaction');
  });

  it('creates a transfer using source and destination without a category', async () => {
    const { mutation, onSuccess } = setupSubmit();
    mocks.create.mockResolvedValueOnce([buildSystemExpenseTransaction(), buildSystemIncomeTransaction()]);
    await mutation.mutateAsync(
      params({
        isTransferTx: true,
        form: form({ type: FORM_TYPES.transfer, toAccount: destination, category: null }),
      }),
    );
    expect(mocks.create).toHaveBeenCalledExactlyOnceWith(
      expect.objectContaining({
        accountId: source.id,
        amount: 12000,
        destinationAccountId: destination.id,
        destinationAmount: 12000,
        transactionType: TRANSACTION_TYPES.expense,
        transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
      }),
    );
    expect(mocks.create.mock.calls[0]![0].categoryId).toBeUndefined();
    expect(onSuccess).toHaveBeenCalledExactlyOnceWith({ created: undefined, attachmentsFailed: false });
    expect(mocks.task).toHaveBeenCalledWith('create-transfer');
  });

  it('creates an out-of-wallet transfer without a destination payload', async () => {
    const { mutation } = setupSubmit();
    mocks.create.mockResolvedValueOnce([buildSystemExpenseTransaction()]);
    await mutation.mutateAsync(
      params({
        isTransferTx: true,
        form: form({ type: FORM_TYPES.transfer, toAccount: OUT_OF_WALLET_ACCOUNT_MOCK, category: null }),
      }),
    );
    const payload = mocks.create.mock.calls[0]![0];
    expect(payload).toMatchObject({
      accountId: source.id,
      amount: 12000,
      transferNature: TRANSACTION_TRANSFER_NATURE.transfer_out_wallet,
      transactionType: TRANSACTION_TYPES.expense,
    });
    expect(payload).not.toHaveProperty('destinationAccountId');
    expect(payload).not.toHaveProperty('destinationAmount');
    expect(mocks.task).toHaveBeenCalledWith('mark-transfer-out');
  });

  it('does not call the API when a required category is missing', async () => {
    const { mutation, onSuccess, invalidate } = setupSubmit();
    vi.spyOn(console, 'error').mockImplementation(() => {});
    await expect(mutation.mutateAsync(params({ form: form({ category: null }) }))).rejects.toThrow(
      /without a category/,
    );
    expect(mocks.create).not.toHaveBeenCalled();
    expect(onSuccess).not.toHaveBeenCalled();
    expect(invalidate).not.toHaveBeenCalled();
    expect(mocks.error).toHaveBeenCalledExactlyOnceWith('common.transactions.submit.unexpectedError');
  });

  it('preserves a successful save when a later attachment upload fails', async () => {
    const { mutation, onSuccess } = setupSubmit();
    const created = buildSystemExpenseTransaction();
    const file = new File(['synthetic'], 'receipt.txt', { type: 'text/plain' });
    mocks.create.mockResolvedValueOnce([created]);
    mocks.upload.mockRejectedValueOnce(new Error('offline'));
    await mutation.mutateAsync(params({ pendingAttachments: [file] }));
    expect(mocks.upload).toHaveBeenCalledExactlyOnceWith({ transactionId: created.id, file });
    expect(onSuccess).toHaveBeenCalledExactlyOnceWith({ created, attachmentsFailed: true });
    expect(mocks.error).toHaveBeenCalledExactlyOnceWith('dialogs.manageTransaction.form.attachments.errors.upload');
  });

  it.each([
    [buildSystemExpenseTransaction, buildSystemIncomeTransaction, false],
    [buildSystemIncomeTransaction, buildSystemExpenseTransaction, false],
    [buildExternalExpenseTransaction, buildSystemIncomeTransaction, true],
    [buildExternalIncomeTransaction, buildSystemExpenseTransaction, true],
  ] as const)(
    'links the selected opposite transaction rather than creating or editing a row (%#)',
    async (build, buildOpposite, external) => {
      const { mutation, onSuccess, queryClient } = setupSubmit();
      const transaction = build();
      const opposite = buildOpposite({ accountId: destination.id });
      const cancel = vi.spyOn(queryClient, 'cancelQueries');
      await mutation.mutateAsync(
        params({
          isFormCreation: false,
          isTransferTx: true,
          isRecordExternal: external,
          transaction,
          linkedTransaction: opposite,
          form: form({ type: FORM_TYPES.transfer, toAccount: destination }),
        }),
      );
      expect(mocks.link).toHaveBeenCalledExactlyOnceWith({ ids: [[transaction.id, opposite.id]] });
      expect(mocks.create).not.toHaveBeenCalled();
      expect(mocks.edit).not.toHaveBeenCalled();
      expect(cancel).not.toHaveBeenCalled();
      expect(mocks.task).toHaveBeenCalledWith('link-transactions');
      expect(onSuccess).toHaveBeenCalledExactlyOnceWith({});
    },
  );

  it('rolls back the optimistic amount and note when the edit fails', async () => {
    const { mutation, onSuccess, invalidate, queryClient } = setupSubmit();
    const transaction = buildSystemExpenseTransaction({ amount: 100, note: 'Before', time, accountId: source.id });
    const key = [VUE_QUERY_GLOBAL_PREFIXES.transactionChange, 'synthetic-test'];
    queryClient.setQueryData(key, [transaction]);
    const pending = Promise.withResolvers<void>();
    mocks.edit.mockReturnValueOnce(pending.promise);
    const submitted = mutation.mutateAsync(
      params({
        isFormCreation: false,
        transaction,
        form: form({ amount: 250, note: 'After' }),
      }),
    );
    const failure = new ApiErrorResponseError('fallback', { code: API_ERROR_CODES.forbidden, message: 'Denied' });
    const rejected = expect(submitted).rejects.toBe(failure);
    try {
      await vi.waitFor(() => {
        expect(queryClient.getQueryData<TransactionModel[]>(key)?.[0]).toMatchObject({ amount: 250, note: 'After' });
        expect(mocks.edit).toHaveBeenCalledExactlyOnceWith(
          expect.objectContaining({ txId: transaction.id, amount: 250 }),
        );
      });
    } finally {
      pending.reject(failure);
      await rejected;
    }
    expect(queryClient.getQueryData<TransactionModel[]>(key)?.[0]).toMatchObject({ amount: 100, note: 'Before' });
    expect(mocks.error).toHaveBeenCalledExactlyOnceWith('Denied');
    expect(onSuccess).not.toHaveBeenCalled();
    expect(invalidate).not.toHaveBeenCalled();
  });

  it.each([true, false])('preserves the existing-cash portfolio choice (%s)', async (alreadyReflected) => {
    const { mutation, queryClient } = setupSubmit();
    const transaction = buildSystemExpenseTransaction();
    await mutation.mutateAsync(
      params({
        isFormCreation: false,
        isTransferTx: true,
        transaction,
        form: form({
          type: FORM_TYPES.transfer,
          toPortfolio: portfolio,
          portfolioCashAlreadyReflected: alreadyReflected,
        }),
      }),
    );
    expect(mocks.portfolioLink).toHaveBeenCalledExactlyOnceWith({
      transactionId: transaction.id,
      portfolioId: portfolio.id,
      affectsCash: !alreadyReflected,
    });
    expect(mocks.invalidatePortfolio).toHaveBeenCalledExactlyOnceWith(queryClient);
    expect(mocks.edit).not.toHaveBeenCalled();
    expect(mocks.create).not.toHaveBeenCalled();
  });
});

describe('transaction unlink boundary', () => {
  it('invalidates and closes only after the server confirms unlinking', async () => {
    const { mutation, invalidate, onSuccess } = setupUnlink();
    const pending = Promise.withResolvers<void>();
    mocks.unlink.mockReturnValueOnce(pending.promise);
    const submitted = mutation.mutateAsync({ transferIds: ['pair-1'] });
    try {
      await vi.waitFor(() => expect(mocks.unlink).toHaveBeenCalledExactlyOnceWith({ transferIds: ['pair-1'] }));
      expect(invalidate).not.toHaveBeenCalled();
      expect(onSuccess).not.toHaveBeenCalled();
    } finally {
      pending.resolve();
      await submitted;
    }
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
    expect(onSuccess).toHaveBeenCalledTimes(1);
  });

  it('keeps the form open and reports the rejected unlink', async () => {
    const { mutation, invalidate, onSuccess } = setupUnlink();
    const failure = new ApiErrorResponseError('fallback', { code: API_ERROR_CODES.forbidden, message: 'Denied' });
    mocks.unlink.mockRejectedValueOnce(failure);
    await expect(mutation.mutateAsync({ transferIds: ['pair-1'] })).rejects.toBe(failure);
    expect(mocks.error).toHaveBeenCalledExactlyOnceWith('Denied');
    expect(invalidate).not.toHaveBeenCalled();
    expect(onSuccess).not.toHaveBeenCalled();
  });
});
