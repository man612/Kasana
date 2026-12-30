import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { AppState, Image, Platform, View } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  useReducedMotion,
  withTiming,
  withSequence,
  withSpring,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { storage } from './api';
import { Tap, motion } from './motion';

export const coats = { orange: 'Oren', mocha: 'Moka', silver: 'Perak', off: 'Sembunyikan' };
export type Coat = keyof typeof coats;
export const Companion = createContext({
  coat: 'orange' as Coat,
  choose: (_v: Coat) => {},
  lively: true,
  setLively: (_v: boolean) => {},
});
// Nested pickers and planning sheets are outside the main screen's overlay state.
const Panels = createContext({
  front: undefined as string | undefined,
  register: (_id: string): (() => void) => () => {},
});
export function CompanionProvider({ children }: { children: ReactNode }) {
  const [panels, setPanels] = useState<string[]>([]);
  const register = useCallback((id: string) => {
    setPanels((ids) => [...ids, id]);
    return () => setPanels((ids) => ids.filter((key) => key !== id));
  }, []);
  const [coat, change] = useState<Coat>('orange');
  const [lively, set] = useState(true);
  useEffect(() => {
    void storage
      .read('lajur.oyen')
      .then((value) => {
        if (!value) return;
        const [key, mode] = value.split('/');
        if (Object.hasOwn(coats, key)) change(key as Coat);
        set(mode !== 'calm');
      })
      .catch(() => undefined);
  }, []);
  function update(next: Coat, active: boolean) {
    change(next);
    set(active);
    void storage.write('lajur.oyen', next + '/' + (active ? 'play' : 'calm')).catch(() => undefined);
  }
  return (
    <Companion.Provider value={{ coat, choose: (v) => update(v, lively), lively, setLively: (v) => update(coat, v) }}>
      <Panels.Provider value={{ front: panels.at(-1), register }}>{children}</Panels.Provider>
    </Companion.Provider>
  );
}

