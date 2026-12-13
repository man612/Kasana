import { format, getDate, getMonth, getYear, parse, set, startOfDay } from 'date-fns';

type FieldDateMode = 'date' | 'dateTime';
export interface FieldCalendarBounds {
  minDate?: Date;
  maxDate?: Date;
}

// Years below 2000 can be parseable intermediate values while filling a native date input.
export const MIN_FIELD_DATE = new Date('2000-01-01T00:00:00');
const DATE_PATTERN = 'yyyy-MM-dd';
const LOCAL_DATE_PATTERN = 'dd/MM/yyyy';

export const isValidFieldDate = (value: unknown): value is Date =>
  value instanceof Date && !isNaN(value.getTime()) && value >= MIN_FIELD_DATE;

export function parseFieldDate({
  value,
  showWeekday,
  mode,
  modelValue,
}: {
  value: string;
  showWeekday: boolean;
  mode: FieldDateMode;
  modelValue?: Date;
}): Date {
  // new Date('yyyy-MM-dd') reads UTC midnight, the previous day in negative-offset timezones.
  const date = parse(value, showWeekday ? LOCAL_DATE_PATTERN : DATE_PATTERN, new Date());
  if (mode === 'date' || !modelValue) return date;
  return set(modelValue, { year: getYear(date), month: getMonth(date), date: getDate(date) });
}

export const formatFieldDate = ({ date, showWeekday }: { date: Date; showWeekday: boolean }) =>
  format(date, showWeekday ? LOCAL_DATE_PATTERN : DATE_PATTERN);

export function isFieldDateWithinBounds(value: Date | null, { minDate, maxDate }: FieldCalendarBounds = {}): boolean {
  if (!isValidFieldDate(value)) return false;
  const day = +startOfDay(value);
  return (!minDate || day >= +startOfDay(minDate)) && (!maxDate || day <= +startOfDay(maxDate));
}

export const isSameFieldMinute = (date: Date | null | undefined, time: string, now: Date) =>
  Boolean(date) &&
  date!.getFullYear() === now.getFullYear() &&
  date!.getMonth() === now.getMonth() &&
  date!.getDate() === now.getDate() &&
  time === format(now, 'HH:mm');

export const parseFieldTime = (text: string) => {
  if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(text)) return null;
  const [hours, minutes] = text.split(':').map(Number);
  return { hours: hours!, minutes: minutes! };
};
