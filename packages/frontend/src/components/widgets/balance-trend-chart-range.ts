import { startOfDay } from 'date-fns';

// Calculate it manually so chart will always have first and last ticks (dates)
export function generateDateSteps({
  datesToShow = 5,
  fromDate,
  toDate,
}: {
  datesToShow?: number;
  fromDate: Date;
  toDate: Date;
}) {
  const start = startOfDay(fromDate).getTime();
  const end = startOfDay(toDate).getTime();
  const duration = end - start;
  const dates = [start];

  for (let i = 1; i < datesToShow - 1; i++) {
    const nextDate = start + (duration * i) / (datesToShow - 1);
    dates.push(Math.floor(nextDate));
  }

  dates.push(end);

  return dates;
}

export function getChartWindow<T>({
  data,
  start,
  windowSize,
}: {
  data: T[];
  start: number | null;
  windowSize: number;
}): T[] | null {
  const lastStart = Math.max(0, data.length - windowSize);
  if (lastStart === 0 || start === null) return null;
  const clampedStart = Math.min(start, lastStart);
  return data.slice(clampedStart, clampedStart + windowSize);
}

export function moveChartWindowStart({
  start,
  lastStart,
  points,
}: {
  start: number | null;
  lastStart: number;
  points: number;
}): number {
  return start === null ? (points < 0 ? lastStart : 0) : Math.max(0, Math.min(lastStart, start + points));
}
