import type { VirtualItem } from '@tanstack/vue-virtual';

import type { TransactionTimeSection } from './time-sections';

export const TRANSACTION_LIST_TIME_HEADING_HEIGHT = 36;

type ProjectedRow = Pick<VirtualItem, 'index' | 'key' | 'start' | 'end'>;

/** A visual copy should replace only a cut-off section, and yield as the next real heading arrives. */
export function projectStickyTimeSection({
  virtualItems,
  offset,
  isHeading,
  sectionAt,
}: {
  virtualItems: readonly ProjectedRow[];
  offset: number;
  isHeading: (index: number) => boolean;
  sectionAt: (index: number) => TransactionTimeSection | undefined;
}) {
  const firstVisible = virtualItems.find((item) => item.end > offset);
  if (!firstVisible || (firstVisible.start >= offset && isHeading(firstVisible.index))) return undefined;
  const section = sectionAt(firstVisible.index);
  if (!section) return undefined;
  const nextHeading = virtualItems.find((item) => item.start > offset && isHeading(item.index));
  return {
    section,
    push: nextHeading ? Math.min(0, nextHeading.start - offset - TRANSACTION_LIST_TIME_HEADING_HEIGHT) : 0,
  };
}

/** Preserve the already-assigned identity and offset of the first visible non-heading during regrouping. */
export function captureTimeGroupingAnchor({
  virtualItems,
  offset,
}: {
  virtualItems: readonly ProjectedRow[];
  offset: number;
}) {
  const first = virtualItems.find((item) => item.end > offset && !String(item.key).startsWith('time-'));
  return first ? { key: first.key, relativeTop: first.start - offset } : undefined;
}
