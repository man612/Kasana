// Adapted from Kinetik UI Flip Ledger, Glide Radio and Month Bars by Nurullah Turgut.
// MIT license and attribution in kinetik.ts. Local changes: one active face,
// no hidden amounts in the accessibility tree and no animated financial values.
import { useEffect, type ReactNode } from 'react';
import { View } from 'react-native';
import Animated, { useAnimatedStyle, useReducedMotion, useSharedValue, withSpring } from 'react-native-reanimated';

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

// Glide Radio's two springs drive the ends of a single horizontal ink stroke.
// Keep the selected label fixed and legible while the marker catches up.
export function InkMarker({ index, step, tone }: { index: number; step: number; tone: string }) {
  const reduced = useReducedMotion();
  const lead = useSharedValue(index);
  const tail = useSharedValue(index);
  useEffect(() => {
    lead.value = reduced ? index : withSpring(index, { ...motion.spring, overshootClamping: true });
    tail.value = reduced ? index : withSpring(index, { ...motion.spring, stiffness: 205, overshootClamping: true });
  }, [lead, tail, reduced, index]);
  const mark = useAnimatedStyle(() => ({
    opacity: step ? 1 : 0,
    transform: [
      { translateX: ((lead.value + tail.value + 1) / 2) * step - 7 },
      { scaleX: 1 + (Math.abs(lead.value - tail.value) * step) / 14 },
    ],
  }));
  return (
    <Animated.View
      pointerEvents="none"
      style={[
        { position: 'absolute', left: 0, bottom: 1, height: 3, width: 14, borderRadius: 2, backgroundColor: tone },
        mark,
      ]}
    />
  );
}
