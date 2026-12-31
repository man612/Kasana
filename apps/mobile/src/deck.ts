// WalletDeck.kt (29a65798c). The velocity only decides a short, deliberate flick.
export function deckSwipeIndex(current: number, count: number, distance: number, velocity: number) {
  'worklet';
  if (count < 2 || current < 0 || current >= count || !Number.isFinite(distance) || !Number.isFinite(velocity))
    return null;
  const travel = Math.abs(distance);
  if (travel < 20 || (travel < 64 && Math.abs(velocity) < 950)) return null;
  const direction = travel >= 64 ? distance : velocity;
  return (current + (direction < 0 ? 1 : -1) + count) % count;
}

export function deckPeek(width: number, fontScale: number) {
  // Do not let the length of a private balance affect the visible geometry.
  return Math.round(width < 317 || fontScale > 1.23 ? 56 + 30 * fontScale : Math.max(61, Math.min(82, width * 0.188)));
}

// The selected card paints last. With two accounts there is only a right neighbour.
export function pocketSlots(index: number, count: number) {
  const sides = count < 1 ? [] : count === 1 ? [0] : count === 2 ? [1, 0] : [-1, 1, 0];
  return sides.map((side) => ({ side, index: (index + side + count) % count }));
}

// Bound the rotated rectangle, including during an interrupted spring. The
// lower edge slides inside the sleeve. The other three edges must stay free.
export const pocketRatio = 0.735;
export function pocketPose(
  width: number,
  position: number,
  raised: number,
  drag: number,
  pair = false,
  single = false,
) {
  'worklet';
  const side = Math.min(1, Math.max(-1, position));
  const depth = Math.abs(side);
  const pull = Math.min(1, Math.max(-1, drag / 112));
  const lift = Math.min(1, Math.max(0, raised));
  const toward = pair ? Math.abs(side * pull) : Math.max(0, -side * pull);
  const angle = side * (8 + 3 * Math.abs(pull)) + (pull * 8 - (single ? 2 : 5) * (1 - lift)) * (1 - depth);
  const scale = 1 - depth * 0.12 + lift * 0.1 * (1 - depth);
  const w = width * pocketRatio;
  const h = w / 1.586;
  const radians = (Math.abs(angle) * Math.PI) / 180;
  const c = Math.cos(radians),
    s = Math.sin(radians);
  const limit = Math.max(0, (width - (w * c + h * s) * scale) / 2 - 8);
  const top = ((w * s + h * c) * scale) / 2 + 9;
  const bias = pair ? -0.062 * (1 - lift) * (1 - depth) : 0;
  const x = width * (bias + side * 0.157 - toward * side * 0.047) + pull * width * 0.22 * (1 - depth);
  // A neighbour settles deeper into the pocket as the held card rises.
  const rest = single ? 0.068 : 0.182;
  const y =
    h / 2 +
    width *
      ((rest * (1 - lift) + 0.025 * lift) * (1 - depth) +
        depth * (0.064 + 0.16 * lift) -
        toward * 0.054 +
        0.062 * Math.sin(depth * Math.PI) +
        0.119 * Math.abs(pull) * (1 - depth));

  return { x: Math.max(-limit, Math.min(limit, x)), y: Math.max(y, top) - h / 2, angle, scale };
}
