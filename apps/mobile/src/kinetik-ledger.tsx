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

import { motion } from './motion';

export function FlipLedger({ flipped, front, back }: { flipped: boolean; front: ReactNode; back: ReactNode }) {
  const reduced = useReducedMotion();
  const progress = useSharedValue(flipped ? 1 : 0);
  useEffect(() => {
    const target = flipped ? 1 : 0;
    progress.value = reduced ? target : withSpring(target, { ...motion.spring, overshootClamping: true });
  }, [flipped, reduced, progress]);
  const sheet = useAnimatedStyle(() => ({
    transform: [{ scale: 1 + (reduced ? 0 : Math.sin(progress.value * Math.PI) * 0.022) }],
  }));
  const frontStyle = useAnimatedStyle(() => ({
    opacity: progress.value < 0.5 ? 1 : 0,
    transform: [{ perspective: 1200 }, { rotateY: progress.value * 180 + 'deg' }],
  }));
  const backStyle = useAnimatedStyle(() => ({
    opacity: progress.value >= 0.5 ? 1 : 0,
    transform: [{ perspective: 1200 }, { rotateY: progress.value * 180 - 180 + 'deg' }],
  }));
  if (reduced || !back) return <>{flipped && back ? back : front}</>;
  return (
    <Animated.View style={[sheet, { flexGrow: 1 }]}>
      {[front, back].map((node, i) => {
        const inactive = flipped !== (i === 1);
        return (
          <Animated.View
            key={i}
            pointerEvents={inactive ? 'none' : 'auto'}
            aria-hidden={inactive}
            importantForAccessibility={inactive ? 'no-hide-descendants' : 'auto'}
            style={[
              !inactive && { flexGrow: 1 },
              inactive && { position: 'absolute', top: 0, left: 0, right: 0 },
              i === 0 ? frontStyle : backStyle,
            ]}
          >
            {node}
          </Animated.View>
        );
      })}
    </Animated.View>
  );
}
export function MonthBar({ fraction, tone, active }: { fraction: number; tone: string; active: boolean }) {
  const reduced = useReducedMotion();
  const height = 58 * Math.min(1, Math.max(0, fraction));
  const grown = useSharedValue(height);
  useEffect(() => {
    grown.value = reduced ? height : withSpring(height, { ...motion.spring, overshootClamping: true });
  }, [height, reduced, grown]);
  const rise = useAnimatedStyle(() => ({ transform: [{ scaleY: Math.max(0, grown.value) / 58 }] }));
  return (
    <View style={{ height: 58, width: 9, justifyContent: 'flex-end' }}>
      <Animated.View
        style={[
          { height: 58, borderRadius: 5, transformOrigin: 'bottom', backgroundColor: tone, opacity: active ? 1 : 0.54 },
          rise,
        ]}
      />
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
          bottom: 7,
          width: step,
          borderRadius: 14,
          backgroundColor: '#FFFFFF1C',
          justifyContent: 'flex-end',
          alignItems: 'center',
        },
        mark,
      ]}
    >
      <View style={{ width: 14, height: 3, borderRadius: 2, bottom: -5, backgroundColor: tone }} />
    </Animated.View>
  );
}
// Discrete comparative scale, both columns share one maximum. Only reveal the
// actual filled length; never interpolate the rupiah labels.
const ticks = Array.from({ length: 26 }, (_, i) => i);
export function CashTicks({ fraction, tone }: { fraction: number; tone: string }) {
  const reduced = useReducedMotion();
  const progress = useSharedValue(0);
  useEffect(() => {
    progress.set(reduced ? fraction : withTiming(fraction, { duration: 400, easing: Easing.bezier(0.22, 1, 0.36, 1) }));
  }, [fraction, reduced, progress]);
  const mask = useAnimatedStyle(() => ({ width: ((1 - progress.get()) * 100 + '%') as `${number}%` }));
  const strip = (
    <View style={{ flexDirection: 'row', justifyContent: 'space-between', width: '100%' }}>
      {ticks.map((i) => (
        <View key={i} style={{ backgroundColor: tone, width: 3, height: 10, borderRadius: 2 }} />
      ))}
    </View>
  );
  return (
    <View pointerEvents="none" aria-hidden style={{ height: 10 }}>
      {strip}
      <Animated.View
        style={[{ position: 'absolute', height: 10, top: 0, right: 0, backgroundColor: '#080808BD' }, mask]}
      />
    </View>
  );
}
