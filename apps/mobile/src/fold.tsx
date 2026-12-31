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

export function foldTone(accent: typeof accents.vivid) {
  return accent === accents.white ? '#363636' : accent === accents.vivid ? '#365BDD' : accent.action;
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
  const size = panel ? (small ? 49 : 62) : small ? 56 : 64;
  const show = !look.hidden;
  const blue = accent !== accents.white;
  return (
    <View
      testID={panel ? 'entry-fold' : 'balance-fold'}
      style={{
        backgroundColor: foldTone(accent),
        overflow: 'hidden',
        paddingHorizontal: panel ? 16 : small ? 20 : 24,
        minHeight: panel ? undefined : size + 51,
        paddingTop: panel ? 12 : 0,
        paddingBottom: show && stacked ? size + 12 : panel ? 23 : 26,
      }}
    >
      <View style={{ paddingRight: show && !stacked ? size * 1.26 + (small ? 5 : 12) : 0 }}>{children}</View>
      {show && (
        <View style={{ position: 'absolute', right: small ? 14 : 22, bottom: 2 }}>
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
      <Animated.View
        pointerEvents="none"
        aria-hidden
        style={[
          { position: 'absolute', left: -22, right: -22, bottom: -1, height: 28, transformOrigin: 'bottom' },
          slide,
        ]}
      >
        <Svg width="100%" height={28} viewBox="0 0 400 28" preserveAspectRatio="none">
          <Path fill={blue ? '#96B8FF' : '#959595'} d="M0 24 C79 -5 138 26 216 9 S299 37 400 1 V28 H0Z" />
          <Path fill={colors.raised} d="M0 25 C79 0 138 28 216 12 S299 39 400 3 V28 H0Z" />
        </Svg>
      </Animated.View>
    </View>
  );
}
