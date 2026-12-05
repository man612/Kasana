import { PORTFOLIO_TYPE, type AccountModel, type RecordId, type TransactionModel } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { buildFormFingerprint } from './build-form-fingerprint';

const account = (id: string, name = 'Wallet') => ({ id: id as RecordId, name }) as AccountModel;
const transaction = (id: string) => ({ id: id as RecordId }) as TransactionModel;
const makeForm = (overrides: Partial<UI_FORM_STRUCT> = {}): UI_FORM_STRUCT => ({
  amount: 12000,
  account: account('a'),
  category: null,
  time: new Date('2026-12-04T12:00:00Z'),
  paymentType: null,
  type: FORM_TYPES.expense,
  refundedByTxs: null,
  refundsTx: null,
  ...overrides,
});
const fingerprint = (form: UI_FORM_STRUCT, overrides: Partial<Parameters<typeof buildFormFingerprint>[0]> = {}) =>
  buildFormFingerprint({ form, destinationType: 'account', linkedTransaction: null, pendingAttachments: [], ...overrides });

describe('transaction form fingerprint (dismissal contract)', () => {
  it('compares account ids and date values rather than object identity', () => {
    expect(fingerprint(makeForm({ account: account('a', 'Renamed') }))).toBe(fingerprint(makeForm()));
    expect(fingerprint(makeForm({ account: account('b') }))).not.toBe(fingerprint(makeForm()));
    expect(fingerprint(makeForm({ time: new Date('2026-12-04T12:00:01Z') }))).not.toBe(fingerprint(makeForm()));
  });

  it('detects tracked financial values and notes', () => {
    const before = fingerprint(makeForm());
    for (const change of [
      { amount: 12001 },
      { targetAmount: 400 },
      { type: FORM_TYPES.income },
      { note: 'Receipt' },
      { isPlanned: true },
      { originalAmount: 10 },
      { latitude: 0 },
      { longitude: 0 },
    ]) {
      expect(fingerprint(makeForm(change))).not.toBe(before);
    }
  });

  it('normalizes missing optional text and original amount as before', () => {
    expect(fingerprint(makeForm({ note: '', externalUrl: '', externalReference: '', originalAmount: null }))).toBe(
      fingerprint(makeForm()),
    );
  });

  it('ignores tag order without mutating the input array', () => {
    const tags = ['b', 'a'];
    expect(fingerprint(makeForm({ tagIds: tags }))).toBe(fingerprint(makeForm({ tagIds: ['a', 'b'] })));
    expect(tags).toEqual(['b', 'a']);
    expect(fingerprint(makeForm({ tagIds: ['a'] }))).not.toBe(fingerprint(makeForm({ tagIds: tags })));
  });

  it('distinguishes single-account mode, empty multi-account mode and changed payment shares', () => {
    expect(fingerprint(makeForm({ paymentLegs: [] }))).not.toBe(fingerprint(makeForm()));
    const makeLegForm = (amount: number) => makeForm({ paymentLegs: [{ account: account('b'), amount }] });
    expect(fingerprint(makeLegForm(10))).not.toBe(fingerprint(makeLegForm(11)));
  });

  it('ignores payment edit metadata but tracks saved account ids and payment amounts', () => {
    const leg = { account: account('b'), amount: 12, paymentAmount: 20 };
    const before = fingerprint(makeForm({ paymentLegs: [leg] }));
    expect(fingerprint(makeForm({ paymentLegs: [{ ...leg, isPaymentAmountEdited: true }] }))).toBe(before);
    expect(fingerprint(makeForm({ paymentLegs: [{ ...leg, account: null, accountId: 'b' as RecordId }] }))).toBe(before);
    expect(fingerprint(makeForm({ paymentLegs: [{ ...leg, paymentAmount: 21 }] }))).not.toBe(before);
  });

  it('detects split amounts and notes, and refund share or direction changes', () => {
    const split = { category: null, amount: 10, note: 'part' };
    expect(fingerprint(makeForm({ splits: [split] }))).not.toBe(
      fingerprint(makeForm({ splits: [{ ...split, note: 'changed' }] })),
    );
    const refund = { transaction: transaction('r'), splitId: 's', amount: 10 };
    const before = fingerprint(makeForm({ refundsTx: [refund] }));
    expect(fingerprint(makeForm({ refundsTx: [{ ...refund, amount: 11 }] }))).not.toBe(before);
    expect(fingerprint(makeForm({ refundedByTxs: [refund] }))).not.toBe(before);
  });

  it('tracks the portfolio cash choice and treats an unset choice as false', () => {
    const form = makeForm({
      type: FORM_TYPES.transfer,
      toPortfolio: {
        id: 'portfolio-a',
        name: 'Test portfolio',
        userId: 1,
        portfolioType: PORTFOLIO_TYPE.investment,
        description: null,
        displayCurrencyCode: null,
        isEnabled: true,
        createdAt: new Date('2026-12-04T12:00:00Z'),
        updatedAt: new Date('2026-12-04T12:00:00Z'),
        deletedAt: null,
        logoDomain: null,
        logoInitials: null,
        logoColor: null,
        logoIcon: null,
        logoImageId: null,
      },
      portfolioCashAlreadyReflected: false,
    });
    const context = { destinationType: 'portfolio' as const };
    const before = fingerprint(form, context);
    expect(fingerprint({ ...form, portfolioCashAlreadyReflected: true }, context)).not.toBe(before);
    expect(fingerprint({ ...form, portfolioCashAlreadyReflected: undefined }, context)).toBe(before);
    expect(fingerprint({ ...form, portfolioCashAlreadyReflected: false }, context)).toBe(before);
  });

  it('ignores a stale portfolio cash choice when no portfolio is selected', () => {
    expect(fingerprint(makeForm({ portfolioCashAlreadyReflected: true }))).toBe(fingerprint(makeForm()));
  });

  it('detects destination type, linked transaction and pending attachment name/size', () => {
    const form = makeForm();
    const before = fingerprint(form);
    expect(fingerprint(form, { destinationType: 'loan' })).not.toBe(before);
    expect(fingerprint(form, { linkedTransaction: transaction('linked') })).not.toBe(before);
    const file = { name: 'receipt.pdf', size: 20 };
    expect(fingerprint(form, { pendingAttachments: [file] })).not.toBe(before);
    expect(fingerprint(form, { pendingAttachments: [file] })).not.toBe(
      fingerprint(form, { pendingAttachments: [{ ...file, size: 21 }] }),
    );
  });
});
