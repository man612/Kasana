// Adapted from Kinetik UI Flip Ledger, Glide Radio and Month Bars by Nurullah Turgut.
// MIT license and attribution in kinetik.ts. Local changes: one active face,
// no hidden amounts in the accessibility tree and no animated financial values.
import { useEffect, type ReactNode } from 'react';
import { View } from 'react-native';
import Animated, {
  Easing,
  withTiming,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
} from 'react-native-reanimated';
import Svg, { Path } from 'react-native-svg';

import { motion } from './motion';

export function FlipLedger({ flipped, front, back }: { flipped: boolean; front: ReactNode; back: ReactNode }) {
  const reduced = useReducedMotion();
  const progress = useSharedValue(flipped ? 1 : 0);
  useEffect(() => {
    const target = flipped ? 1 : 0;
    progress.value = reduced ? target : withSpring(target, { ...motion.spring, overshootClamping: true });
  }, [flipped, reduced, progress]);
  const overview = useAnimatedStyle(() => ({
    opacity: 1 - progress.value,
    transform: [{ scale: 1 - 0.04 * progress.value }],
  }));
  const details = useAnimatedStyle(() => ({
    opacity: progress.value,
    transform: [{ translateY: 12 * (1 - progress.value) }, { scale: 0.94 + 0.06 * progress.value }],
  }));
  if (reduced) return <>{flipped ? back : front}</>;
  return (
    <View>
      {[front, back].map((content, i) => {
        const inactive = flipped !== (i === 1);
        return (
          <Animated.View
            key={i}
            pointerEvents={inactive ? 'none' : 'auto'}
            aria-hidden={inactive}
            importantForAccessibility={inactive ? 'no-hide-descendants' : 'auto'}
            style={[inactive && { position: 'absolute', top: 0, left: 0, right: 0 }, i === 0 ? overview : details]}
          >
            {content}
          </Animated.View>
        );
      })}
    </View>
  );
}

export function MonthBar({ fraction, tone, active }: { fraction: number; tone: string; active: boolean }) {
  const reduced = useReducedMotion();
  const height = 92 * Math.min(1, Math.max(0, fraction));
  const grown = useSharedValue(reduced ? height : 0);
  useEffect(() => {
    grown.value = reduced ? height : withTiming(height, { duration: 400, easing: Easing.bezier(0.22, 1, 0.36, 1) });
  }, [height, reduced, grown]);
  const rise = useAnimatedStyle(() => ({ height: grown.value }));
  return (
    <View
      style={{
        height: 92,
        width: 14,
        borderRadius: 7,
        backgroundColor: '#303030',
        alignItems: 'center',
        justifyContent: 'flex-end',
      }}
    >
      <Animated.View style={[{ borderRadius: 7, backgroundColor: tone, width: active ? 14 : 13 }, rise]} />
    </View>
  );
}

// One sliding selection for the whole column, with the same bezier as the
// graph. The adjacent text changes immediately so no intermediate totals appear.
export function InkMarker({ index, step, tone }: { index: number; step: number; tone: string }) {
  const reduced = useReducedMotion();
  const column = useSharedValue(index);
  useEffect(() => {
    column.set(reduced ? index : withTiming(index, { duration: 250, easing: Easing.bezier(0.22, 1, 0.36, 1) }));
  }, [index, reduced, column]);
  const mark = useAnimatedStyle(() => ({
    opacity: step ? 1 : 0,
    transform: [{ translateX: step * column.get() }],
  }));
  return (
    <Animated.View
      pointerEvents="none"
      style={[
        {
          position: 'absolute',
          left: 0,
          top: 0,
          bottom: 0,
          width: step,
          borderRadius: 20,
          backgroundColor: '#FFFFFF12',
          justifyContent: 'flex-end',
          alignItems: 'center',
        },
        mark,
      ]}
    >
      <View style={{ width: 16, height: 3, borderRadius: 2, position: 'absolute', top: 4, backgroundColor: tone }} />
    </Animated.View>
  );
}
// Reveal across a measured label, without using path length as a time or money scale.
export function PeriodStroke() {
  const reduced = useReducedMotion();
  const width = useSharedValue(reduced ? 1 : 0);
  useEffect(() => {
    width.set(reduced ? 1 : withTiming(1, { duration: 240, easing: Easing.out(Easing.cubic) }));
  }, [reduced, width]);
  const reveal = useAnimatedStyle(() => ({ transform: [{ scaleX: width.get() }] }));
  return (
    <Animated.View
      pointerEvents="none"
      aria-hidden
      style={[{ position: 'absolute', left: -2, right: -3, bottom: -7, height: 7, transformOrigin: 'left' }, reveal]}
    >
      <Svg height={7} width="100%" viewBox="0 0 120 7" preserveAspectRatio="none">
        <Path d="M1 4C28 1 75 0 115 2L119 3C88 3 37 3 4 6Z" fill="#5A87FF" />
        <Path d="M12 6Q56 2 96 5Q65 4 12 6" fill="#A4BEFF" />
      </Svg>
    </Animated.View>
  );
}
// Measure a shared, linear width, independent of the length of the ink path.
// The two rails use the larger actual flow as their common denominator.
const sweep = 'M0 5 Q18 2 48 2.6 T96 2 Q109 1 120 3 L120 7 Q96 6 82 8 Q64 9 44 8 Q22 7 0 9Z';
export function CashStroke({ fraction, tone, surface }: { fraction: number; tone: string; surface: string }) {
  const reduced = useReducedMotion();
  const value = Math.max(0, Math.min(1, fraction));
  const progress = useSharedValue(reduced ? value : 0);
  useEffect(() => {
    progress.set(reduced ? value : withTiming(value, { duration: 400, easing: Easing.bezier(0.22, 1, 0.36, 1) }));
  }, [value, reduced, progress]);
  const mask = useAnimatedStyle(() => ({ width: ((1 - progress.get()) * 100 + '%') as `${number}%` }));
  return (
    <View pointerEvents="none" aria-hidden style={{ height: 10, overflow: 'hidden', borderRadius: 4 }}>
      <Svg width="100%" height={10} viewBox="0 0 120 10" preserveAspectRatio="none">
        <Path d={sweep} fill={tone} />
      </Svg>
      <Animated.View
        style={[{ position: 'absolute', height: 10, top: 0, right: 0, backgroundColor: surface + 'B8' }, mask]}
      />
    </View>
  );
}
