import { useContext, useEffect, useRef, type ReactNode } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useDerivedValue,
  useReducedMotion,
  useSharedValue,
  withSequence,
  withTiming,
  type SharedValue,
} from 'react-native-reanimated';
import Svg, { Path } from 'react-native-svg';

import { Companion, Oyen } from './mascot';
import { Accent, accents, colors } from './ui';

function foldTone(accent: typeof accents.vivid) {
  return accent === accents.white ? '#363636' : accent === accents.vivid ? '#3159D9' : accent.action;
}

// The account and the amount share a fold. Its crest follows the active
// card without changing the layout or moving any of the touch targets.
export function Fold({
  children,
  pending,
  review,
  hidden,
  empty,
  joy,
  lift,
  drag,
  beat = 0,
  kind,
  failed = false,
  liftProgress,
  panel = false,
  stacked = false,
}: {
  children: ReactNode;
  pending?: boolean;
  review?: boolean;
  empty?: boolean;
  hidden?: boolean;
  joy?: number;
  lift?: () => void;
  drag?: SharedValue<number>;
  beat?: number;
  kind?: 'expense' | 'income' | 'transfer';
  failed?: boolean;
  liftProgress?: SharedValue<number>;
  panel?: boolean;
  stacked?: boolean;
}) {
  const { width } = useWindowDimensions();
  const small = width < 352;
  const { look } = useContext(Companion);
  const accent = useContext(Accent);
  const reduced = useReducedMotion();
  // Only an edit event, never an amount or a note, reaches the animation.
  const pulse = useSharedValue(0);
  const previous = useRef(beat);
  const lively = !reduced && look.lively && !look.hidden && !hidden && !pending;
  useEffect(() => {
    if (!lively) pulse.set(0);
    else if (beat !== previous.current)
      pulse.set(withSequence(withTiming(1, { duration: 75 }), withTiming(0, { duration: 180 })));
    previous.current = beat;
  }, [beat, lively, pulse]);
  const directionOfEntry = useSharedValue(0);
  useEffect(() => {
    const tilt = failed ? 0 : kind === 'income' ? -1 : kind === 'transfer' ? 0 : 1;
    directionOfEntry.set(lively ? withTiming(tilt, { duration: 200 }) : 0);
  }, [kind, failed, directionOfEntry, lively]);
  // The pupils lead the head. Lids still belong to Oyen's blink/sleep state.
  const gaze = useDerivedValue(() => {
    if (!lively) return 0;
    if (failed) return -0.85;
    if (panel) return Math.max(-1, -0.4 - pulse.get() * 0.55 + directionOfEntry.get() * 0.27);
    return Math.max(-1, Math.min(1, (drag?.get() ?? 0) / 84 - (liftProgress?.get() ?? 0) * 0.45));
  });
  const follow = useAnimatedStyle(() => {
    const direction = lively && drag ? drag.get() / 112 : 0;
    const raised = lively && liftProgress ? liftProgress.get() : 0;
    return {
      transform: [
        { translateX: direction * 5 },
        { translateY: -pulse.get() * 4 - raised * 3 },
        { rotate: direction * 7 - raised * 5 - pulse.get() * 4 + directionOfEntry.get() * 5 + 'deg' },
      ],
    };
  });
  const slide = useAnimatedStyle(() => ({
    transform: [
      { translateX: !reduced && drag ? drag.get() * 0.16 : 0 },
      { scaleY: reduced ? 1 : 1 + (liftProgress?.get() ?? 0) * 0.24 + pulse.get() * 0.12 },
    ],
  }));
  const size = panel ? (small ? 53 : 63) : small ? 72 : 84;
  const show = !look.hidden;
  const right = small ? 10 : 16;
  const paper = '#F7F5ED';
  return (
    <View
      testID={panel ? 'entry-fold' : 'balance-fold'}
      style={{
        backgroundColor: panel ? paper : foldTone(accent),
        overflow: 'hidden',
        paddingHorizontal: 16,
        minHeight: panel ? undefined : size + 16,
        paddingTop: panel ? 12 : 0,
        paddingBottom: show && stacked ? size + 15 : panel ? 17 : 29,
      }}
    >
      {!panel && (
        <Animated.View
          pointerEvents="none"
          aria-hidden
          style={[{ position: 'absolute', right: -20, top: 0, bottom: 0, width: 185 }, slide]}
        >
          <Svg viewBox="0 0 185 112" width="100%" height="100%" preserveAspectRatio="none">
            {Array.from({ length: 19 }, (_, i) => (
              <Path
                key={i}
                d={`M${i * 7} 122 C${74 + i * 3} 65 ${31 + i * 6} ${3 + i * 4} 190 ${i * 5 - 52}`}
                fill="none"
                stroke="#FFFFFF"
                strokeWidth={1}
                strokeOpacity={0.18}
              />
            ))}
          </Svg>
        </Animated.View>
      )}
      <View style={{ paddingRight: show && !stacked ? size * 1.25 + right - 12 : 0 }}>{children}</View>
      {show && (
        <View style={{ position: 'absolute', right, bottom: panel ? 4 : 2 }}>
          <Oyen
            response={follow}
            gaze={gaze}
            size={size}
            panel={panel}
            pending={pending}
            review={review}
            empty={empty}
            nap={hidden}
            joy={joy}
            lift={lift}
          />
        </View>
      )}
      <View
        pointerEvents="none"
        aria-hidden
        style={{ position: 'absolute', left: 0, right: 0, bottom: -1, height: panel ? 7 : 23 }}
      >
        {panel ? (
          <Svg width="100%" height={7} viewBox="0 0 320 9" preserveAspectRatio="none">
            <Path fill={colors.raised} d={'M0 8' + 'l4 -4 4 4'.repeat(40) + 'V9H0Z'} />
          </Svg>
        ) : (
          <Svg width="100%" height={23} viewBox="0 0 320 23" preserveAspectRatio="none">
            <Path fill={colors.raised} d="M0 22 C0 -6 38 0 92 8 S205 14 245 9 S320 -8 320 22 V24 H0Z" />
          </Svg>
        )}
      </View>
    </View>
  );
}
