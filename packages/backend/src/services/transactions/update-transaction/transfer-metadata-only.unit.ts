import { type RecordId, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';

import type { UpdateTransactionParams } from '../types';
import { isTransferMetadataOnlyUpdate } from './transfer-metadata-only';

const pair = { transferId: 'pair' as RecordId, transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer };
const payload = { id: 'base', userId: 1, note: 'Edited' };

const financialFields: [string, Partial<UpdateTransactionParams>][] = [
  ['amount', { amount: Money.fromCents(16500000) }],
  ['explicit zero amount', { amount: Money.zero() }],
  ['destination amount', { destinationAmount: Money.fromCents(1000) }],
  ['explicit zero destination amount', { destinationAmount: Money.zero() }],
  ['time', { time: new Date('2026-12-01T00:00:00Z') }],
  ['account', { accountId: 'source' }],
  ['destination account', { destinationAccountId: 'destination' }],
  ['original currency', { originalCurrencyCode: 'USD', originalAmount: Money.fromCents(1000) }],
  ['cleared original currency', { originalCurrencyCode: null, originalAmount: null }],
  ['type', { transactionType: TRANSACTION_TYPES.expense }],
  ['same nature', { transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer }],
  ['category', { categoryId: 'category' }],
  ['payment legs', { paymentLegs: null }],
  ['planned', { isPlanned: false }],
  ['destination transaction', { destinationTransactionId: 'other' }],
];

describe('Existing transfer metadata-only update', () => {
  it('accepts only absent financial fields, including undefined keys and clearable metadata', () => {
    expect(isTransferMetadataOnlyUpdate(payload, pair)).toBe(true);
    expect(
      isTransferMetadataOnlyUpdate(
        { ...payload, note: null, externalUrl: null, amount: undefined, destinationAmount: undefined, time: undefined },
        pair,
      ),
    ).toBe(true);
  });

  it.each([{ tagIds: ['synthetic-tag-id'] }, { tagIds: [] }, { tagIds: null }])(
    'treats caller-scoped tag replacement or clear as nonfinancial (%j)',
    ({ tagIds }) => {
      expect(isTransferMetadataOnlyUpdate({ ...payload, tagIds }, pair)).toBe(true);
      expect(isTransferMetadataOnlyUpdate({ ...payload, tagIds, amount: Money.zero() }, pair)).toBe(false);
    },
  );

  it.each(financialFields)('does not preserve on explicitly provided %s', (_label, fields) => {
    expect(isTransferMetadataOnlyUpdate({ ...payload, ...fields }, pair)).toBe(false);
  });

  it('does not treat a full repeated financial payload or unknown currency field as metadata only', () => {
    const full = {
      ...payload,
      amount: Money.fromCents(16500000),
      destinationAmount: Money.fromCents(1000),
      time: new Date('2026-12-01T00:00:00Z'),
      accountId: 'source',
      destinationAccountId: 'destination',
    };
    expect(isTransferMetadataOnlyUpdate(full, pair)).toBe(false);
    const currency = { ...payload, currencyCode: 'USD' };
    expect(isTransferMetadataOnlyUpdate(currency, pair)).toBe(false);
  });

  it('leaves standalone, orphaned and loan-specific paths alone', () => {
    expect(isTransferMetadataOnlyUpdate(payload, { ...pair, transferId: null })).toBe(false);
    expect(
      isTransferMetadataOnlyUpdate(payload, { ...pair, transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer }),
    ).toBe(false);
    expect(
      isTransferMetadataOnlyUpdate(payload, { ...pair, transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan }),
    ).toBe(false);
  });
});
