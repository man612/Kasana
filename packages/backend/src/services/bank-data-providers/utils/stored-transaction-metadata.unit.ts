import { TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';

import { getCounterpartyIban, hasSettledStatus, isPreBookingRow } from './stored-transaction-metadata';

describe('stored transaction metadata for shared transfer matching', () => {
  it('reads only the counterparty for each direction', () => {
    const externalData = { creditorAccount: 'creditor-iban', debtorAccount: 'debtor-iban' };
    expect(getCounterpartyIban({ tx: { externalData, transactionType: TRANSACTION_TYPES.expense } })).toBe('creditor-iban');
    expect(getCounterpartyIban({ tx: { externalData, transactionType: TRANSACTION_TYPES.income } })).toBe('debtor-iban');
    for (const malformed of [null, {}, { creditorAccount: '' }, { creditorAccount: 123 }]) {
      expect(
        getCounterpartyIban({ tx: { externalData: malformed, transactionType: TRANSACTION_TYPES.expense } }),
      ).toBeNull();
    }
  });

  it('allows missing status and accounted money, but rejects pending, revoked and unknown status', () => {
    expect(hasSettledStatus({ tx: { externalData: null } })).toBe(true);
    expect(hasSettledStatus({ tx: { externalData: {} } })).toBe(true);
    for (const status of [null, undefined, 'BOOK', 'OTHR']) {
      expect(hasSettledStatus({ tx: { externalData: { rawTransaction: { status } } } })).toBe(true);
    }
    for (const status of ['PDNG', 'HOLD', 'CNCL', 'RJCT', 'SCHD', 'UNKNOWN', '', 0, false]) {
      expect(hasSettledStatus({ tx: { externalData: { rawTransaction: { status } } } })).toBe(false);
    }
  });

  it('recognizes exactly pending and hold stored statuses for reconciliation', () => {
    for (const status of ['PDNG', 'HOLD']) {
      expect(isPreBookingRow({ tx: { externalData: { rawTransaction: { status } } } })).toBe(true);
    }
    for (const status of ['BOOK', 'OTHR', 'CNCL', 'RJCT', 'SCHD', 'unknown', 0, null, undefined]) {
      expect(isPreBookingRow({ tx: { externalData: { rawTransaction: { status } } } })).toBe(false);
    }
    expect(isPreBookingRow({ tx: { externalData: null } })).toBe(false);
  });
});
