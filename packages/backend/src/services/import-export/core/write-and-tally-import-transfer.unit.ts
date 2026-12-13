import { ACCOUNT_TYPES, ImportSource, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { createTransaction } from '@services/transactions';

import { writeAndTallyImportTransfer } from './write-and-tally-import-transfer';

jest.mock('@services/transactions', () => ({ createTransaction: jest.fn() }));

const write = jest.mocked(createTransaction);
const source = { id: 'ledger-source' };
const destination = { id: 'ledger-destination' };
type WriteResult = Awaited<ReturnType<typeof createTransaction>>;
const asWriteResult = (rows: unknown): WriteResult => rows as WriteResult;

const fixture = () => ({
  userId: 42,
  transfer: {
    sourceAccountName: 'Travel USD',
    destinationAccountName: 'Cash EUR',
    sourceAmount: 104.12,
    destinationAmount: 90.21,
    date: '2026-01-02T23:14:15-07:00',
    note: 'Synthetic transfer',
  },
  accountIdByName: new Map([
    ['Travel USD', 'source-id'],
    ['Cash EUR', 'destination-id'],
  ]),
  importDetails: {
    batchId: 'test-batch',
    importedAt: '2026-01-15T00:00:00.000Z',
    source: ImportSource.budgetBakersWallet,
  },
  reconciler: { recordRow: jest.fn() },
});

beforeEach(() => {
  write.mockReset();
});

describe('writeAndTallyImportTransfer', () => {
  it('requests both account-currency amounts in one write, then records debit and credit against their accounts', async () => {
    const writePromise = Promise.withResolvers<WriteResult>();
    write.mockReturnValue(writePromise.promise);
    const params = fixture();
    const pending = writeAndTallyImportTransfer(params);

    expect(params.reconciler.recordRow).not.toHaveBeenCalled();
    expect(write).toHaveBeenCalledTimes(1);
    expect(write).toHaveBeenCalledWith({
      userId: 42,
      accountId: 'source-id',
      amount: Money.fromDecimal('104.12'),
      commissionRate: Money.zero(),
      note: params.transfer.note,
      time: new Date('2026-01-03T06:14:15.000Z'),
      transactionType: TRANSACTION_TYPES.expense,
      accountType: ACCOUNT_TYPES.system,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
      destinationAccountId: 'destination-id',
      destinationAmount: Money.fromDecimal('90.21'),
      externalData: { importDetails: params.importDetails },
    });
    expect(write.mock.calls[0]![0]).not.toHaveProperty('payeeId');
    expect(write.mock.calls[0]![0]).not.toHaveProperty('rawMerchantName');
    writePromise.resolve(asWriteResult([source, destination]));
    await pending;

    expect(params.reconciler.recordRow).toHaveBeenNthCalledWith(1, {
      accountId: 'source-id',
      rowIso: params.transfer.date,
      signedAmount: Money.fromDecimal('-104.12'),
    });
    expect(params.reconciler.recordRow).toHaveBeenNthCalledWith(2, {
      accountId: 'destination-id',
      rowIso: params.transfer.date,
      signedAmount: Money.fromDecimal('90.21'),
    });
    expect(params.reconciler.recordRow).toHaveBeenCalledTimes(2);
  });

  it.each([
    { name: 'Merchant A', expected: { payeeId: 'resolved-id', rawMerchantName: 'Merchant A' } },
    { name: null, expected: { payeeId: undefined, rawMerchantName: null } },
  ])('preserves opt-in source payee fields when the format parsed $name', async ({ name, expected }) => {
    write.mockResolvedValue(asWriteResult([source, destination]));
    const params = fixture();

    await writeAndTallyImportTransfer({
      ...params,
      transfer: { ...params.transfer, payeeName: name },
      importDetails: { ...params.importDetails, source: ImportSource.msMoney },
      sourcePayeeIds: new Map([['Merchant A', 'resolved-id']]),
    });

    expect(write.mock.calls[0]![0]).toMatchObject(expected);
  });

  it('rejects an unresolved account before creating or tallying either leg', async () => {
    const params = fixture();
    params.accountIdByName.delete('Cash EUR');

    await expect(writeAndTallyImportTransfer(params)).rejects.toThrow(
      'Transfer references unknown account ("Travel USD" or "Cash EUR").',
    );
    expect(write).not.toHaveBeenCalled();
    expect(params.reconciler.recordRow).not.toHaveBeenCalled();
  });

  it('does not record a contribution when the write rejects', async () => {
    const params = fixture();
    const error = new Error('synthetic transaction failure');
    write.mockRejectedValue(error);

    await expect(writeAndTallyImportTransfer(params)).rejects.toBe(error);
    expect(params.reconciler.recordRow).not.toHaveBeenCalled();
  });

  it('reports a missing destination readback without tallying half of the pair', async () => {
    const params = fixture();
    write.mockResolvedValue(asWriteResult([source]));

    await expect(writeAndTallyImportTransfer(params)).rejects.toThrow(
      'Transfer destination leg missing for "Travel USD" → "Cash EUR"; account balances may be incorrect.',
    );
    expect(params.reconciler.recordRow).not.toHaveBeenCalled();
  });
});
