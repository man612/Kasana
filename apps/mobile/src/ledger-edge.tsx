import { memo, useId } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, { FadeIn, ReduceMotion } from 'react-native-reanimated';
import Svg, { ClipPath, Defs, Path, Rect } from 'react-native-svg';

import { motion } from './motion';

// The lip leaves the underlying screen visible around the drag handle.
// Month arrows occupy the open end of the ledger tab.
const contours = {
  sheet: 'M0 36 Q0 1 34 1 H113 C135 1 131 20 155 20 H205 C229 20 225 1 247 1 H326 Q360 1 360 36',
  month: 'M0 28 Q0 1 28 1 H173 C202 1 183 59 216 59 H335 Q360 59 360 84',
};
export const Edge = memo(function Edge({ shape, base }: { shape: keyof typeof contours; base: string }) {
  const edge = contours[shape];
  return (
    <View pointerEvents="none" style={StyleSheet.absoluteFill}>
      <View style={{ ...StyleSheet.absoluteFill, top: 95, backgroundColor: base }} />
      <Svg width="100%" height={96} viewBox="0 0 360 96" preserveAspectRatio="none">
        <Path d={edge + 'V96 H0Z'} fill={base} />
        <Path d={edge} stroke="#FFF8E9" opacity={0.19} strokeWidth={1.1} fill="none" />
      </Svg>
    </View>
  );
});

// Slanted like the pair of strokes in Lajur's mark. Clip at the exact split.
const marks = Array.from({ length: 48 }, (_, i) => 'M' + (4 + 6 * i) + ' 2l-2 13').join(' ');
export function FlowStrip({
  income,
  expense,
  mint,
  coral,
}: {
  income: number;
  expense: number;
  mint: string;
  coral: string;
}) {
  const id = 'flow' + useId().replace(/[^a-zA-Z0-9]/g, '');
  return (
    <Animated.View
      entering={FadeIn.duration(motion.duration).reduceMotion(ReduceMotion.System)}
      pointerEvents="none"
      accessible={false}
    >
      <Svg width="100%" height={17} viewBox="0 0 288 17" preserveAspectRatio="none">
        <Defs>
          <ClipPath id={id}>
            <Rect width={(288 * income) / (income + expense)} height={17} />
          </ClipPath>
        </Defs>
        <Path d={marks} stroke={coral} strokeWidth={3.3} strokeLinecap="round" />
        {income > 0 && (
          <Path d={marks} stroke={mint} strokeWidth={3.3} strokeLinecap="round" clipPath={'url(#' + id + ')'} />
        )}
      </Svg>
    </Animated.View>
  );
}
