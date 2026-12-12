export const YEAR_PAGE_SIZE = 48;

/** The visible year cells, clipped at the upper end of the year list. */
export function calendarPickerYears({ startYear, maxYear }: { startYear: number; maxYear: number }) {
  const count = Math.min(YEAR_PAGE_SIZE, maxYear - startYear + 1);
  return Array.from({ length: count }, (_, index) => startYear + index);
}

/** The next window start can leave a short last page. */
export function offsetCalendarYearWindow({
  startYear,
  direction,
  minYear,
  maxYear,
}: {
  startYear: number;
  direction: number;
  minYear: number;
  maxYear: number;
}) {
  return Math.max(minYear, Math.min(maxYear, startYear + direction * YEAR_PAGE_SIZE));
}

/** Center a selected year without pushing a full window past the last year. */
export function centerCalendarYearWindow({
  year,
  minYear,
  maxYear,
}: {
  year: number;
  minYear: number;
  maxYear: number;
}) {
  return Math.max(minYear, Math.min(year - YEAR_PAGE_SIZE / 2, maxYear - YEAR_PAGE_SIZE + 1));
}

/** Visual coordinates only; the owner still decides whether the indicator is shown. */
export function calendarPickerIndicatorStyle({ index, columns }: { index: number; columns: 3 | 4 }) {
  return {
    '--pick-column': index % columns,
    '--pick-row': Math.floor(index / columns),
  };
}
