// Geometry and gesture boundaries from Lajur's Compose Dock and WorkspaceSwipe (29a65798c).
export function rail(width: number) {
  'worklet';
  const active = Math.min(112, Math.max(width / 4, width - 3 * 48));
  const cell = (width - active) / 3;
  return { cell, extra: Math.max(0, width - 4 * cell) };
}
export function scrub(width: number, x: number) {
  'worklet';
  if (width <= 0 || !Number.isFinite(x)) return 0;
  const { cell, extra } = rail(width);
  return Math.min(3, Math.max(0, (x - (cell + extra) / 2) / cell));
}

function smooth(fraction: number) {
  'worklet';
  const t = Math.max(0, Math.min(1, fraction));
  return t * t * (3 - 2 * t);
}

// The word must fit both the highlight and the slot. Move the icon first.
export function slot(width: number, position: number, index: number, word: number, compact: boolean) {
  'worklet';
  const { cell, extra } = rail(width);
  const p = Math.max(0, Math.min(3, position));
  const phase = Math.max(0, 1 - Math.abs(index - p));
  const size = cell + extra * phase;
  const needed = word + 12 + (compact ? 0 : 24 + 5);
  const open = word > 0 && cell + extra >= needed ? smooth((phase - 0.38) / 0.42) : 0;
  const alpha = word > 0 && size >= needed ? smooth((phase - 0.65) / 0.35) : 0;
  return { size, phase, open, alpha };
}

function direction(width: number, start: number, dx: number, dy: number, page: number) {
  'worklet';
  if (!Number.isFinite(width) || !Number.isFinite(start) || !Number.isFinite(dx) || !Number.isFinite(dy)) return page;
  const target = page + (dx < 0 ? 1 : -1);
  if (start <= 62 || start > width - 24 || Math.abs(dx) < 1.8 * Math.abs(dy) || target < 0 || target > 3) return page;
  return target;
}

export function swipePreview(width: number, start: number, dx: number, dy: number, page: number) {
  'worklet';
  if (start >= width - 24 || Math.abs(dx) <= 12 || Math.abs(dx) <= 1.8 * Math.abs(dy)) return 0;
  if (direction(width, start, dx, dy, page) === page) return 0;
  return Math.min(width * 0.2, Math.max(-width * 0.2, dx * 0.36));
}

export function swipe(width: number, start: number, dx: number, dy: number, page: number) {
  'worklet';
  return Math.abs(dx) > 100 ? direction(width, start, dx, dy, page) : page;
}