const art = require('../assets/oyen.png');
export function Oyen({
  size = 42,
  panel = false,
  pending = false,
  joy = 0,
  nap = false,
  lift,
}: {
  size?: number;
  panel?: boolean;
  pending?: boolean;
  joy?: number;
  nap?: boolean;
  lift?: () => void;
}) {
  const { coat, lively } = useContext(Companion);
  const id = useId();
  const { front, register } = useContext(Panels);
  useLayoutEffect(() => {
    if (panel) return register(id);
  }, [id, panel, register]);
  const visible = panel ? front === id : front === undefined;
  const reduced = useReducedMotion();
  const hop = useSharedValue(0),
    wag = useSharedValue(0),
    blink = useSharedValue(1);
  const [happy, react] = useState(false);
  const [active, setActive] = useState(AppState.currentState !== 'background');
  const awake = active && visible && coat !== 'off';
  const play = awake && !reduced;
  const waiting = pending || nap;
  const previous = useRef(joy);
  useEffect(() => {
    const sub = AppState.addEventListener('change', (s) => setActive(s === 'active'));
    return () => sub.remove();
  }, []);
  useEffect(() => {
    if (!play || !lively || waiting || happy) return;
    const timer = setInterval(() => {
      wag.value = withSequence(withTiming(1, { duration: 450 }), withSpring(0, motion.spring));
      blink.value = withSequence(withTiming(0.06, { duration: 82 }), withTiming(1, { duration: 96 }));
    }, 6200);
    return () => clearInterval(timer);
  }, [play, lively, waiting, happy, wag, blink]);
  useEffect(() => {
    // A remounted page inherits the book's receipt count. Never replay it.
    if (awake && !waiting && joy > previous.current) react(true);
    previous.current = joy;
    if (!awake || waiting) {
      react(false);
      hop.value = 0;
      wag.value = 0;
      blink.value = 1;
    }
  }, [joy, awake, waiting, hop, wag, blink]);
  useEffect(() => {
    if (!happy || waiting || !awake) return;
    if (play) {
      hop.value = withSequence(
        withTiming(-0.26, { duration: 74 }),
        withSpring(1, motion.spring),
        withSpring(0, motion.spring),
      );
      wag.value = withSequence(
        withTiming(-1, { duration: 110 }),
        withTiming(1, { duration: 180 }),
        withSpring(0, motion.spring),
      );
    }
    const t = setTimeout(() => react(false), 850);
    return () => clearTimeout(t);
  }, [happy, play, waiting, awake, wag, hop]);
  const dx = useSharedValue(0),
    dy = useSharedValue(0);
  const canLift = !!lift;
  const stroke = (up: boolean) => {
    if (up) lift?.();
    else if (!waiting) react(true);
  };
  const drag = Gesture.Pan()
    .enabled(awake && (canLift || play))
    .maxPointers(1)
    .minDistance(4)
    .onUpdate((e) => {
      if (!play) return;
      dx.value = Math.max(-1, Math.min(1, e.translationX / size));
      dy.value = Math.max(-1, Math.min(1, e.translationY / size));
      wag.value = withSpring(-dx.value * 1.3, { stiffness: 210, damping: 15 });
    })
    .onFinalize((e, ok) => {
      dx.value = withSpring(0, motion.spring);
      dy.value = withSpring(0, motion.spring);
      wag.value = withSpring(0, { stiffness: 180, damping: 11 });
      if (ok) scheduleOnRN(stroke, canLift && e.translationY < -40 && Math.abs(e.translationX) < 60);
    });
  const pull = useAnimatedStyle(() => ({
    transform: [
      { translateX: dx.value * size * 0.24 },
      { translateY: dy.value * size * (canLift ? 0.62 : 0.22) - hop.value * size * 0.13 },
      { rotate: dx.value * 19 + 'deg' },
    ],
  }));
  const tail = useAnimatedStyle(() => ({
    transform: [{ rotate: (nap ? 45 : pending ? 18 : 32) + Math.max(-1, Math.min(1, wag.value)) * 14 + 'deg' }],
  }));
  const face = useAnimatedStyle(() => ({
    transform: [
      { translateY: -hop.value * size * 0.025 },
      { rotate: (pending && !nap ? -9 : 0) - hop.value * 11 + wag.value * 4 + 'deg' },
      { scaleY: 1 + 0.08 * hop.value },
    ],
  }));
  const eye = useAnimatedStyle(() => ({ opacity: 1 - blink.value, transform: [{ scaleY: 1 - blink.value }] }));
  if (coat === 'off') return null;
  if (!visible) return <View style={{ width: Math.max(48, size * 1.25), height: Math.max(48, size * 0.98) }} />;
  const w = size * 1.45;
  const tone =
    coat === 'silver'
      ? { filter: [{ grayscale: 1 }] }
      : coat === 'mocha'
        ? { filter: [{ saturate: 0.52 }, { brightness: 0.81 }] }
        : {};
  return (
    <GestureDetector gesture={drag}>
      <Tap
        accessibilityLabel="Elus Oyen"
        accessibilityHint={canLift ? 'Tarik ke atas untuk membuka analisis' : undefined}
        accessibilityRole="button"
        feedback
        accessibilityActions={canLift ? [{ name: 'analysis', label: 'Buka analisis' }] : undefined}
        onAccessibilityAction={(e) => {
          if (e.nativeEvent.actionName === 'analysis') lift?.();
        }}
        onPress={() => stroke(false)}
        style={{ minWidth: 48, minHeight: 48, justifyContent: 'center', alignItems: 'center' }}
      >
        <Animated.View pointerEvents="none" style={[{ width: size * 1.25, height: size * 0.98 }, pull]}>
          <Animated.View style={[{ width: size, height: size * 0.98 }, face]}>
            {/* The pivot stays inside the cheek, even during a tug or a spring overshoot. */}
            <Animated.View
              style={[
                {
                  position: 'absolute',
                  overflow: 'hidden',
                  width: size * 0.44,
                  height: size * 0.92,
                  left: size * 0.49,
                  bottom: size * 0.24,
                  transformOrigin: 'bottom',
                },
                tail,
                Platform.OS !== 'ios' && tone,
              ]}
            >
              <Image
                accessible={false}
                source={art}
                style={{ width: w, height: w / 1.5, left: -size * 1.01, top: -size * 0.04 }}
              />
            </Animated.View>
            <Animated.View
              style={[{ width: size, height: size * 0.98, overflow: 'hidden' }, Platform.OS !== 'ios' && tone]}
            >
              <Image accessible={false} source={art} style={{ width: w, height: w / 1.5 }} />
              {[0.285, 0.72].map((x) => (
                <Animated.View
                  key={x}
                  style={[
                    {
                      position: 'absolute',
                      top: size * 0.43,
                      left: (x - 0.083) * size,
                      width: size * 0.166,
                      height: size * 0.195,
                      backgroundColor: '#EF8527',
                      borderRadius: size,
                    },
                    happy || nap ? { opacity: 1 } : eye,
                  ]}
                >
                  <View
                    style={{
                      marginTop: size * 0.07,
                      borderTopWidth: Math.max(1, size * 0.022),
                      borderColor: '#422210',
                      borderRadius: size,
                      height: size * 0.15,
                    }}
                  />
                </Animated.View>
              ))}
            </Animated.View>
          </Animated.View>
        </Animated.View>
      </Tap>
    </GestureDetector>
  );
}
