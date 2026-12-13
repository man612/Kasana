import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { logger } from '@js/utils/logger';
import { applyPayeeDefaultTags } from '@services/payees/apply-default-tags';

import { applyImportedRowPayeeDefaultTags } from './apply-imported-row-payee-default-tags';

jest.mock('@services/payees/apply-default-tags', () => ({ applyPayeeDefaultTags: jest.fn() }));
jest.mock('@js/utils/logger', () => ({ logger: { error: jest.fn() } }));

const defaults = jest.mocked(applyPayeeDefaultTags);
const log = jest.mocked(logger.error);
const payload = {
  userId: 42,
  transactionId: 'committed-row',
  payeeId: 'effective-payee',
  rowIndex: 3,
  failureLogMessage: '[Wallet] synthetic default-tag failure',
};

beforeEach(() => {
  defaults.mockReset();
  log.mockReset();
});

describe('applyImportedRowPayeeDefaultTags', () => {
  it('adds the effective payee defaults in the import owner scope after the caller committed the row', async () => {
    await expect(applyImportedRowPayeeDefaultTags(payload)).resolves.toBeUndefined();

    expect(defaults).toHaveBeenCalledWith({
      accountOwnerUserId: payload.userId,
      transactionId: payload.transactionId,
      payeeId: payload.payeeId,
    });
    expect(log).not.toHaveBeenCalled();
  });

  it('reports a failed enrichment as a tagged warning rather than throwing a failed import row', async () => {
    const error = new Error('default-tag write failed');
    defaults.mockRejectedValueOnce(error);

    await expect(applyImportedRowPayeeDefaultTags(payload)).resolves.toEqual({
      rowIndex: payload.rowIndex,
      code: 'payee-default-tags-failed',
      error: 'Transaction was imported, but the payee default tags could not be applied',
    });
    expect(log).toHaveBeenCalledWith({ message: payload.failureLogMessage, error });
  });
});
