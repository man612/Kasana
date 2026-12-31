// Worklets shared by the face, the seam and the open action. The threshold
// uses the final pointer position, not the furthest point in the gesture.
export function pocketPull(x: number, y: number) {
  'worklet';
  if (!Number.isFinite(x) || !Number.isFinite(y) || Math.abs(x) >= 60) return 0;
  return Math.min(1, Math.max(0, -y / 40));
}

// A flat section directly under both paws, with stationary corners. Geometry
// uses the measured panel width so a narrow screen doesn't stretch the grip.
export function pocketSeam(width: number, center: number, grip: number, lift: number, inset = 24) {
  'worklet';
  const y = 34 - lift;
  const left = center - grip;
  const right = center + grip;
  return `M0 46 Q0 ${inset} 26 ${inset} H${left - 55} C${left - 30} ${inset} ${left - 26} ${y} ${left} ${y} H${right} C${right + 24} ${y} ${width} 17 ${width} 46 V50 H0Z`;
}
