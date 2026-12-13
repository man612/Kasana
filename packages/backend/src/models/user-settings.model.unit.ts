import { SUPPORTED_LOCALES } from '@bt/shared/i18n/locales';
import { PAYMENT_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';

import { ZodSettingsPatchSchema, ZodSettingsSchema } from './user-settings.model';

describe('ZodSettingsSchema – locale field', () => {
  it('accepts English locale', () => {
    const result = ZodSettingsSchema.safeParse({ locale: SUPPORTED_LOCALES.ENGLISH });
    expect(result.success).toBe(true);
  });

  it('accepts Ukrainian locale', () => {
    const result = ZodSettingsSchema.safeParse({ locale: SUPPORTED_LOCALES.UKRAINIAN });
    expect(result.success).toBe(true);
  });

  it.each(Object.values(SUPPORTED_LOCALES))('accepts every supported locale (%s)', (locale) => {
    const result = ZodSettingsSchema.safeParse({ locale });
    expect(result.success).toBe(true);
    if (result.success) expect(result.data.locale).toBe(locale);
  });

  it('rejects an unsupported locale', () => {
    const result = ZodSettingsSchema.safeParse({ locale: 'xx' });
    expect(result.success).toBe(false);
  });

  it('defaults to English when locale is omitted', () => {
    const result = ZodSettingsSchema.safeParse({});
    expect(result.success).toBe(true);
    if (result.success) expect(result.data.locale).toBe(SUPPORTED_LOCALES.ENGLISH);
  });
});

describe('ZodSettingsPatchSchema – locale field', () => {
  it('accepts English locale', () => {
    const result = ZodSettingsPatchSchema.safeParse({ locale: SUPPORTED_LOCALES.ENGLISH });
    expect(result.success).toBe(true);
  });

  it('accepts Ukrainian locale', () => {
    const result = ZodSettingsPatchSchema.safeParse({ locale: SUPPORTED_LOCALES.UKRAINIAN });
    expect(result.success).toBe(true);
  });

  it.each(Object.values(SUPPORTED_LOCALES))('accepts every supported locale (%s)', (locale) => {
    const result = ZodSettingsPatchSchema.safeParse({ locale });
    expect(result.success).toBe(true);
    if (result.success) expect(result.data.locale).toBe(locale);
  });

  it('rejects an unsupported locale', () => {
    const result = ZodSettingsPatchSchema.safeParse({ locale: 'xx' });
    expect(result.success).toBe(false);
  });

  it('omits locale when not provided (patch schema has no default)', () => {
    const result = ZodSettingsPatchSchema.safeParse({});
    expect(result.success).toBe(true);
    // Patch schema intentionally has no default – absent locale stays undefined
    // so the deep-merge preserves the stored value instead of clobbering it
    if (result.success) expect(result.data.locale).toBeUndefined();
  });
});

describe.each([
  { name: 'stored settings', schema: ZodSettingsSchema },
  { name: 'settings patch', schema: ZodSettingsPatchSchema },
])('$name – transaction form preferences', ({ schema }) => {
  it('preserves explicit values, including an empty list and false flags', () => {
    const transactionForm = {
      optionalFields: [],
      mapPicker: false,
      filterCategoriesByType: false,
      defaultPaymentType: PAYMENT_TYPES.cash,
    };
    const result = schema.parse({ ui: { transactionForm } });
    expect(result.ui?.transactionForm).toStrictEqual(transactionForm);
  });

  it('preserves omission at the object and field levels', () => {
    expect(schema.parse({ ui: {} }).ui).not.toHaveProperty('transactionForm');
    expect(schema.parse({ ui: { transactionForm: {} } }).ui?.transactionForm).toStrictEqual({});
  });

  it.each([
    { optionalFields: ['unknown'] },
    { mapPicker: 'false' },
    { filterCategoriesByType: 0 },
    { defaultPaymentType: 'barter' },
  ])('rejects invalid preferences %j', (transactionForm) => {
    expect(schema.safeParse({ ui: { transactionForm } }).success).toBe(false);
  });
});

describe('settings column layouts: shared validation without PATCH defaults', () => {
  it('fills omitted column arrays only in full settings, not in an incoming patch', () => {
    const ui = { transactionsTable: { desktopView: 'table' }, investmentTransactionsTable: {} };

    expect(ZodSettingsSchema.parse({ ui }).ui).toStrictEqual({
      transactionsTable: { visibleColumns: [], columnOrder: [], desktopView: 'table' },
      investmentTransactionsTable: { visibleColumns: [], columnOrder: [] },
    });
    expect(ZodSettingsPatchSchema.parse({ ui }).ui).toStrictEqual(ui);
  });

  it('preserves explicit clearing, false, and Records-owned column ids in both schemas', () => {
    const ui = {
      transactionsTable: {
        visibleColumns: [],
        columnOrder: ['future-column-id'],
        mobileView: 'list',
        desktopView: 'table',
        extraFilters: [],
        alwaysShowLockedCells: false,
        columnWidths: [{ id: 'future-column-id', widthPx: 5000 }],
      },
      investmentTransactionsTable: { visibleColumns: [], columnOrder: [] },
      transactionsList: { hideUpcoming: false },
    };

    expect(ZodSettingsSchema.parse({ ui }).ui).toStrictEqual(ui);
    expect(ZodSettingsPatchSchema.parse({ ui }).ui).toStrictEqual(ui);
  });

  it.each([
    { mobileView: 'grid' },
    { desktopView: 'grid' },
    { columnWidths: [{ id: 'date', widthPx: 0 }] },
    { columnWidths: [{ id: 'date', widthPx: 5001 }] },
    { columnWidths: Array.from({ length: 101 }, (_, i) => ({ id: `column-${i}`, widthPx: 10 })) },
  ])('enforces the same Records field validation in both schemas (%#)', (transactionsTable) => {
    const input = { ui: { transactionsTable } };
    const full = ZodSettingsSchema.safeParse(input);
    const patch = ZodSettingsPatchSchema.safeParse(input);
    if (full.success || patch.success) throw new Error('Expected both column layout validators to reject');
    expect(patch.error.issues).toStrictEqual(full.error.issues);
  });
});
