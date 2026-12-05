import { ACCOUNT_CATEGORIES, type AccountModel, type BudgetPlanModel } from '@bt/shared/types';
import { uk } from 'date-fns/locale';
import { describe, expect, it } from 'vitest';

import {
  buildCreatePlanPayload,
  cadenceLabel,
  earliestValidPlanStart,
  formatPeriodLabel,
  formatPeriodShortLabel,
  isAttachableAccount,
  isValidCustomInterval,
  isValidPlanStart,
  trashDaysLeft,
  trashedPlansOf,
} from '../helpers';

describe('formatPeriodLabel', () => {
  it('collapses the month and year when the period stays inside one month', () => {
    expect(formatPeriodLabel({ startDate: '2026-09-01', endDate: '2026-10-01' })).toBe('1 – 30 Sep 2026');
  });

  it('repeats the month when the period crosses one', () => {
    expect(formatPeriodLabel({ startDate: '2026-09-16', endDate: '2026-10-16' })).toBe('16 Sep – 15 Oct 2026');
  });

  it('repeats the year when the period crosses one', () => {
    expect(formatPeriodLabel({ startDate: '2026-12-28', endDate: '2027-01-11' })).toBe('28 Dec 2026 – 10 Jan 2027');
  });

  it('formats month names in the passed locale', () => {
    expect(formatPeriodLabel({ startDate: '2026-09-16', endDate: '2026-10-16', locale: uk })).toBe(
      '16 верес. – 15 жовт. 2026',
    );
  });
});

describe('formatPeriodShortLabel', () => {
  it('shows only the month and year for a whole calendar month', () => {
    expect(formatPeriodShortLabel({ startDate: '2026-10-01', endDate: '2026-11-01' })).toBe('Oct 2026');
  });

  it('keeps the days and drops the year for part of a month', () => {
    expect(formatPeriodShortLabel({ startDate: '2026-10-01', endDate: '2026-10-15' })).toBe('1 – 14 Oct');
  });

  it('repeats the month when the period crosses one', () => {
    expect(formatPeriodShortLabel({ startDate: '2026-09-16', endDate: '2026-10-16' })).toBe('16 Sep – 15 Oct');
  });

  it('formats month names in the passed locale', () => {
    expect(formatPeriodShortLabel({ startDate: '2026-10-01', endDate: '2026-11-01', locale: uk })).toBe('жовт. 2026');
  });
});

describe('buildCreatePlanPayload', () => {
  const custom = { unit: 'days' as const, every: 10 };
  const base = { name: 'Budget', accountIds: ['acc-1'], carryPolicy: 'floor' as const, withSuggestedLines: true };

  it('maps monthly to a one-month cadence anchored on the picked day', () => {
    expect(buildCreatePlanPayload({ ...base, preset: 'monthly', startsOn: new Date(2026, 8, 5) })).toEqual({
      ...base,
      type: 'category_caps',
      cadence: 'months',
      intervalN: 1,
      anchorDate: '2026-09-05',
    });
  });

  it('maps semi-monthly to the picked day plus a second day about half a month away', () => {
    expect(buildCreatePlanPayload({ ...base, preset: 'semiMonthly', startsOn: new Date(2026, 8, 3) })).toEqual({
      ...base,
      type: 'category_caps',
      cadence: 'semi_monthly',
      anchorDate: '2026-09-03',
      secondAnchorDay: 18,
    });
  });

  it('leaves the epoch to the backend for a past start date', () => {
    const payload = buildCreatePlanPayload({ ...base, preset: 'monthly', startsOn: new Date(2020, 7, 1) });
    expect(payload.anchorDate).toBe('2020-08-01');
    expect(payload).not.toHaveProperty('epochDate');
  });

  it('picks a semi-monthly day pair the backend accepts for every start day', () => {
    for (let day = 1; day <= 31; day++) {
      const payload = buildCreatePlanPayload({ ...base, preset: 'semiMonthly', startsOn: new Date(2026, 0, day) });
      const smaller = Math.min(day, payload.secondAnchorDay!);
      const larger = Math.max(day, payload.secondAnchorDay!);
      expect(larger - smaller, `day ${day}`).toBeGreaterThanOrEqual(10);
      expect(smaller + 28 - Math.min(larger, 28), `day ${day}`).toBeGreaterThanOrEqual(10);
    }
  });

  it('passes the suggested lines opt-out through', () => {
    expect(
      buildCreatePlanPayload({ ...base, withSuggestedLines: false, preset: 'monthly', startsOn: new Date(2026, 8, 5) }),
    ).toMatchObject({ withSuggestedLines: false });
  });

  it('maps custom to the picked unit and interval', () => {
    expect(buildCreatePlanPayload({ ...base, custom, preset: 'custom', startsOn: new Date(2026, 8, 5) })).toMatchObject(
      {
        cadence: 'days',
        intervalN: 10,
        anchorDate: '2026-09-05',
      },
    );
    expect(
      buildCreatePlanPayload({
        ...base,
        custom: { unit: 'months', every: 3 },
        preset: 'custom',
        startsOn: new Date(2026, 8, 5),
      }),
    ).toMatchObject({ cadence: 'months', intervalN: 3 });
  });

  it('maps biweekly and weekly to day cadences', () => {
    expect(buildCreatePlanPayload({ ...base, preset: 'biweekly', startsOn: new Date(2026, 8, 5) })).toMatchObject({
      cadence: 'days',
      intervalN: 14,
    });
    expect(buildCreatePlanPayload({ ...base, preset: 'weekly', startsOn: new Date(2026, 8, 5) })).toMatchObject({
      cadence: 'days',
      intervalN: 7,
    });
  });
});

