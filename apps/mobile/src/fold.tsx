import { ArrowUp, ChartNoAxesColumn } from 'lucide-react-native';
import { useState, useContext, useEffect, useRef, type ReactNode } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, {
  useAnimatedProps,
  useAnimatedStyle,
  useDerivedValue,
  useReducedMotion,
  useSharedValue,
  withSequence,
  withTiming,
  type SharedValue,
} from 'react-native-reanimated';
import Svg, { Path, Defs, RadialGradient, Stop } from 'react-native-svg';

import { wearsOriginal } from './ink';
import { Companion, Oyen, useOyenLayer } from './mascot';
import { pocketSeam } from './pocket-motion';
import { Accent, colors, pocketTone, s, T, Tap } from './ui';

// Paws straddle the top edge. They move with the clasp but never take touches.
function Paw({ coat }: { coat: string }) {
  const [base, highlight, shadow] =
    coat === 'orange'
      ? ['#F1973C', '#FFDF8E', '#AE501C']
      : coat === 'silver'
        ? ['#AAA9A9', '#F3ECE4', '#645F58']
        : ['#B67C52', '#E4BD97', '#673B22'];
  return (
    <Svg width={26} height={21} viewBox="0 0 26 21">
      <Defs>
        <RadialGradient id="pad" cx=".48" cy=".2" r=".85">
          <Stop offset="0" stopColor={highlight} />
          <Stop offset=".72" stopColor={base} />
          <Stop offset="1" stopColor={shadow} />
        </RadialGradient>
      </Defs>
      <Path d="M1 12C1 1 10 1 13 1C22 1 25 6 25 12C25 17 22 19 18 18Q14 21 9 18C3 20 1 16 1 12" fill="url(#pad)" />
      <Path
        d="M9 18Q7 16 8 13M18 18Q19 16 18 13"
        strokeWidth="1.1"
        strokeLinecap="round"
        stroke={shadow}
        opacity=".65"
        fill="none"
      />
    </Svg>
  );
}

const Seam = Animated.createAnimatedComponent(Path);

// The account and the amount share a fold. Its seam follows the paws
// without changing the layout or moving any of the touch targets.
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
  wideValue = false,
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
  wideValue?: boolean;
}) {
  const { width: screen, fontScale } = useWindowDimensions();
  const [measured, measure] = useState(0);
  const width = measured || Math.min(screen, 460);
  const small = width < 352;
  const pull = useSharedValue(0);
  const { look, ready: dressed } = useContext(Companion);
  const onTop = useOyenLayer(panel && !look.hidden);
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
  const show = !look.hidden;
  const ink = wearsOriginal(look);
  const size = panel ? (small ? 64 : 76) : Math.min(114, Math.round(width * 0.28));
  const stacked = show && (wideValue || fontScale > 1.16 || width < 284);
  const graphic = Math.ceil(size * (ink ? 1.56 : 1.44));
  const center = width - Math.ceil(size * (ink ? 0.8 : 0.86));
  const travel = useDerivedValue(() => {
    if (!lively) return 0;
    return 17 * pull.get() + pulse.get() * 3 + (liftProgress?.get() ?? 0) * 3;
  });
  const follow = useAnimatedStyle(() => ({
    transform: [
      { translateX: lively && drag ? drag.get() * 0.035 : 0 },
      { rotate: (lively && drag ? drag.get() / (ink ? 48 : 17) : 0) + directionOfEntry.get() * (ink ? 1 : 4) + 'deg' },
    ],
  }));
  const clasp = useAnimatedStyle(() => ({ transform: [{ translateY: -travel.get() }] }));
  const seam = useAnimatedProps(() => ({
    d: pocketSeam(width, center, size * 0.38, travel.get(), panel ? 33 : 24),
  }));
  const indicator = useAnimatedStyle(() => ({
    transform: [{ translateY: -pull.get() * 3 }],
    opacity: pull.get() >= 1 ? 0 : 1,
  }));
  const ready = useAnimatedStyle(() => ({ opacity: pull.get() >= 1 ? 1 : 0 }));

  return (
    <View
      testID={panel ? 'entry-fold' : 'balance-fold'}
      onLayout={(e) => measure(e.nativeEvent.layout.width)}
      style={{ backgroundColor: pocketTone(accent), overflow: 'hidden' }}
    >
      <View
        style={{
          paddingLeft: panel ? 12 : small ? 16 : 20,
          paddingRight: show && !stacked ? graphic : 16,
          paddingTop: panel ? 9 : 0,
          paddingBottom: 22,
          minHeight: show ? size + (panel ? 22 : 32) : undefined,
          justifyContent: 'center',
        }}
      >
        <View
          testID="money-zone"
          style={
            panel
              ? {
                  backgroundColor: colors.paper,
                  paddingVertical: review ? 8 : 0,
                  borderRadius: 18,
                  paddingHorizontal: 12,
                }
              : undefined
          }
        >
          {children}
        </View>
        {stacked && <View style={{ height: size + (panel ? 8 : 0) }} />}
        {!!lift && !panel && (
          <Tap
            onPress={lift}
            feedback
            accessibilityRole="button"
            accessibilityLabel="Buka analisis"
            style={[s.touch, { alignSelf: 'flex-start', marginTop: 3 }]}
          >
            <View
              style={[
                s.row,
                { paddingHorizontal: 12, minHeight: 34, borderRadius: 18, gap: 6, backgroundColor: colors.paper },
              ]}
            >
              <ChartNoAxesColumn size={17} strokeWidth={2.4} color={colors.ink} />
              <T face="tile" tone={colors.ink}>
                Analisis
              </T>
              <Animated.View style={indicator}>
                <ArrowUp size={15} color={colors.ink} />
              </Animated.View>
              <Animated.View
                pointerEvents="none"
                aria-hidden
                style={[
                  {
                    position: 'absolute',
                    top: 0,
                    left: 0,
                    right: 0,
                    bottom: 0,
                    backgroundColor: colors.paper,
                    borderRadius: 18,
                    alignItems: 'center',
                    justifyContent: 'center',
                  },
                  ready,
                ]}
              >
                <T face="tile" tone={colors.ink}>
                  Lepaskan ↑
                </T>
              </Animated.View>
            </View>
          </Tap>
        )}
      </View>
      {show && (
        <Animated.View
          testID="pocket-grip"
          style={[
            {
              position: 'absolute',
              left: center - size * (ink ? 0.7 : 0.5),
              bottom: ink ? 14 - size * 0.105 : 11,
              zIndex: ink ? 1 : 0,
            },
            clasp,
          ]}
        >
          <Oyen
            onTop={onTop}
            tether={pull}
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
        </Animated.View>
      )}
      {show && (
        <>
          <View
            pointerEvents="none"
            aria-hidden
            style={{ position: 'absolute', left: 0, bottom: -1, width, height: 49 }}
          >
            <Svg width={width} height={49}>
              <Seam animatedProps={seam} fill={colors.raised} />
            </Svg>
          </View>
          {!ink && onTop && dressed && (
            <Animated.View
              testID="pocket-paws"
              pointerEvents="none"
              aria-hidden
              style={[
                {
                  position: 'absolute',
                  left: center - size * 0.5,
                  bottom: 4,
                  width: size,
                  flexDirection: 'row',
                  justifyContent: 'space-between',
                },
                clasp,
              ]}
            >
              <Paw coat={look.coat} />
              <Paw coat={look.coat} />
            </Animated.View>
          )}
        </>
      )}
    </View>
  );
}
