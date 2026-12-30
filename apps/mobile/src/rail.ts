// Geometry and gesture boundaries from Lajur's Compose Dock and WorkspaceSwipe (29a65798c).
export function rail(width: number) {
  'worklet';
  const active = Math.min(112, Math.max(width / 4, width - 3 * 48));
  const cell = (width - active) / 3;
  return { cell, extra: Math.max(0, width - 4 * cell) };
}
export function scrub(width: number, x: number) {
  'worklet';
  if (width <= 0) return 0;
  const { cell, extra } = rail(width);
  return Math.min(3, Math.max(0, (x - (cell + extra) / 2) / cell));
}
export function swipe(width: number, start: number, dx: number, dy: number, page: number) {
  'worklet';
  const target = page + (dx < 0 ? 1 : -1);
  if (start <= 62 || start > width - 24 || Math.abs(dx) < 1.8 * Math.abs(dy) || target < 0 || target > 3) return page;
  return target;
}