describe('isValidPlanStart / earliestValidPlanStart', () => {
  it('accepts the 10 days of an every-10-days cycle ending today', () => {
    const custom = { unit: 'days' as const, every: 10 };
    const today = new Date(2026, 9, 15, 18);
    for (let day = 6; day <= 15; day++) {
      expect(
        isValidPlanStart({ preset: 'custom', custom, startsOn: new Date(2026, 9, day), today }),
        `day ${day}`,
      ).toBe(true);
    }
    expect(isValidPlanStart({ preset: 'custom', custom, startsOn: new Date(2026, 9, 5), today })).toBe(false);
    expect(earliestValidPlanStart({ preset: 'custom', custom, today })).toEqual(new Date(2026, 9, 6));
  });

  it('accepts monthly starts whose next reset is after today', () => {
    const today = new Date(2026, 9, 15);
    expect(isValidPlanStart({ preset: 'monthly', startsOn: new Date(2026, 8, 16), today })).toBe(true);
    expect(isValidPlanStart({ preset: 'monthly', startsOn: new Date(2026, 8, 15), today })).toBe(false);
    expect(earliestValidPlanStart({ preset: 'monthly', today })).toEqual(new Date(2026, 8, 16));
  });

  it('clamps a monthly reset from the 31st to the end of a shorter month', () => {
    expect(isValidPlanStart({ preset: 'monthly', startsOn: new Date(2026, 2, 31), today: new Date(2026, 3, 29) })).toBe(
      true,
    );
    expect(earliestValidPlanStart({ preset: 'monthly', today: new Date(2026, 3, 29) })).toEqual(new Date(2026, 2, 30));
    expect(isValidPlanStart({ preset: 'monthly', startsOn: new Date(2026, 2, 31), today: new Date(2026, 3, 30) })).toBe(
      false,
    );
    expect(earliestValidPlanStart({ preset: 'monthly', today: new Date(2026, 3, 30) })).toEqual(new Date(2026, 3, 1));
  });

  it('resets a first-half semi-monthly start on its second day of the same month', () => {
    const today = new Date(2026, 9, 28);
    expect(isValidPlanStart({ preset: 'semiMonthly', startsOn: new Date(2026, 9, 14), today })).toBe(true);
    expect(isValidPlanStart({ preset: 'semiMonthly', startsOn: new Date(2026, 9, 13), today })).toBe(false);
    expect(earliestValidPlanStart({ preset: 'semiMonthly', today })).toEqual(new Date(2026, 9, 14));
  });

  it('resets a second-half semi-monthly start on its second day of the next month', () => {
    const today = new Date(2026, 9, 10);
    expect(isValidPlanStart({ preset: 'semiMonthly', startsOn: new Date(2026, 8, 25), today })).toBe(true);
    expect(isValidPlanStart({ preset: 'semiMonthly', startsOn: new Date(2026, 8, 24), today })).toBe(false);
    expect(earliestValidPlanStart({ preset: 'semiMonthly', today })).toEqual(new Date(2026, 8, 25));
  });

  it('rejects a future start', () => {
    const today = new Date(2026, 9, 15, 23, 59);
    expect(isValidPlanStart({ preset: 'weekly', startsOn: new Date(2026, 9, 15), today })).toBe(true);
    expect(isValidPlanStart({ preset: 'weekly', startsOn: new Date(2026, 9, 16), today })).toBe(false);
  });

  it('clamps a first-half semi-monthly reset to the end of February', () => {
    const today = new Date(2027, 1, 28);
    expect(isValidPlanStart({ preset: 'semiMonthly', startsOn: new Date(2027, 1, 14), today })).toBe(false);
    expect(earliestValidPlanStart({ preset: 'semiMonthly', today })).toEqual(new Date(2027, 1, 15));
  });

  it('accepts custom monthly starts whose reset is after today', () => {
    const custom = { unit: 'months' as const, every: 3 };
    const today = new Date(2026, 9, 15);
    expect(isValidPlanStart({ preset: 'custom', custom, startsOn: new Date(2026, 6, 16), today })).toBe(true);
    expect(isValidPlanStart({ preset: 'custom', custom, startsOn: new Date(2026, 6, 15), today })).toBe(false);
    expect(earliestValidPlanStart({ preset: 'custom', custom, today })).toEqual(new Date(2026, 6, 16));
  });

  it.each([
    { preset: 'weekly' as const, earliest: new Date(2026, 9, 9), tooEarly: new Date(2026, 9, 8) },
    { preset: 'biweekly' as const, earliest: new Date(2026, 9, 2), tooEarly: new Date(2026, 9, 1) },
  ])('limits a $preset start to the current cycle', ({ preset, earliest, tooEarly }) => {
    const today = new Date(2026, 9, 15);
    expect(isValidPlanStart({ preset, startsOn: earliest, today })).toBe(true);
    expect(isValidPlanStart({ preset, startsOn: tooEarly, today })).toBe(false);
    expect(earliestValidPlanStart({ preset, today })).toEqual(earliest);
  });

  it('ignores the time of day', () => {
    expect(
      isValidPlanStart({ preset: 'monthly', startsOn: new Date(2026, 9, 15, 23, 30), today: new Date(2026, 9, 15, 8) }),
    ).toBe(true);
  });
});

