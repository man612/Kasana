// The ring starts at noon and proceeds clockwise in a 100 dp square.
// Centre taps toggle the largest category, small arcs also have full-size row targets.
export function sliceAt(values: number[], x: number, y: number) {
  const dx = x - 50,
    dy = y - 50;
  const radius = Math.hypot(dx, dy);
  if (!Number.isFinite(radius) || radius < 28 || radius > 50) return -1;
  const turn = Math.atan2(dx, -dy) / (2 * Math.PI);
  const target = (turn < 0 ? turn + 1 : turn) * values.reduce((sum, v) => sum + v, 0);
  let cursor = 0;
  return values.findIndex((v) => (cursor += v) > target);
}
export function share(amount: number, total: number) {
  if (total <= 0) return '0%';
  const percentage = Math.round((100 * amount) / total);
  if (!percentage && amount > 0) return '<1%';
  if (percentage === 100 && amount < total) return '>99%';
  return percentage + '%';
}

// Rounded corners follow the slice angle. Cap the gap and the corner on small
// slices so that a very small expense still has a visible arc.
export function dialPath(start: number, part: number, inner = 31) {
  const turn = 2 * Math.PI;
  const span = turn * part;
  const gap = Math.min(0.042, span * 0.08);
  const r = Math.min(3.6, span * 5);
  const a = start * turn + gap;
  const b = start * turn + span - gap;
  function point(t: number, radius: number) {
    return (50 + radius * Math.sin(t)).toFixed(4) + ' ' + (50 - radius * Math.cos(t)).toFixed(4);
  }
  function arc(radius: number, clockwise: boolean) {
    const size = b - a - (2 * r) / radius > Math.PI ? 1 : 0;
    return 'A' + radius + ' ' + radius + ' 0 ' + size + ' ' + (clockwise ? 1 : 0) + ' ';
  }
  return (
    'M' +
    point(a + r / 46, 46) +
    arc(46, true) +
    point(b - r / 46, 46) +
    'Q' +
    point(b, 46) +
    ' ' +
    point(b, 46 - r) +
    'L' +
    point(b, inner + r) +
    'Q' +
    point(b, inner) +
    ' ' +
    point(b - r / inner, inner) +
    arc(inner, false) +
    point(a + r / inner, inner) +
    'Q' +
    point(a, inner) +
    ' ' +
    point(a, inner + r) +
    'L' +
    point(a, 46 - r) +
    'Q' +
    point(a, 46) +
    ' ' +
    point(a + r / 46, 46) +
    'Z'
  );
}
