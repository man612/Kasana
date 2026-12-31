import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  memo,
  type ReactNode,
  type ComponentRef,
  type ComponentProps,
} from 'react';
import { AppState, Dimensions, Image, Keyboard, Platform, View } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  cancelAnimation,
  type SharedValue,
  useAnimatedStyle,
  useSharedValue,
  useReducedMotion,
  withTiming,
  withSequence,
  withSpring,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { storage } from './api';
import { PocketInk, wearsOriginal } from './ink';
import { Tap, motion } from './motion';
import {
  expression,
  type Attention,
  nextStop,
  original,
  readWardrobe,
  toggleFavorite,
  type Outfit,
  roamingSpace,
  type Look,
} from './oyen';
import { Details, Fur, TailTie, Ripples, Signal } from './oyen-art';
import { pocketPull } from './pocket-motion';

export const Companion = createContext({
  look: original,
  favorites: [] as Outfit[],
  favorite: () => {},
  update: (_patch: Partial<Look>) => {},
  ready: false,
  failed: false,
  retry: () => {},
});
// Nested pickers and planning sheets are outside the main screen's overlay state.
const Panels = createContext({
  front: undefined as string | undefined,
  register:
    (_id: string): (() => void) =>
    () => {},
});
// Only a focus token crosses into the companion, never the contents of an input.
const AttentionState = createContext<Attention>('none');
const FocusEvent = createContext((_id: string, _kind: Attention) => {});
export function useFieldAttention(secret = false) {
  const id = useId();
  const send = useContext(FocusEvent);
  useEffect(() => () => send(id, 'none'), [send, id]);
  return {
    onFocus: () => send(id, secret ? 'private' : 'field'),
    onBlur: () => send(id, 'none'),
  };
}
export function CompanionProvider({ children }: { children: ReactNode }) {
  const [field, setField] = useState<{ id: string; kind: Attention }>();
  const input = useCallback((id: string, kind: Attention) => {
    setField((current) => (kind === 'none' ? (current?.id === id ? undefined : current) : { id, kind }));
  }, []);
  const [panels, setPanels] = useState<string[]>([]);
  const register = useCallback((id: string) => {
    setPanels((ids) => [...ids, id]);
    return () => setPanels((ids) => ids.filter((key) => key !== id));
  }, []);
  const [look, change] = useState(original);
  const [favorites, setFavorites] = useState<Outfit[]>([]);
  const [ready, setReady] = useState(false);
  const [failed, fail] = useState(false);
  const [attempt, retryRead] = useState(0);
  const writes = useRef(Promise.resolve());
  const touched = useRef(false);
  useEffect(() => {
    let active = true;
    fail(false);
    void storage
      .read('lajur.oyen')
      .then((raw) => {
        if (!active) return;
        const wardrobe = readWardrobe(raw);
        change(wardrobe.look);
        setFavorites(wardrobe.favorites);
        setReady(true);
      })
      .catch(() => {
        if (active) fail(true);
      });
    return () => {
      active = false;
    };
  }, [attempt]);
  function retry() {
    if (ready) change((current) => ({ ...current }));
    else retryRead((count) => count + 1);
  }
  function favorite() {
    if (!ready) return;
    touched.current = true;
    setFavorites((album) => toggleFavorite(album, look));
  }
  function update(patch: Partial<Look>) {
    if (!ready) return;
    touched.current = true;
    change((current) => ({ ...current, ...patch }));
  }
  useEffect(() => {
    if (!touched.current) return;
    let active = true;
    // SecureStore can finish two writes out of order when trying on accessories quickly.
    writes.current = writes.current
      .then(() => storage.write('lajur.oyen', JSON.stringify({ ...look, favorites })))
      .then(() => {
        if (active) fail(false);
      })
      .catch(() => {
        if (active) fail(true);
      });
    return () => {
      active = false;
    };
  }, [look, favorites]);
  return (
    <Companion.Provider value={{ look, favorites, favorite, update, ready, failed, retry }}>
      <Panels.Provider value={{ front: panels.at(-1), register }}>
        <FocusEvent.Provider value={input}>
          <AttentionState.Provider value={field?.kind ?? 'none'}>{children}</AttentionState.Provider>
        </FocusEvent.Provider>
      </Panels.Provider>
    </Companion.Provider>
  );
}

