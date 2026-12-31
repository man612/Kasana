// Also covers Segment Bar in controls.tsx and Status Button in entry-action.tsx.
// https://kinetik-ui.dev/r/segment-bar.json and https://kinetik-ui.dev/r/status-button.json
// Adapted for LAJUR from Kinetik UI's DockSlot and WalletStack.
// https://kinetik-ui.dev/r/dock-bar.json and https://kinetik-ui.dev/r/wallet-stack.json
// Also covers the adaptations in kinetik-ledger.tsx from https://kinetik-ui.dev/r/flip-ledger.json
// https://kinetik-ui.dev/r/glide-radio.json and https://kinetik-ui.dev/r/month-bars.json.
// Keep the Kotlin hit targets fixed. Apply Kinetik's falloff only to the glyphs.
// The wallet's spring is driven by the deck pull instead of an open/close button.
/*
MIT License

Copyright (c) 2026 Nurullah Turgut

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
*/
export function dockFocus(position: number, index: number, compact: boolean) {
  'worklet';
  const d = (position - index) / 1.25;
  const mag = compact ? 1.14 : 1.22;
  const size = 24;
  const scale = 1 + (mag - 1) * Math.exp(-d * d);
  const push = -Math.tanh(d) * (mag - 1) * size * 0.75;
  return { push, lift: (-(scale - 1) * size) / 2, scale };
}

export function fanCard(distance: number, fromFront: number, count: number) {
  'worklet';
  const spread = Math.min(1, Math.abs(distance) / 112);
  const index = count - 1 - fromFront;
  const tilt = (index - (count - 1) / 2) * spread * 3.5;
  return {
    transform: [
      { translateY: -fromFront * spread * 5 },
      { rotate: (distance < 0 ? -tilt : tilt) + 'deg' },
      { scale: 1 - fromFront * 0.03 * (1 - spread) },
    ],
  };
}
