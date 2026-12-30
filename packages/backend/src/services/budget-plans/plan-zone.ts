import { toUtcDateString } from '@common/utils/date';

// Local calendar keys remain DATEONLY. Convert only at an instant boundary.
export const planZones = { WIB: 'Asia/Jakarta', WITA: 'Asia/Makassar', WIT: 'Asia/Jayapura' };
export type PlanZone = keyof typeof planZones;
const hours = { WIB: 7, WITA: 8, WIT: 9 };
export function planDay(zone?: PlanZone | null, instant = new Date()) {
  return toUtcDateString(new Date(instant.getTime() + (zone ? hours[zone] : 0) * 3600000));
}
export function planMidnight(zone: PlanZone | null, day: string | Date) {
  return new Date(toUtcDateString(day) + 'T00:00:00' + (zone ? '+0' + hours[zone] + ':00' : 'Z'));
}