const art = require('../assets/oyen.png');
function tint(color: Look['coat']) {
  if (Platform.OS === 'ios' || color === 'orange') return {};
  // RN Web passes filters to CSS verbatim, unlike Android's FilterPrimitive array.
  if (Platform.OS === 'web') return { filter: color === 'silver' ? 'grayscale(1)' : 'saturate(0.52) brightness(0.81)' };
  return color === 'silver' ? { filter: [{ grayscale: 1 }] } : { filter: [{ saturate: 0.52 }, { brightness: 0.81 }] };
}
const tailLengths = { short: 0.78, normal: 1, long: 1.12 };
function Drawing({
  look,
  size,
  tailStyle,
  children,
}: {
  look: Look;
  size: number;
  tailStyle: ComponentProps<typeof Animated.View>['style'];
  children?: ReactNode;
}) {
  const { coat } = look;
  const w = size * 1.45;
  return (
    <>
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
            transformOrigin: '50% 90%',
          },
          tailStyle,
        ]}
      >
        <View style={[{ width: size * 0.44, height: size * 0.92 }, tint(look.tail === 'match' ? coat : look.tail)]}>
          <Image
            accessible={false}
            source={art}
            style={{ width: w, height: w / 1.5, left: -size * 1.01, top: -size * 0.04 }}
          />
        </View>
        <TailTie kind={look.tie} size={size} />
      </Animated.View>
      <View style={{ width: size, height: size * 0.98, overflow: 'hidden' }}>
        <View style={[{ width: size, height: size * 0.98 }, tint(coat)]}>
          <Image accessible={false} source={art} style={{ width: w, height: w / 1.5 }} />
          <Fur size={size} kind={look.texture} />
        </View>
        <Details size={size} look={look} />
        {children}
      </View>
    </>
  );
}

// No panel registration, blinking, listeners or gesture recognizers in album portraits.
export const Portrait = memo(function Portrait({ outfit }: { outfit: Outfit }) {
  const size = 34;
  return (
    <View pointerEvents="none" style={{ width: size * 1.25, height: size, marginTop: size * 0.16 }}>
      <Drawing
        size={size}
        look={{ ...original, ...outfit }}
        tailStyle={{ transform: [{ rotate: '32deg' }, { scaleY: tailLengths[outfit.length] }] }}
      />
    </View>
  );
});

// The cocoa eyes in the source are baked into the portrait. Replace just the
// pupils inside their original bounds while tracking, below the existing lids.
function Glance({ x, size, gaze }: { x: number; size: number; gaze: SharedValue<number> }) {
  const motion = useAnimatedStyle(() => ({ opacity: Math.min(1, Math.abs(gaze.get()) * 6) }));
  const iris = useAnimatedStyle(() => ({ transform: [{ translateX: gaze.get() * size * 0.026 }] }));
  return (
    <Animated.View
      style={[
        {
          position: 'absolute',
          left: (x - 0.066) * size,
          top: size * 0.443,
          width: size * 0.132,
          height: size * 0.168,
          backgroundColor: '#642E17',
          overflow: 'hidden',
          borderRadius: size,
        },
        motion,
      ]}
    >
      <Animated.View
        style={[
          {
            position: 'absolute',
            left: size * 0.012,
            top: 0,
            borderRadius: size,
            width: size * 0.11,
            height: size * 0.15,
            backgroundColor: '#170D0B',
          },
          iris,
        ]}
      >
        <View
          style={{
            position: 'absolute',
            top: size * 0.01,
            left: size * 0.021,
            width: size * 0.046,
            height: size * 0.046,
            borderRadius: size,
            backgroundColor: '#FFFEF7',
          }}
        />
        <View
          style={{
            position: 'absolute',
            top: size * 0.086,
            left: size * 0.076,
            width: size * 0.018,
            height: size * 0.018,
            borderRadius: size,
            backgroundColor: '#FFFEF7',
          }}
        />
      </Animated.View>
    </Animated.View>
  );
}
// Both sides of a fold must disappear together under a sheet with its own companion.
export function useOyenLayer(panel: boolean) {
  const id = useId();
  const { front, register } = useContext(Panels);
  useLayoutEffect(() => {
    if (panel) return register(id);
  }, [id, panel, register]);
  return panel ? front === id : front === undefined;
}

