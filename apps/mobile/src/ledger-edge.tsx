import { useId } from 'react';
import Animated, { FadeIn, ReduceMotion } from 'react-native-reanimated';
import Svg, { ClipPath, Defs, Path, Rect } from 'react-native-svg';

import { motion } from './motion';

// Slanted like the pair of strokes in Lajur's mark. Clip at the exact split.
const marks = Array.from({ length: 16 }, (_, i) => 'M' + (12 + 18 * i) + ' 2l-7 13').join(' ');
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
        <Path d={marks} stroke={coral} strokeWidth={6} strokeLinecap="round" />
        {income > 0 && (
          <Path d={marks} stroke={mint} strokeWidth={6} strokeLinecap="round" clipPath={'url(#' + id + ')'} />
        )}
      </Svg>
    </Animated.View>
  );
}
