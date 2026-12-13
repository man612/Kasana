import {
  ACCOUNT_TYPES,
  PAYMENT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type BulkTransferScanBody,
  type BulkTransferScanResponse,
  type RecordId,
  type TransactionModel,
} from '@bt/shared/types';
import { describe, expect, it, vi } from 'vitest';

import { useTransferScanState } from './use-transfer-scan-state';

const idFor = (value: number) => `00000000-0000-4000-8000-${String(value).padStart(12, '0')}` as RecordId;
const date = new Date('2026-04-16T01:02:03.000Z');
const transaction = (value: number, type: TRANSACTION_TYPES): TransactionModel => ({
  id: idFor(value),
  amount: 123.45,
  refAmount: 78.91,
  note: 'Synthetic transaction',
  externalUrl: null,
  externalReference: null,
  location: null,
  time: date,
  userId: 1,
  creatorSnapshot: null,
  transactionType: type,
  paymentType: PAYMENT_TYPES.bankTransfer,
  accountId: idFor(100),
  categoryId: idFor(101),
  currencyCode: 'IDR',
  accountType: ACCOUNT_TYPES.system,
  refCurrencyCode: 'USD',
  transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
  transferId: idFor(102),
  originalId: '',
  externalData: {},
  commissionRate: 0,
  refCommissionRate: 0,
  cashbackAmount: 0,
  originalAmount: null,
  originalCurrencyCode: null,
  refundLinked: false,
  isPlanned: false,
  createdAt: date,
  updatedAt: date,
});
const row = (n: number) => ({
  expense: transaction(n, TRANSACTION_TYPES.expense),
  matches: [{ transaction: transaction(n + 1000, TRANSACTION_TYPES.income), confidence: 81 }],
});
const filters = {
  from: '2026-04-01T00:00:00.000Z',
  to: '2026-04-30T23:59:59.999Z',
  includeOutOfWallet: true,
  aiReview: false,
};
const setup = () => {
  const scan = vi.fn<(request: BulkTransferScanBody) => Promise<BulkTransferScanResponse>>();
  const isActionPending = vi.fn(() => false);
  const onScanError = vi.fn();
  const state = useTransferScanState({ scan, isActionPending, onScanError });
  return { scan, isActionPending, onScanError, state };
};
const deferred = <T>() => {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((accept) => (resolve = accept));
  return { promise, resolve };
};

describe('useTransferScanState', () => {
  it('submits unchanged filters for each page, retains original rows on overlapping results, and ends on an empty page', async () => {
    const { scan, state } = setup();
    const original = row(1);
    const changed = { ...row(1), expense: { ...row(1).expense, amount: 99.12 } };
    scan
      .mockResolvedValueOnce({ items: [original, row(2)], total: 5 })
      .mockResolvedValueOnce({ items: [changed, row(3)], total: 6 })
      .mockResolvedValueOnce({ items: [], total: 6 });

    await state.freshScan(filters);
    state.selectedItemIndex.value = 1;
    await state.loadNextPage();
    expect(state.currentOffset.value).toBe(4);
    expect(state.selectedItem.value?.expense.id).toBe(idFor(2));
    expect(state.allItems.value).toEqual([original, row(2), row(3)]);
    expect(state.allItems.value[0]?.expense).toMatchObject({ amount: 123.45, refAmount: 78.91, currencyCode: 'IDR' });

    await state.loadNextPage();
    expect(state.currentOffset.value).toBe(6);
    expect(state.hasNextPage.value).toBe(false);
    expect(scan.mock.calls).toEqual([
      [{ ...filters, limit: 20, offset: 0 }],
      [{ ...filters, limit: 20, offset: 2 }],
      [{ ...filters, limit: 20, offset: 4 }],
    ]);
  });

  it('leaves no paged AI read and blocks a page while a suggestion action is pending', async () => {
    const { scan, state, isActionPending } = setup();
    scan.mockResolvedValue({ items: [row(1)], total: 5 });

    await state.freshScan({ ...filters, aiReview: true });
    expect(state.hasNextPage.value).toBe(false);
    expect(state.lastScanUsedAi.value).toBe(true);
    await state.loadNextPage();
    expect(scan).toHaveBeenCalledTimes(1);

    await state.freshScan(filters);
    isActionPending.mockReturnValue(true);
    await state.loadNextPage();
    expect(scan).toHaveBeenCalledTimes(2);
  });

  it('ignores a late read after invalidation and a fresh result, and resets selection and stale state only on success', async () => {
    const { scan, state } = setup();
    const pending = deferred<BulkTransferScanResponse>();
    scan
      .mockResolvedValueOnce({ items: [row(1), row(2)], total: 4 })
      .mockReturnValueOnce(pending.promise)
      .mockResolvedValueOnce({ items: [row(3)], total: 1 });
    await state.freshScan(filters);
    state.selectedItemIndex.value = 1;
    const staleRead = state.loadNextPage();
    expect(state.isFetchingPage.value).toBe(true);
    state.markResultsStale();
    await state.loadNextPage();
    expect(scan).toHaveBeenCalledTimes(2);
    expect(state.resultsNeedRefresh.value).toBe(true);

    const replacement = { ...filters, includeOutOfWallet: false };
    await state.freshScan(replacement);
    pending.resolve({ items: [row(4)], total: 30 });
    await staleRead;

    expect(state.appliedFilters.value).toEqual(replacement);
    expect(state.resultsNeedRefresh.value).toBe(false);
    expect(state.isFetchingPage.value).toBe(false);
    expect(state.allItems.value).toEqual([row(3)]);
    expect(state.selectedItem.value).toEqual(row(3));
    expect(state.selectedItemIndex.value).toBe(0);
    expect(state.totalCount.value).toBe(1);
  });

  it('retains an applied snapshot on failure and retries the failed read from the same offset', async () => {
    const { scan, state, onScanError } = setup();
    scan
      .mockResolvedValueOnce({ items: [row(1)], total: 2 })
      .mockRejectedValueOnce(new Error('synthetic page failure'))
      .mockResolvedValueOnce({ items: [row(2)], total: 2 })
      .mockRejectedValueOnce(new Error('synthetic refresh failure'));
    await state.freshScan(filters);
    await state.loadNextPage();
    expect(state.pageLoadFailed.value).toBe(true);
    expect(state.currentOffset.value).toBe(1);
    await state.loadNextPage();
    expect(scan).toHaveBeenCalledTimes(2);
    state.retryNextPage();
    await Promise.resolve();
    expect(state.pageLoadFailed.value).toBe(false);
    expect(state.allItems.value).toEqual([row(1), row(2)]);
    expect(scan.mock.calls[1]).toEqual(scan.mock.calls[2]);

    await state.freshScan({ ...filters, aiReview: true });
    expect(onScanError).toHaveBeenCalledTimes(1);
    expect(state.appliedFilters.value).toEqual(filters);
    expect(state.allItems.value).toEqual([row(1), row(2)]);
    expect(state.isScanning.value).toBe(false);
  });
});