export function Oyen({
  onTop,
  customize = false,
  tether,
  gaze,
  response,
  size = 42,
  panel = false,
  roam = false,
  peek = false,
  review = false,
  pending = false,
  joy = 0,
  nap = false,
  empty = false,
  lift,
}: {
  onTop?: boolean;
  customize?: boolean;
  tether?: SharedValue<number>;
  gaze?: SharedValue<number>;
  response?: ComponentProps<typeof Animated.View>['style'];
  size?: number;
  panel?: boolean;
  roam?: boolean;
  peek?: boolean;
  review?: boolean;
  pending?: boolean;
  joy?: number;
  nap?: boolean;
  empty?: boolean;
  lift?: () => void;
}) {
  const { look, ready } = useContext(Companion);
  const { coat, lively, hidden } = look;
  const ownLayer = useOyenLayer(panel && onTop === undefined);
  const visible = onTop ?? ownLayer;
  const reduced = useReducedMotion();
  const hop = useSharedValue(0),
    wag = useSharedValue(0),
    breath = useSharedValue(0),
    blink = useSharedValue(1);
  const [happy, react] = useState(false);
  const [active, setActive] = useState(AppState.currentState !== 'background');
  const awake = active && visible && ready && !hidden;
  const play = awake && !reduced;
  const [resting, rest] = useState(false);
  const field = useContext(AttentionState);
  const [typing, setTyping] = useState(() => Keyboard.isVisible?.() ?? false);
  const attention = field === 'none' && typing ? 'field' : field;
  const mood = expression({ privateMode: nap, pending, attention, review, empty, resting });
  const sleeping = mood === 'asleep';
  const waiting = pending || nap || attention !== 'none';
  const previous = useRef(joy);
  const priorLook = useRef(look);
  useEffect(() => {
    const last = priorLook.current;
    priorLook.current = look;
    if (!play || !lively || waiting || last === look || last.hidden || !last.lively) return;
    const changedTail = last.tie !== look.tie || last.length !== look.length || last.tail !== look.tail;
    wag.value = withSequence(
      withTiming(changedTail ? 1 : -0.6, { duration: motion.quick }),
      withSpring(0, motion.spring),
    );
  }, [look, play, lively, waiting, wag]);
  useEffect(() => {
    const sub = AppState.addEventListener('change', (s) => setActive(s === 'active'));
    return () => sub.remove();
  }, []);
  useEffect(() => {
    if (Platform.OS === 'web') return;
    const show = Keyboard.addListener('keyboardDidShow', () => setTyping(true));
    const hide = Keyboard.addListener('keyboardDidHide', () => setTyping(false));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);
  const [width, measure] = useState(0);
  const space = roamingSpace(width, size);
  const stop = useSharedValue(peek ? (review ? 0.92 : 0.05) : 0.93);
  const stride = useSharedValue(0);
  const held = useSharedValue(false);
  const lane = useRef<ComponentRef<typeof View>>(null);
  const ink = !customize && wearsOriginal(look);
  const wander = play && lively && !waiting && !happy;
  useEffect(() => {
    if (peek) {
      const target = review ? 0.92 : 0.05;
      stop.value = wander ? withTiming(target, { duration: 520, easing: motion.ease }) : target;
    }
    if (!wander) {
      if (!happy) wag.value = 0;
      return;
    }
    let timer: ReturnType<typeof setTimeout>;
    let cancelled = false;
    let turns = 0;
    function move() {
      if (cancelled || held.value) return;
      turns++;
      if (roam && turns % 4 === 0) {
        rest(true);
        return;
      }
      rest(false);
      wag.value = withSequence(withTiming(1, { duration: 420 }), withSpring(0, motion.spring));
      blink.value = withSequence(withTiming(0.06, { duration: 82 }), withTiming(1, { duration: 96 }));
      if (roam && space > 0) {
        stop.value = withTiming(nextStop(stop.value, Math.random()), { duration: 1100, easing: motion.ease });
        stride.value = 0;
        stride.value = withTiming(1, { duration: 1100, easing: motion.ease });
      }
    }
    function breathe() {
      if (cancelled || held.value) return;
      breath.set(withSequence(withTiming(1, { duration: 1450 }), withTiming(0, { duration: 2100 })));
    }
    if (gaze) breathe();
    function idle() {
      timer = setTimeout(
        () => {
          // Check at the start of a walk, without sending scroll frames to JS.
          if (lane.current)
            lane.current.measureInWindow((_x, y, _width, height) => {
              if (y + height > 0 && y < Dimensions.get('window').height) {
                move();
                if (gaze) breathe();
              }
            });
          else move();
          idle();
        },
        8500 + Math.random() * 8500,
      );
    }
    idle();
    return () => {
      cancelled = true;
      rest(false);
      clearTimeout(timer);
      breath.set(0);
      cancelAnimation(stop);
      stride.value = 0;
      blink.value = 1;
    };
  }, [wander, peek, review, roam, space, stop, held, stride, wag, blink, happy, breath, gaze]);
  const travel = useAnimatedStyle(() => ({
    transform: [
      { translateX: size * 0.25 + stop.value * space },
      { translateY: -Math.abs(Math.sin(stride.value * Math.PI * 3)) * size * 0.09 },
      { rotate: Math.sin(stride.value * Math.PI * 6) * 5 + 'deg' },
    ],
  }));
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
    if (play && lively) {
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
  }, [happy, play, lively, waiting, awake, wag, hop]);
  const dx = useSharedValue(0),
    dy = useSharedValue(0);
  const startX = useSharedValue(0),
    startY = useSharedValue(0);
  const canLift = !!lift;
  const attached = !!tether;
  const allowMotion = play && lively && !waiting;
  useEffect(() => {
    if (tether && (!allowMotion || !canLift)) tether.set(0);
  }, [tether, allowMotion, canLift]);
  const stroke = (up: boolean) => {
    if (up) lift?.();
    else if (!waiting) react(true);
  };
  const drag = Gesture.Pan()
    .enabled(awake && !peek && (canLift || (!attached && play)))
    .maxPointers(1)
    .minDistance(4)
    .onBegin(() => {
      held.value = true;
      cancelAnimation(dx);
      cancelAnimation(dy);
      startX.value = dx.value;
      startY.value = dy.value;
      cancelAnimation(stop);
      stride.value = 0;
    })
    .onUpdate((e) => {
      if (tether) {
        if (allowMotion) tether.value = pocketPull(e.translationX, e.translationY);
        return;
      }
      if (!play || waiting) return;
      dx.value = Math.max(-1, Math.min(1, startX.value + e.translationX / size));
      dy.value = Math.max(-1, Math.min(1, startY.value + e.translationY / size));
      wag.value = -dx.value * 1.3;
    })
    .onFinalize((e, ok) => {
      held.value = false;
      if (tether) {
        tether.value = allowMotion ? withSpring(0, { ...motion.spring, overshootClamping: true }) : 0;
        if (ok && canLift && pocketPull(e.translationX, e.translationY) === 1) scheduleOnRN(stroke, true);
        return;
      }
      dx.value = withSpring(0, motion.spring);
      dy.value = withSpring(0, motion.spring);
      wag.value = withSpring(0, { stiffness: 180, damping: 11 });
      if (ok) scheduleOnRN(stroke, canLift && e.translationY < -40 && Math.abs(e.translationX) < 60);
    });
  const pull = useAnimatedStyle(() =>
    attached
      ? { transform: [] }
      : {
          transform: [
            { translateX: dx.value * size * 0.24 },
            { translateY: dy.value * size * (canLift ? 0.36 : 0.16) - hop.value * size * 0.13 },
            { rotate: dx.value * 19 + 'deg' },
          ],
        },
  );
  const length = tailLengths[look.length];
  const tail = useAnimatedStyle(() => ({
    transform: [
      { rotate: (peek ? 49 : sleeping ? 45 : pending ? 18 : 32) + Math.max(-1, Math.min(1, wag.value)) * 14 + 'deg' },
      { scaleY: length },
    ],
  }));
  const tilt = ink ? 0 : { asleep: 5, waiting: -9, focused: 8, checking: -5, curious: -8, idle: 0 }[mood];
  const face = useAnimatedStyle(() =>
    ink
      ? {
          transformOrigin: 'bottom',
          transform: [{ scaleY: 1 + hop.get() * 0.08 + breath.get() * 0.023 }, { scaleX: 1 - hop.get() * 0.035 }],
        }
      : {
          transform: [
            {
              translateY:
                (mood === 'focused' ? size * 0.055 : 0) - hop.value * size * 0.025 - breath.get() * size * 0.032,
            },
            { rotate: (attached ? tilt * 0.5 : tilt) - hop.value * (attached ? 4 : 11) + wag.value * 4 + 'deg' },
            { scaleY: 1 + 0.08 * hop.value },
          ],
        },
  );
  const eye = useAnimatedStyle(() => ({ opacity: 1 - blink.value, transform: [{ scaleY: 1 - blink.value }] }));
  if (hidden || !ready) return null;

  const frame = { width: Math.max(48, size * (ink ? 1.4 : 1.25)), height: Math.max(48, size * 0.98) };
  const cat = !visible ? (
    <View style={frame} />
  ) : (
    <GestureDetector gesture={drag}>
      <Tap
        testID={'oyen-' + (happy && !waiting ? 'happy' : mood)}
        accessibilityLabel="Elus Oyen"
        accessibilityHint={canLift ? 'Tarik ke atas untuk membuka analisis' : undefined}
        accessibilityRole="button"
        feedback={!attached}
        anchored={ink && attached}
        accessibilityActions={canLift ? [{ name: 'analysis', label: 'Buka analisis' }] : undefined}
        onAccessibilityAction={(e) => {
          if (e.nativeEvent.actionName === 'analysis') lift?.();
        }}
        onPress={() => stroke(false)}
        style={{ minWidth: 48, minHeight: 48, justifyContent: 'center', alignItems: 'center' }}
      >
        <Animated.View
          pointerEvents="none"
          testID={ink && attached ? 'pocket-paws' : undefined}
          style={[{ width: ink ? Math.round(size * 1.4) : size * 1.25, height: size * 0.98 }, pull]}
        >
          {roam && size >= 64 && <Ripples size={size} />}
          <Animated.View style={response}>
            <Animated.View
              testID={attached ? 'pocket-head' : undefined}
              style={[
                { width: ink ? Math.round(size * 1.4) : size, height: size * 0.98, justifyContent: 'flex-end' },
                face,
              ]}
            >
              {ink ? (
                <PocketInk
                  size={size}
                  asleep={sleeping}
                  happy={happy && !waiting}
                  watching={review || pending || mood === 'focused' || empty}
                  gaze={gaze}
                  blink={blink}
                  tether={tether}
                  animate={play && lively}
                />
              ) : (
                <Drawing look={look} size={size} tailStyle={tail}>
                  {gaze && play && lively && !sleeping && !happy && (
                    <>
                      {look.left === 'cocoa' && <Glance x={0.282} size={size} gaze={gaze} />}
                      {look.right === 'cocoa' && <Glance x={0.723} size={size} gaze={gaze} />}
                    </>
                  )}
                  {[0.282, 0.723].map((x) => (
                    <Animated.View
                      key={x}
                      style={[
                        {
                          position: 'absolute',
                          top: size * 0.426,
                          left: (x - 0.083) * size,
                          width: size * 0.166,
                          height: size * 0.202,
                          backgroundColor: '#EF8527',
                          borderRadius: size,
                        },
                        tint(coat),
                        happy || sleeping ? { opacity: 1 } : eye,
                      ]}
                    >
                      <View
                        style={{
                          transform: [{ rotate: sleeping ? '180deg' : '0deg' }],
                          marginTop: size * (sleeping ? -0.025 : 0.07),
                          borderTopWidth: Math.max(1, size * 0.022),
                          borderColor: '#422210',
                          borderRadius: size,
                          height: size * 0.15,
                        }}
                      />
                    </Animated.View>
                  ))}
                </Drawing>
              )}
            </Animated.View>
          </Animated.View>
          {!ink && size >= 60 && !happy && <Signal size={size} mood={mood} />}
        </Animated.View>
      </Tap>
    </GestureDetector>
  );
  if (!roam && !peek) return cat;
  return (
    <View
      ref={lane}
      pointerEvents="box-none"
      onLayout={({ nativeEvent }) => measure(nativeEvent.layout.width)}
      style={{
        height: peek ? 60 : size * 1.6,
        paddingTop: peek ? (ink ? 0 : 12) : 0,
        justifyContent: peek ? 'flex-start' : 'center',
        overflow: 'hidden',
      }}
    >
      <Animated.View style={[frame, travel, { flexShrink: 0 }]}>{cat}</Animated.View>
    </View>
  );
}
