import { memo } from 'react';
import Svg, { Circle, Defs, Ellipse, G, LinearGradient, Path, Rect, Stop } from 'react-native-svg';

// A single stitched field behind the portrait. Its centre stays circular on narrow phones.
const petals = Array.from({ length: 15 }, (_, col) =>
  Array.from({ length: 6 }, (_, row) => {
    const x = col * 36 - 76,
      y = row * 36 + 8;
    return (
      'M' +
      x +
      ' ' +
      y +
      'q15 0 15 15q-15 0 -15 -15m-4 0q-15 0 -15 15q15 0 15 -15m0 -4q-15 0 -15 -15q15 0 15 15m4 0q15 0 15 -15q-15 0 -15 15'
    );
  }).join(''),
).join('');

export const Hoop = memo(function Hoop() {
  return (
    <Svg
      accessible={false}
      pointerEvents="none"
      width="100%"
      height={192}
      viewBox="0 0 352 192"
      style={{ position: 'absolute' }}
    >
      <Defs>
        <LinearGradient id="thread" x1="0%" y1="0%" x2="45%" y2="100%">
          <Stop offset="0" stopColor="#FFE6A4" />
          <Stop offset=".38" stopColor="#AA5D32" />
          <Stop offset=".69" stopColor="#EAAA57" />
          <Stop offset="1" stopColor="#7D4328" />
        </LinearGradient>
        <LinearGradient id="cloth" x1="0%" y1="0%" x2="20%" y2="100%">
          <Stop offset="0" stopColor="#43726E" />
          <Stop offset="1" stopColor="#15373F" />
        </LinearGradient>
      </Defs>
      <Path d={petals} fill="none" stroke="#A0D7BD" opacity={0.15} strokeWidth={1.2} />
      <G transform="translate(176 96)">
        <Circle cy={5} r={86} fill="#091D22" />
        <Circle r={85} fill="url(#cloth)" stroke="url(#thread)" strokeWidth={5} />
        <Circle r={77} stroke="#F9D69A" strokeWidth={1.6} strokeDasharray="5 5" strokeLinecap="round" fill="none" />
        <Rect x={-15} y={-94} width={30} height={12} rx={3} stroke="#703C24" strokeWidth={2} fill="url(#thread)" />
        <Circle cy={-88} r={4} fill="#663B27" />
        <Path d="M-2 -86l4 -4" stroke="#F6BF70" strokeWidth={2} />
        <Ellipse cy={49} rx={44} ry={8} fill="#091A20" opacity={0.5} />
        {[-1, 1].map((side) => (
          <G key={side} transform={'scale(' + side + ' 1)'} fill="#FFCF77">
            <Path d="M105 -66q0 12 10 12q-10 0 -10 12q0 -12 -10 -12q10 0 10 -12M95 39q0 9 8 9q-8 0 -8 9q0 -9 -8 -9q8 0 8 -9" />
            <Circle cx={120} cy={-39} r={2.4} />
            <Circle cx={112} cy={60} r={2.6} />
          </G>
        ))}
      </G>
    </Svg>
  );
});