describe('isAttachableAccount', () => {
  const buildAccount = ({ share }: { share?: { isOwner: boolean } } = {}) =>
    ({ accountCategory: ACCOUNT_CATEGORIES.general, share }) as AccountModel;

  it('accepts own accounts and shares the user owns', () => {
    expect(isAttachableAccount({ account: buildAccount() })).toBe(true);
    expect(isAttachableAccount({ account: buildAccount({ share: { isOwner: true } }) })).toBe(true);
  });

  it('rejects accounts shared with the user by someone else', () => {
    expect(isAttachableAccount({ account: buildAccount({ share: { isOwner: false } }) })).toBe(false);
  });

  it('rejects categories a plan cannot attach', () => {
    expect(isAttachableAccount({ account: { accountCategory: ACCOUNT_CATEGORIES.loan } as AccountModel })).toBe(false);
  });
});

describe('trashDaysLeft', () => {
  it('counts down from the retention window by calendar day', () => {
    const now = new Date(2026, 9, 12, 9);
    expect(trashDaysLeft({ deletedAt: new Date(2026, 9, 12, 8).toISOString(), now })).toBe(30);
    expect(trashDaysLeft({ deletedAt: new Date(2026, 9, 10, 23).toISOString(), now })).toBe(28);
  });

  it('stops at zero once the window has passed', () => {
    expect(trashDaysLeft({ deletedAt: new Date(2026, 7, 1).toISOString(), now: new Date(2026, 9, 12) })).toBe(0);
  });
});

describe('trashedPlansOf', () => {
  it('keeps only deleted plans, most recently deleted first', () => {
    const plans = [
      { id: 'old', deletedAt: '2026-10-01T10:00:00.000Z' },
      { id: 'active', deletedAt: null },
      { id: 'recent', deletedAt: '2026-10-11T10:00:00.000Z' },
    ] as BudgetPlanModel[];

    expect(trashedPlansOf({ plans }).map((plan) => plan.id)).toEqual(['recent', 'old']);
    expect(plans.map((plan) => plan.id)).toEqual(['old', 'active', 'recent']);
  });

  it('returns nothing when no plan is deleted', () => {
    expect(trashedPlansOf({ plans: [{ id: 'active', deletedAt: null }] as BudgetPlanModel[] })).toEqual([]);
  });
});

describe('isValidCustomInterval', () => {
  it('accepts only whole intervals within the cadence limit', () => {
    expect(isValidCustomInterval({ unit: 'days', every: 366 })).toBe(true);
    expect(isValidCustomInterval({ unit: 'days', every: 367 })).toBe(false);
    expect(isValidCustomInterval({ unit: 'months', every: 12 })).toBe(true);
    expect(isValidCustomInterval({ unit: 'months', every: 13 })).toBe(false);
    expect(isValidCustomInterval({ unit: 'days', every: 0 })).toBe(false);
    expect(isValidCustomInterval({ unit: 'days', every: 1.5 })).toBe(false);
    expect(isValidCustomInterval({ unit: 'days', every: null })).toBe(false);
  });
});

describe('cadenceLabel', () => {
  it('names the four presets', () => {
    expect(cadenceLabel({ cadence: 'months', intervalN: 1 }).key).toBe('budgetPlans.cadence.monthly');
    expect(cadenceLabel({ cadence: 'semi_monthly', intervalN: 1 }).key).toBe('budgetPlans.cadence.semiMonthly');
    expect(cadenceLabel({ cadence: 'days', intervalN: 14 }).key).toBe('budgetPlans.cadence.biweekly');
    expect(cadenceLabel({ cadence: 'days', intervalN: 7 }).key).toBe('budgetPlans.cadence.weekly');
  });

  it('falls back to an interval-counted label', () => {
    expect(cadenceLabel({ cadence: 'days', intervalN: 10 })).toEqual({
      key: 'budgetPlans.cadence.everyNDays',
      params: { n: 10 },
    });
    expect(cadenceLabel({ cadence: 'months', intervalN: 3 })).toEqual({
      key: 'budgetPlans.cadence.everyNMonths',
      params: { n: 3 },
    });
  });
});
