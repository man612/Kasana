import { BlurView } from 'expo-blur';
import { ChartColumnIncreasing, LayoutGrid, NotebookText, Plus, Wallet } from 'lucide-react-native';
import {
  type ComponentRef,
  type RefObject,
  type ReactNode,
  useRef,
  useContext,
  useState,
  useEffect,
  createContext,
} from 'react';
import { Platform, StyleSheet, View, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  useAnimatedStyle,
  useDerivedValue,
  useReducedMotion,
  useSharedValue,
  withSpring,
  withTiming,
  type SharedValue,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { dockFocus } from './kinetik';
import { tick } from './motion';
import { rail, scrub, slot, swipe, swipePreview } from './rail';
import { Accent, accents, dashboardBlue, glass as material, TabSurface, T, Tap, colors, motion, s, space } from './ui';

export const tabs = {
  home: { title: 'Dasbor', icon: LayoutGrid },
  accounts: { title: 'Akun', icon: Wallet },
  journal: { title: 'Jurnal', icon: NotebookText },
  analysis: { title: 'Analisis', icon: ChartColumnIncreasing },
};
export type Tab = keyof typeof tabs;
const order = Object.keys(tabs) as Tab[];
const travel = { damping: 22, stiffness: 156 };
const renderEffect = Platform.OS === 'android' && Number(Platform.Version) >= 31;
export const SwipeContext = createContext<ReturnType<typeof Gesture.Pan> | null>(null);

export function Workspace({
  tab,
  select,
  children,
  enabled,
}: {
  tab: Tab;
  select: (key: Tab) => void;
  children: ReactNode;
  enabled: boolean;
}) {
  const { width } = useWindowDimensions();
  const reduced = useReducedMotion();
  const x = useSharedValue(0);
  const page = order.indexOf(tab);
  const previous = useRef(page);
  const go = (index: number) => select(order[index]);
  useEffect(() => {
    if (page === previous.current) return;
    x.value = reduced ? 0 : Math.sign(page - previous.current) * space.lg;
    previous.current = page;
    x.value = withTiming(0, { duration: motion.duration, easing: motion.ease });
  }, [page, reduced, x]);
  const pan = Gesture.Pan()
    .enabled(enabled)
    .maxPointers(1)
    .activeOffsetX([-12, 12])
    .failOffsetY([-10, 10])
    .hitSlop({ left: -62, right: -24 })
    .onUpdate((e) => {
      if (!reduced) x.value = swipePreview(width, e.absoluteX - e.translationX, e.translationX, e.translationY, page);
    })
    .onEnd((e, ok) => {
      const dest = swipe(width, e.absoluteX - e.translationX, e.translationX, e.translationY, page);
      if (ok && dest !== page) scheduleOnRN(go, dest);
    })
    .onFinalize(() => {
      x.value = withSpring(0, motion.spring);
    });
  const slide = useAnimatedStyle(() => ({ transform: [{ translateX: x.value }] }));
  return (
    <SwipeContext.Provider value={pan}>
      <GestureDetector gesture={pan}>
        <Animated.View style={[s.grow, slide]}>{children}</Animated.View>
      </GestureDetector>
    </SwipeContext.Provider>
  );
}

function Slot({
  index,
  width,
  pos,
  drag,
  selected,
  previous,
  choose,
}: {
  index: number;
  width: number;
  pos: SharedValue<number>;
  drag: SharedValue<number>;
  selected: boolean;
  previous: boolean;
  choose: () => void;
}) {
  const { fontScale } = useWindowDimensions();
  const compact = width < 273;
  const { title, icon: Icon } = tabs[order[index]];
  const reduced = useReducedMotion();
  const [word, measure] = useState({ width: 0, height: 0 });
  const caption = fontScale <= 1.2 && (selected || (previous && !reduced));
  const layout = useDerivedValue(() => slot(width, pos.value, index, caption ? word.width : 0, compact));
  const size = useAnimatedStyle(() => ({ width: layout.value.size }));
  const glyph = useAnimatedStyle(() => {
    const { phase, open } = layout.value;
    const bend = reduced ? 0 : Math.sin(Math.PI * phase);
    const focus = reduced || drag.value < 0 ? undefined : dockFocus(drag.value, index, compact);
    return {
      transform: [
        { translateX: (compact ? 0 : (-open * (word.width + 5)) / 2) + (focus?.push ?? 0) },
        { translateY: (compact ? (-open * word.height) / 2 : 0) - bend * 2 + (focus?.lift ?? 0) },
        { rotate: (pos.value - index) * bend * 12 + 'deg' },
        { scaleX: (focus?.scale ?? 1) + 0.085 * bend },
        { scaleY: (focus?.scale ?? 1) - 0.115 * bend },
      ],
    };
  });
  const label = useAnimatedStyle(() => {
    const { alpha, open } = layout.value;
    return {
      opacity: alpha,
      transform: [
        { translateX: compact ? 0 : 17 + word.width / 2 - (open * (word.width + 5)) / 2 },
        { translateY: (compact ? 12 + (word.height * (1 - open)) / 2 : 0) + (1 - alpha) * 3 },
        { scaleX: 0.78 + 0.22 * alpha },
        { scaleY: 0.84 + 0.16 * alpha },
      ],
    };
  });
  return (
    <Animated.View style={[size, { height: '100%' }]}>
      <Tap
        style={nav.slot}
        accessibilityRole="tab"
        aria-selected={selected}
        accessibilityLabel={title}
        onPress={choose}
      >
        <Animated.View style={glyph}>
          <Icon color={selected ? colors.ink : colors.muted} size={24} strokeWidth={1.65} />
        </Animated.View>
        {caption && (
          <Animated.View pointerEvents="none" style={[nav.caption, { width }, label]}>
            <T
              accessible={false}
              onLayout={({ nativeEvent }) => measure(nativeEvent.layout)}
              numberOfLines={1}
              face="button"
              tone={selected ? colors.ink : colors.paper}
              style={{ fontSize: compact ? 11 : 12 }}
            >
              {title}
            </T>
          </Animated.View>
        )}
      </Tap>
    </Animated.View>
  );
}
export function Dock({
  lights,
  target,
  tab,
  select,
  add,
  label,
  disabled,
  top,
  water,
  current,
}: {
  lights: boolean;
  target: RefObject<ComponentRef<typeof View> | null>;
  tab: Tab;
  select: (tab: Tab) => void;
  add: () => void;
  label: string;
  disabled: boolean;
  top: (animated: boolean) => void;
  water: boolean;
  current: SharedValue<number>;
}) {
  const [width, measure] = useState(0);
  const accent = useContext(Accent);
  const selected = order.indexOf(tab);
  const reduced = useReducedMotion();
  const { cell, extra } = rail(width);
  const drag = useSharedValue(-1);
  const pulse = useSharedValue(0);
  const last = useRef(-Infinity);
  const [transition, setTransition] = useState({ from: selected, to: selected });
  if (transition.to !== selected) setTransition({ from: transition.to, to: selected });
  useEffect(() => {
    last.current = -Infinity;
  }, [selected]);
  const { fontScale } = useWindowDimensions();
  const compact = width < 273 || fontScale > 1.2;
  const dest = useDerivedValue(() => (drag.value < 0 ? selected : drag.value));
  const pos = useDerivedValue(() => (drag.value >= 0 || reduced ? dest.value : withSpring(dest.value, travel)));
  const fluid = useDerivedValue(() =>
    water && !reduced ? withSpring(dest.value, { damping: 19, stiffness: 117 }) : pos.value,
  );
  const choose = (i: number, scrubbing = false) => {
    const now = performance.now();
    if (!reduced) tick();
    if (!scrubbing && i === selected) {
      if (now - last.current <= 300) {
        last.current = -Infinity;
        top(!reduced);
      } else last.current = now;
      return;
    }
    last.current = -Infinity;
    if (selected !== i) select(order[i]);
  };
  const pan = Gesture.Pan()
    .maxPointers(1)
    .activeOffsetX([-6, 6])
    .failOffsetY([-12, 12])
    .onBegin(() => {
      if (!reduced) pulse.value = withSpring(1, motion.spring);
    })
    .onUpdate((e) => {
      drag.value = scrub(width, e.x);
    })
    .onEnd((e, ok) => {
      if (ok && width > 0 && Number.isFinite(e.x)) scheduleOnRN(choose, Math.round(scrub(width, e.x)), true);
    })
    .onFinalize(() => {
      drag.value = -1;
      pulse.value = withSpring(0, motion.spring);
    });
  const active = useAnimatedStyle(() => {
    const x = Math.max(0, Math.min(3, pos.value)),
      delta = water ? (x - fluid.value) * 0.5 : x - Math.round(x);
    const bend = reduced ? 0 : Math.sin(Math.abs(delta) * Math.PI);
    return {
      transform: [
        { translateX: x * cell },
        { scaleX: 1 + 0.115 * bend + 0.024 * pulse.value },
        { scaleY: 1 - 0.085 * bend + 0.036 * pulse.value },
        { rotate: delta * bend * (water ? 4 : 1.6) + 'deg' },
      ],
    };
  });
  const gleam = useAnimatedStyle(() => {
    const speed = Math.min(1, Math.abs(pos.value - dest.value));
    return {
      opacity: speed,
      transform: [{ scaleX: 1 + speed * 1.8 }],
      ...(renderEffect ? { filter: [{ blur: speed * 3 }] } : {}),
    };
  });
  const spin = useAnimatedStyle(() => ({
    transform: [{ rotate: (reduced ? 0 : current.value * 360 + fluid.value * 90) + 'deg' }],
  }));
  const glass = () =>
    !reduced && (
      <BlurView
        pointerEvents="none"
        blurTarget={target}
        blurMethod="dimezisBlurViewSdk31Plus"
        intensity={48}
        tint="dark"
        style={StyleSheet.absoluteFill}
      />
    );
  // Keep Kotlin's 5 dp hit layout and expand only the paint towards the track.
  const bleed = 5 - material.inset;
  return (
    <View style={nav.frame}>
      <View
        pointerEvents="none"
        style={{ position: 'absolute', left: 0, right: 0, top: 0, bottom: -8, backgroundColor: colors.bg }}
      />
      <View style={s.grow}>
        <View pointerEvents="none" style={[StyleSheet.absoluteFill, nav.blur]}>
          {glass()}
        </View>
        <TabSurface />
        <View style={{ padding: 5 }}>
          <GestureDetector gesture={pan}>
            <View
              collapsable={false}
              style={[s.row, { gap: 0, height: compact ? 52 : 50 }]}
              onLayout={(e) => measure(e.nativeEvent.layout.width)}
            >
              {!!width && (
                <Animated.View
                  pointerEvents="none"
                  testID="dock-pill"
                  style={[
                    nav.pill,
                    { left: -bleed, top: -bleed, bottom: -bleed, width: cell + extra + 2 * bleed },
                    active,
                  ]}
                >
                  <TabSurface selected />
                  {lights && <Animated.View style={[nav.highlight, gleam]} />}
                </Animated.View>
              )}
              {order.map((key, i) => (
                <Slot
                  key={key}
                  index={i}
                  width={width}
                  pos={pos}
                  drag={drag}
                  selected={tab === key}
                  previous={transition.from === i}
                  choose={() => choose(i)}
                />
              ))}
            </View>
          </GestureDetector>
        </View>
      </View>
      <View style={[nav.lens, { width: 60, height: 60 }]}>
        {glass()}
        <Tap
          feedback
          disabled={disabled}
          accessibilityRole="button"
          accessibilityLabel={label}
          onPress={add}
          style={[
            s.touch,
            s.grow,
            {
              backgroundColor: accent === accents.vivid ? dashboardBlue : accent.action,
              borderRadius: 30,
              boxShadow: material.rim,
            },
            { opacity: disabled ? 0.45 : 1 },
          ]}
        >
          {water && !reduced && <Animated.View style={[nav.bubble, spin]} />}
          <Plus color={accent === accents.vivid ? colors.paper : accent.glyph} size={29} strokeWidth={1.9} />
        </Tap>
      </View>
    </View>
  );
}
const nav = StyleSheet.create({
  frame: {
    ...s.row,
    gap: 8,
    position: 'absolute',
    bottom: 8,
    width: '100%',
    maxWidth: 490,
    alignSelf: 'center',
    paddingHorizontal: 12,
  },
  blur: { overflow: 'hidden', borderRadius: 32, backgroundColor: colors.panel },
  lens: {
    overflow: 'hidden',
    borderRadius: 36,
    boxShadow: '0 5px 12px #0004',
    backgroundColor: '#17171777',
  },
  slot: { alignItems: 'center', justifyContent: 'center', height: '100%', overflow: 'hidden' },
  caption: { position: 'absolute', alignItems: 'center' },
  pill: {
    position: 'absolute',
    alignItems: 'center',
  },
  highlight: { height: 1, width: 26, borderRadius: 2, backgroundColor: '#FFFFFF44' },
  bubble: {
    position: 'absolute',
    width: 56,
    height: 56,
    borderRadius: 30,
    borderWidth: 2,
    borderColor: 'transparent',
    borderTopColor: colors.accent,
    borderRightColor: '#FFFFFF42',
  },
});
