import { loadTransactionById } from '@/api/transactions';
import { ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES, type TransactionModel } from '@bt/shared/types';
import { createPinia, setActivePinia } from 'pinia';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope } from 'vue';

import { useManageTransactionDialog } from './use-manage-transaction-dialog';

const { notify, capture } = vi.hoisted(() => ({ notify: vi.fn(), capture: vi.fn() }));
vi.mock('@/api/transactions', () => ({ loadTransactionById: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: notify }),
}));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));
vi.mock('@/lib/sentry', () => ({ captureException: capture }));
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useAccountsStore: defineStore('dialog-test-accounts', () => ({ accountsRecord: ref({}) })) };
});
const load = vi.mocked(loadTransactionById);
const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.resetAllMocks();
});

function setup() {
  setActivePinia(createPinia());
  const scope = effectScope();
  cleanup.push(() => scope.stop());
  return { scope, ...scope.run(useManageTransactionDialog)! };
}

function transaction(id: string, parent?: string): TransactionModel {
  return {
    id,
    accountId: 'account',
    accountType: ACCOUNT_TYPES.system,
    transactionType: TRANSACTION_TYPES.expense,
    transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
    ...(parent ? { paymentParentId: parent } : {}),
  } as TransactionModel;
}

function pendingLoad() {
  let resolve!: (value: TransactionModel | null) => void;
  let reject!: (reason: Error) => void;
  const promise = new Promise<TransactionModel | null>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  load.mockReturnValueOnce(promise);
  return { resolve, reject, promise };
}

describe('transaction dialog payment-main lookup lifetime', () => {
  it('still opens the main row once and deduplicates an in-flight leg lookup', async () => {
    const s = setup();
    const pending = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    s.handleRecordClick([transaction('leg-2', 'main'), undefined]);
    expect(load).toHaveBeenCalledExactlyOnceWith({ id: 'main' });
    pending.resolve(transaction('main'));
    await pending.promise;
    expect(s.isDialogVisible.value).toBe(true);
    expect(s.dialogProps.value.transaction?.id).toBe('main');
  });

  it('does not overwrite a newer synchronous selection or unlock a newer pending lookup', async () => {
    const s = setup();
    const first = pendingLoad();
    s.handleRecordClick([transaction('leg', 'old-main'), undefined]);
    s.handleRecordClick([transaction('manual'), undefined]);
    const second = pendingLoad();
    s.handleRecordClick([transaction('new-leg', 'new-main'), undefined]);
    first.resolve(transaction('old-main'));
    await first.promise;
    expect(s.dialogProps.value.transaction?.id).toBe('manual');
    s.handleRecordClick([transaction('new-leg', 'new-main'), undefined]);
    expect(load).toHaveBeenCalledTimes(2);
    second.resolve(transaction('new-main'));
    await second.promise;
    expect(s.dialogProps.value.transaction?.id).toBe('new-main');
  });

  it('does not reopen after close, model close, or disposal', async () => {
    const s = setup();
    const first = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    s.closeDialog();
    first.resolve(transaction('main'));
    await first.promise;
    expect(s.isDialogVisible.value).toBe(false);
    s.handleRecordClick([transaction('manual'), undefined]);
    const second = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    s.isDialogVisible.value = false;
    second.resolve(transaction('main'));
    await second.promise;
    expect(s.isDialogVisible.value).toBe(false);
    const third = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    s.scope.stop();
    third.resolve(transaction('main'));
    await third.promise;
    expect(s.isDialogVisible.value).toBe(false);
  });

  it('keeps the current failure notification and permits retry, without notifying stale failures', async () => {
    const s = setup();
    const stale = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    s.closeDialog();
    stale.reject(new Error('stale'));
    await stale.promise.catch(() => undefined);
    expect(notify).not.toHaveBeenCalled();
    expect(capture).toHaveBeenCalledTimes(1);
    const current = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    current.resolve(null);
    await current.promise;
    expect(notify).toHaveBeenCalledExactlyOnceWith('common.transactions.record.payment.loadError');
    const retry = pendingLoad();
    s.handleRecordClick([transaction('leg', 'main'), undefined]);
    retry.resolve(transaction('main'));
    await retry.promise;
    expect(s.isDialogVisible.value).toBe(true);
  });
});
