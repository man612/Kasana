import { format } from 'date-fns';
import { enUS, id } from 'date-fns/locale';
import { describe, expect, it } from 'vitest';

import { formatDateSelectorTrigger } from './format-date-selector-trigger';

const now = new Date(2026, 5, 15);
const english = (date: Date, pattern: string) => format(date, pattern, { locale: enUS });
const indonesian = (date: Date, pattern: string) => format(date, pattern, { locale: id });
const policies = [
  { includeCurrentMonthDate: false, monthPattern: 'MMM yyyy' },
  { includeCurrentMonthDate: true, monthPattern: 'MMM yyyy' },
  { includeCurrentMonthDate: true, monthPattern: 'MMMM yyyy' },
] as const;

const label = ({
  from,
  to,
  policy,
  formatFn = english,
  currentMonthLabel = () => 'Current month',
}: {
  from: Date;
  to: Date;
  policy: (typeof policies)[number];
  formatFn?: typeof english;
  currentMonthLabel?: () => string;
}) =>
  formatDateSelectorTrigger({
    period: { from, to },
    now,
    formatFn,
    currentMonthLabel,
    includeCurrentMonthDate: policy.includeCurrentMonthDate,
    monthPattern: () => policy.monthPattern,
  });

describe('formatDateSelectorTrigger', () => {
  it('keeps each variant’s current-month label and localized month', () => {
    const from = new Date(2026, 5, 2);
    const to = new Date(2026, 5, 23);
    expect(policies.map((policy) => label({ from, to, policy }))).toEqual([
      'Current month',
      'Current month · June 2026',
      'Current month · June 2026',
    ]);
    expect(label({ from, to, policy: policies[1], formatFn: indonesian, currentMonthLabel: () => 'Bulan ini' })).toBe(
      'Bulan ini · Juni 2026',
    );
  });

  it('keeps abbreviated and full historical month labels distinct', () => {
    const from = new Date(2025, 9, 1);
    const to = new Date(2025, 9, 31);
    expect(policies.map((policy) => label({ from, to, policy }))).toEqual(['Oct 2025', 'Oct 2025', 'October 2025']);
  });

  it('keeps the established year-only convention, including a multi-year Jan–Dec range', () => {
    for (const policy of policies) {
      expect(label({ from: new Date(2025, 0, 1), to: new Date(2025, 11, 31), policy })).toBe('2025');
      expect(label({ from: new Date(2024, 0, 1), to: new Date(2025, 11, 31), policy })).toBe('2024');
    }
  });

  it('preserves range punctuation, date precision, and lazy current-month translation', () => {
    const currentMonthLabel = () => {
      throw new Error('not a current-month label');
    };
    for (const policy of policies) {
      expect(label({ from: new Date(2025, 8, 3), to: new Date(2025, 10, 19), policy, currentMonthLabel })).toBe(
        '03 Sep – 19 Nov 2025',
      );
      expect(label({ from: new Date(2024, 11, 3), to: new Date(2025, 0, 19), policy, currentMonthLabel })).toBe(
        '03 Dec 2024 – 19 Jan 2025',
      );
    }
  });
});
