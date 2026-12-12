import { expect, it, vi } from 'vitest';

import type { TransactionTimeSection } from './time-sections';
import { captureTimeGroupingAnchor, projectStickyTimeSection } from './transaction-list-viewport';

const days = [8, 7].map((day) => new Date(2026, 10, day, 12));
const sections = days.map(
  (day): TransactionTimeSection => ({ kind: 'time-section', key: `time-day-${+day}`, start: day, end: day }),
);
const items = [
  { key: sections[0]!.key, index: 0, start: 40, end: 76 },
  { key: 'record-first', index: 1, start: 76, end: 136 },
  { key: sections[1]!.key, index: 2, start: 136, end: 172 },
  { key: 'group-next', index: 3, start: 172, end: 232 },
];

it('uses the prior visible section until the next real heading and keeps push nonpositive', () => {
  const at = (offset: number) =>
    projectStickyTimeSection({
      virtualItems: items,
      offset,
      isHeading: (index) => index === 0 || index === 2,
      sectionAt: (index) => sections[Math.floor(index / 2)],
    });
  expect(at(95)).toEqual({ section: sections[0], push: 0 });
  expect(at(116)).toEqual({ section: sections[0], push: -16 });
  expect(at(136)).toBeUndefined();
  expect(at(137)).toEqual({ section: sections[1], push: 0 });
  expect(at(232)).toBeUndefined();
});

it('does not look up a section for a real heading at the boundary or an empty projection', () => {
  const sectionAt = vi.fn(() => undefined);
  const isHeading = (index: number) => index === 0;
  expect(projectStickyTimeSection({ virtualItems: [], offset: 40, isHeading, sectionAt })).toBeUndefined();
  expect(projectStickyTimeSection({ virtualItems: items, offset: 40, isHeading, sectionAt })).toBeUndefined();
  expect(sectionAt).not.toHaveBeenCalled();
  expect(projectStickyTimeSection({ virtualItems: items, offset: 80, isHeading, sectionAt })).toBeUndefined();
  expect(sectionAt).toHaveBeenCalledExactlyOnceWith(1);
});

it('keeps the first visible non-heading identity and its unrounded relative top as the anchor', () => {
  expect(captureTimeGroupingAnchor({ virtualItems: items, offset: 70 })).toEqual({
    key: 'record-first',
    relativeTop: 6,
  });
  expect(captureTimeGroupingAnchor({ virtualItems: items, offset: 79.5 })).toEqual({
    key: 'record-first',
    relativeTop: -3.5,
  });
  expect(captureTimeGroupingAnchor({ virtualItems: items, offset: 136 })).toEqual({
    key: 'group-next',
    relativeTop: 36,
  });
  expect(captureTimeGroupingAnchor({ virtualItems: items, offset: 232 })).toBeUndefined();
});
