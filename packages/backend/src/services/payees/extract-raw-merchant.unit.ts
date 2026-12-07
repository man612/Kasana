import { describe, expect, it } from '@jest/globals';

import { extractRawFromTransaction } from './extract-raw-merchant';

describe('normalized merchant metadata reader', () => {
  it('preserves the legacy key precedence and untrimmed selected value', () => {
    expect(extractRawFromTransaction({
      externalData: { payee: '  Payee  ', merchant: 'Merchant', merchantName: 'Name', counterName: 'Counter' },
      note: 'Note',
    })).toBe('  Payee  ');
  });

  it('skips invalid and whitespace-only metadata before selecting the next valid key', () => {
    expect(extractRawFromTransaction({
      externalData: { payee: 42, merchant: '  ', merchantName: 'Name', counterName: 'Counter' },
      note: 'Note',
    })).toBe('Name');
    expect(extractRawFromTransaction({
      externalData: { payee: null, merchant: {}, merchantName: [], counterName: 'Counter' },
      note: 'Note',
    })).toBe('Counter');
  });

  it('preserves notes verbatim and maps absent metadata and note to an empty string', () => {
    expect(extractRawFromTransaction({ externalData: { balance: 12345 }, note: '  Note  ' })).toBe('  Note  ');
    expect(extractRawFromTransaction({ externalData: null, note: null })).toBe('');
    expect(extractRawFromTransaction({ externalData: undefined, note: undefined })).toBe('');
  });
});
