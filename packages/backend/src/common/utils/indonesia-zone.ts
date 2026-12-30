import { toUtcDateString } from '@common/utils/date';

// Local calendar keys remain DATEONLY. Convert only at an instant boundary.
export const indonesiaZones = { WIB: 'Asia/Jakarta', WITA: 'Asia/Makassar', WIT: 'Asia/Jayapura' };
export type IndonesiaZone = keyof typeof indonesiaZones;
export const hours = { WIB: 7, WITA: 8, WIT: 9 };
export function calendarDay(zone?: IndonesiaZone | null, instant = new Date()) {
  return toUtcDateString(new Date(instant.getTime() + (zone ? hours[zone] : 0) * 3600000));
}
export function midnight(zone: IndonesiaZone | null, day: string | Date) {
  return new Date(toUtcDateString(day) + 'T00:00:00' + (zone ? '+0' + hours[zone] + ':00' : 'Z'));
}

// date-fns creates local calendar buckets. Give it a date whose local fields
// match the selected Indonesian wall time, without changing persisted instants.
// Adapted from MoneyMatter a5ae725f61 for the three fixed Indonesian offsets.
export function wallClock(date: Date, zone?: IndonesiaZone) {
  if (!zone) return date;
  const shifted = new Date(date.getTime() + hours[zone] * 3600000);
  return new Date(
    shifted.getUTCFullYear(),
    shifted.getUTCMonth(),
    shifted.getUTCDate(),
    shifted.getUTCHours(),
    shifted.getUTCMinutes(),
    shifted.getUTCSeconds(),
    shifted.getUTCMilliseconds(),
  );
}
