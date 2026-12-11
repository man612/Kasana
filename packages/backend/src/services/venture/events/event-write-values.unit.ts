import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';

import { toEventWriteValues } from './event-write-values';

const prepared = {
  grossAmount: '9999999999.1234567890',
  gpCarryAmount: '0',
  lpNetAmount: '9999999999.1234567890',
  refAmount: '1234.0000000001',
  navAfter: '0.0000000001',
  quantityPct: '0.123456',
  lpNetAmountOverridden: true,
  gpCarryOverridden: false,
  principalReturnedThisEvent: '0.0000000001',
  metaDataExtras: { profitThisEvent: '0.0000000001' },
};

const moneyKeys = ['grossAmount', 'gpCarryAmount', 'lpNetAmount', 'refAmount', 'navAfter'] as const;

describe('toEventWriteValues', () => {
  it('preserves all five decimal Money values, quantity, flags and principal snapshot', () => {
    const result = toEventWriteValues(prepared);
    for (const key of moneyKeys) {
      expect(Money.isMoney(result[key])).toBe(true);
      expect(result[key]?.toDecimalString(10)).toBe(Money.fromDecimal(prepared[key]).toDecimalString(10));
    }
    expect(result.grossAmount?.toDecimalString(10)).toBe('9999999999.1234567890');
    expect(result.gpCarryAmount?.toDecimalString(10)).toBe('0.0000000000');
    expect(result.refAmount?.toDecimalString(10)).toBe('1234.0000000001');
    expect(result).toMatchObject({
      quantityPct: prepared.quantityPct,
      lpNetAmountOverridden: true,
      gpCarryOverridden: false,
      principalReturnedThisEvent: prepared.principalReturnedThisEvent,
    });
    expect(Object.keys(result)).toEqual([
      ...moneyKeys,
      'quantityPct',
      'lpNetAmountOverridden',
      'gpCarryOverridden',
      'principalReturnedThisEvent',
    ]);
    expect(result).not.toHaveProperty('metaData');
    expect(result).not.toHaveProperty('metaDataExtras');
  });

  it('preserves null independently of zero and does not invent cash fields for NAV-only events', () => {
    const result = toEventWriteValues({
      ...prepared,
      grossAmount: null,
      gpCarryAmount: null,
      lpNetAmount: null,
      refAmount: null,
      navAfter: '0',
      quantityPct: null,
      principalReturnedThisEvent: null,
      lpNetAmountOverridden: false,
      metaDataExtras: {},
    });
    expect(result.navAfter?.toDecimalString(10)).toBe('0.0000000000');
    expect({ ...result, navAfter: result.navAfter?.toDecimalString(10) }).toEqual({
      grossAmount: null,
      gpCarryAmount: null,
      lpNetAmount: null,
      refAmount: null,
      navAfter: '0.0000000000',
      quantityPct: null,
      lpNetAmountOverridden: false,
      gpCarryOverridden: false,
      principalReturnedThisEvent: null,
    });
  });

  it('propagates invalid decimal conversion instead of coercing it to zero or null', () => {
    expect(() => toEventWriteValues({ ...prepared, refAmount: 'invalid' })).toThrow('Money.fromDecimal');
  });
});
