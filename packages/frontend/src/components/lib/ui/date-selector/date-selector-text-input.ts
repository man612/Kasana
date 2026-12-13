import { isValid, parse } from 'date-fns';

import type { CellId, DateSelectorFilterMode, DateSelectorPeriodType } from './types';

interface ParsedDateInput {
  periodType: DateSelectorPeriodType;
  filterMode: DateSelectorFilterMode;
  start: CellId;
  end: CellId | null;
  /** For day-level parsing */
  dayStart?: Date;
  dayEnd?: Date;
}

const MONTH_NAMES: Record<string, number> = {
  jan: 0,
  january: 0,
  feb: 1,
  february: 1,
  mar: 2,
  march: 2,
  apr: 3,
  april: 3,
  may: 4,
  jun: 5,
  june: 5,
  jul: 6,
  july: 6,
  aug: 7,
  august: 7,
  sep: 8,
  september: 8,
  oct: 9,
  october: 9,
  nov: 10,
  november: 10,
  dec: 11,
  december: 11,
};

/** Parse user text input into a date selector state */
export function parseDateInput({ input }: { input: string }): ParsedDateInput | null {
  const trimmed = input.trim();
  if (!trimmed) return null;

  const currentYear = new Date().getFullYear();

  // "2025" — year
  if (/^\d{4}$/.test(trimmed)) {
    const year = parseInt(trimmed, 10);
    if (year >= 1900 && year <= 2100) {
      return { periodType: 'year', filterMode: 'is', start: { year, index: 0 }, end: null };
    }
  }

  // "Q1" or "Q4 2025"
  const quarterMatch = trimmed.match(/^Q([1-4])(?:\s+(\d{4}))?$/i);
  if (quarterMatch) {
    const qIndex = parseInt(quarterMatch[1]!, 10) - 1;
    const year = quarterMatch[2] ? parseInt(quarterMatch[2]!, 10) : currentYear;
    return { periodType: 'quarter', filterMode: 'is', start: { year, index: qIndex }, end: null };
  }

  // "H1" or "H2 2025"
  const halfMatch = trimmed.match(/^H([12])(?:\s+(\d{4}))?$/i);
  if (halfMatch) {
    const hIndex = parseInt(halfMatch[1]!, 10) - 1;
    const year = halfMatch[2] ? parseInt(halfMatch[2]!, 10) : currentYear;
    return { periodType: 'half-year', filterMode: 'is', start: { year, index: hIndex }, end: null };
  }

  // "Jan 2025" or "January 2025" or "Jan" — month
  const monthYearMatch = trimmed.match(/^([a-zA-Z]+)(?:\s+(\d{4}))?$/);
  if (monthYearMatch) {
    const monthName = monthYearMatch[1]!.toLowerCase();
    const monthIndex = MONTH_NAMES[monthName];
    if (monthIndex !== undefined) {
      const year = monthYearMatch[2] ? parseInt(monthYearMatch[2]!, 10) : currentYear;
      return { periodType: 'month', filterMode: 'is', start: { year, index: monthIndex }, end: null };
    }
  }

  // "01/2025" or "1/2025" — month/year
  const monthSlashYear = trimmed.match(/^(\d{1,2})\/(\d{4})$/);
  if (monthSlashYear) {
    const month = parseInt(monthSlashYear[1]!, 10) - 1;
    const year = parseInt(monthSlashYear[2]!, 10);
    if (month >= 0 && month <= 11) {
      return { periodType: 'month', filterMode: 'is', start: { year, index: month }, end: null };
    }
  }

  // Date formats: "10/05/2025", "2025-05-10", "10.05.2025"
  const dateFormats = ['dd/MM/yyyy', 'yyyy-MM-dd', 'dd.MM.yyyy'];
  for (const fmt of dateFormats) {
    const parsed = parse(trimmed, fmt, new Date());
    if (isValid(parsed) && parsed.getFullYear() >= 1900 && parsed.getFullYear() <= 2100) {
      return {
        periodType: 'day',
        filterMode: 'is',
        start: { year: parsed.getFullYear(), index: parsed.getMonth() },
        end: null,
        dayStart: parsed,
        dayEnd: parsed,
      };
    }
  }

  return null;
}
