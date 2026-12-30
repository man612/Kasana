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
