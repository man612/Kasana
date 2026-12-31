// The Dashboard slot, lift and independent selection come from BalancePocket.kt
// at 29a65798c. Use the same bundled WebP artwork in Expo.
import { ChevronUp, Landmark, Wallet } from 'lucide-react-native';
import { useContext, useEffect, useState, type ReactNode } from 'react';
import { Image, StyleSheet, View, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  type SharedValue,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
  FadeIn,
} from 'react-native-reanimated';
import Svg, { Defs, LinearGradient, Rect, Stop } from 'react-native-svg';
import { scheduleOnRN } from 'react-native-worklets';

import { deckSwipeIndex, pocketSlots, pocketRatio, pocketPose } from './deck';
import { Fold } from './fold';
import { issuerArt } from './issuer';
import { Cover } from './issuer-art';
import { type Account, money } from './ledger';
import { tick } from './motion';
import { SwipeContext } from './navigation';
import { colors, s, space, T, Tap, panelShape } from './ui';

export function useCardPress() {
  // On web, releasing inside a Pressable can also emit a click after a pan.
  const suppressUntil = useSharedValue(0);
  const tap = (action: () => void) => () => {
    if (Date.now() > suppressUntil.value) action();
  };
  return { tap, suppressUntil };
}

export function CardStock() {
  return (
    <Image
      pointerEvents="none"
      accessible={false}
      source={require('../assets/folio/cotton.png')}
      fadeDuration={0}
      resizeMode="stretch"
      style={{ ...StyleSheet.absoluteFill, width: '100%', height: '100%' }}
    />
  );
}

function PageDot({ active }: { active: boolean }) {
  const reduced = useReducedMotion();
  const shape = useAnimatedStyle(() => ({
    width: reduced ? (active ? 14 : 5) : withSpring(active ? 14 : 5, { duration: 260, dampingRatio: 1 }),
  }));
  return (
    <Animated.View style={[{ height: 5, borderRadius: 3, backgroundColor: active ? colors.ink : '#989898' }, shape]} />
  );
}

function PocketCard({
  lights,
  account,
  side,
  lift,
  drag,
  width,
  reduced,
  pair,
  single,
}: {
  lights: boolean;
  account: Account;
  side: number;
  lift: SharedValue<number>;
  drag: SharedValue<number>;
  width: number;
  reduced: boolean;
  pair: boolean;
  single: boolean;
}) {
  const position = useSharedValue(side);
  const art = issuerArt(account.name, account.accountCategory);
  const cardWidth = width * pocketRatio;
  const shade = art?.startsWith('paspor') ? '#0C2A48' : '#1D1C1C';
  const Icon = account.accountCategory === 'current-account' ? Landmark : Wallet;
  useEffect(() => {
    position.set(reduced ? side : withSpring(side, { duration: 400, dampingRatio: 1 }));
  }, [position, side, reduced]);
  const move = useAnimatedStyle(() => {
    const p = position.get();
    const swipe = reduced ? 0 : drag.get();
    const { x, y, angle, scale } = pocketPose(width, p, lift.get(), swipe, pair, single);
    return {
      transform: [
        { perspective: 1300 },
        { translateX: x },
        { translateY: y },
        { rotateY: (swipe / 16) * (1 - Math.abs(p)) + 'deg' },
        { rotateZ: angle + 'deg' },
        { scale },
      ],
    };
  });
  const glint = useAnimatedStyle(() => ({
    opacity: reduced ? 0 : Math.min(0.19, Math.abs(drag.get()) / 640 + lift.get() * 0.1),
  }));
  return (
    <Animated.View
      testID="folio-card"
      style={[
        {
          position: 'absolute',
          top: 0,
          width: cardWidth,
          aspectRatio: 1.586,
          borderRadius: 12,
          overflow: 'hidden',
          backgroundColor: art ? shade : '#ECECEA',
          boxShadow: '0 2px 1px #00000099, 0 6px 15px #00000075',
        },
        move,
      ]}
    >
      {art ? <Cover account={account} /> : <CardStock />}
      {!art && (
        <View style={{ padding: space.md }}>
          <Icon size={20} color="#2B3544" />
        </View>
      )}
      {lights && !side && (
        <Animated.View testID="pocket-light" style={[StyleSheet.absoluteFill, glint]}>
          <Svg width="100%" height="100%">
            <Defs>
              <LinearGradient id="reflection" x1="0" y1="0" x2="1" y2=".3">
                <Stop offset="0" stopColor="#EBF7FF" stopOpacity={0.86} />
                <Stop offset=".48" stopColor="#EBF7FF" stopOpacity={0} />
                <Stop offset="1" stopColor="#FFF" stopOpacity={0.24} />
              </LinearGradient>
            </Defs>
            <Rect width="100%" height="100%" fill="url(#reflection)" />
          </Svg>
        </Animated.View>
      )}
      <View
        style={[
          StyleSheet.absoluteFill,
          { borderRadius: 12, borderColor: '#FFFFFF30', borderTopColor: '#FFFFFF7A', borderWidth: 1 },
        ]}
      />
    </Animated.View>
  );
}

export function BalancePocket({
  lights,
  accounts,
  hidden,
  open,
  children,
  flush,
  companion,
  wideValue,
}: {
  lights: boolean;
  accounts: Account[];
  hidden: boolean;
  open: (id: string) => void;
  children: ReactNode;
  flush: boolean;
  wideValue: boolean;
  companion: { pending: boolean; empty: boolean; joy: number; lift?: () => void };
}) {
  const [selected, select] = useState<string>();
  const [raised, raise] = useState(false);
  const [measured, measure] = useState(0);
  const { width: screen, fontScale } = useWindowDimensions();
  const width = measured || Math.min(screen - (screen < 352 ? 24 : 40), 460);
  const deckWidth = Math.max(144, Math.min(190, Math.round(width * 0.44)));
  const reduced = useReducedMotion();
  const parent = useContext(SwipeContext);
  const lift = useSharedValue(0);
  const drag = useSharedValue(0);
  const { tap, suppressUntil } = useCardPress();
  const count = accounts.length;
  const index = Math.max(
    0,
    accounts.findIndex((a) => a.id === selected),
  );
  const front = accounts[index];
  const expanded = raised && !!front && !hidden;
  useEffect(() => {
    lift.value = reduced
      ? Number(expanded)
      : withSpring(Number(expanded), { duration: expanded ? 410 : 360, dampingRatio: 1, overshootClamping: true });
    if (hidden) raise(false);
  }, [expanded, lift, reduced, hidden]);
  // The sleeve obscures the lower part of a full, unscaled bank card.
  const gap = Math.max(84, Math.round(deckWidth * 0.56));
  const edge = Math.max(48, deckWidth * 0.245);
  // All slots share one layout, including when a longer name slides into view.
  const spaceForName = width - deckWidth - 48 - 10 - (screen < 352 ? 16 : 20);
  const stacked =
    fontScale > 1.12 ||
    accounts.some(
      (a) =>
        a.name.length * 6.6 * fontScale > spaceForName ||
        money(a.currentBalance).length * (screen < 352 ? 8 : 8.6) * fontScale > spaceForName,
    );
  const link = useAnimatedStyle(() => ({
    opacity: reduced ? 1 : 1 - Math.min(0.45, Math.abs(drag.get()) / 220),
    transform: [{ translateX: reduced ? 0 : drag.get() * 0.042 }],
  }));
  const sleeve = useAnimatedStyle(() => ({
    transform: [{ translateY: reduced ? 0 : lift.get() * 8 + Math.abs(drag.get()) * 0.026 }],
  }));
  const caret = useAnimatedStyle(() => ({ transform: [{ rotateZ: lift.get() * 180 + 'deg' }] }));
  function change(i: number) {
    if (!reduced) tick();
    if (accounts[i]) select(accounts[i].id);
  }
  const savedDrag = useSharedValue(0);
  const pan = Gesture.Pan()
    .enabled(count > 1)
    .maxPointers(1)
    .activeOffsetX([-9, 9])
    .failOffsetY([-14, 14])
    .onBegin(() => {
      suppressUntil.value = 0;
    })
    .onStart(() => {
      suppressUntil.value = Number.MAX_SAFE_INTEGER;
      savedDrag.set(drag.get());
      drag.set(savedDrag.get());
    })
    .onUpdate((e) => {
      drag.value = Math.min(112, Math.max(-112, savedDrag.get() + e.translationX));
    })
    .onFinalize((e, ok) => {
      if (suppressUntil.value) suppressUntil.value = Date.now() + 180;
      const next = ok ? deckSwipeIndex(index, count, e.translationX, e.velocityX) : null;
      if (next !== null) scheduleOnRN(change, next);
      drag.value = reduced
        ? 0
        : withSpring(0, {
            duration: 400,
            dampingRatio: 0.8,
            velocity: ok ? Math.max(-800, Math.min(e.velocityX, 800)) : 0,
            overshootClamping: true,
          });
    });
  if (parent) pan.blocksExternalGesture(parent);
  const slots = pocketSlots(index, count);
  return (
    <View
      testID="folio"
      onLayout={(e) => measure(e.nativeEvent.layout.width)}
      style={{
        alignSelf: 'center',
        width: '100%',
        maxWidth: flush ? 560 : 460,
        paddingHorizontal: 0,
        overflow: 'hidden',
        borderRadius: 28,
        ...(flush && { borderTopLeftRadius: 0, borderTopRightRadius: 0 }),
        backgroundColor: colors.raised,
      }}
    >
      <Fold {...companion} wideValue={wideValue} hidden={hidden} liftProgress={lift} drag={drag}>
        {children}
      </Fold>
      {!!front && !hidden && (
        <GestureDetector gesture={pan}>
          <Animated.View
            style={{
              alignItems: 'center',
              flexDirection: stacked ? 'column' : 'row-reverse',
              minHeight: gap,
              paddingRight: stacked ? 0 : 10,
              borderTopLeftRadius: panelShape.borderRadius,
              borderTopRightRadius: panelShape.borderRadius,
            }}
          >
            <View style={{ width: deckWidth, height: gap, overflow: 'hidden', flexDirection: 'row' }}>
              <View
                pointerEvents="none"
                aria-hidden
                importantForAccessibility="no-hide-descendants"
                style={{ ...StyleSheet.absoluteFill, alignItems: 'center' }}
              >
                {slots.map(({ index: i, side }) => (
                  <PocketCard
                    pair={count === 2}
                    single={count === 1}
                    lights={lights}
                    key={accounts[i].id}
                    account={accounts[i]}
                    side={side}
                    width={deckWidth}
                    reduced={reduced}
                    lift={lift}
                    drag={drag}
                  />
                ))}
              </View>
              <Animated.View
                pointerEvents="none"
                style={[
                  {
                    position: 'absolute',
                    left: 0,
                    bottom: -deckWidth * 0.047,
                    width: deckWidth,
                    height: deckWidth / 3,
                  },
                  sleeve,
                ]}
              >
                <Image
                  accessible={false}
                  source={require('../assets/ink/saku.webp')}
                  fadeDuration={0}
                  style={{ width: '100%', height: '100%' }}
                />
              </Animated.View>
              {count > 2 && (
                <Tap
                  accessibilityRole="button"
                  accessibilityLabel={'Tampilkan kartu ' + accounts[slots[0].index].name}
                  onPress={tap(() => change(slots[0].index))}
                  style={{ width: edge, height: '100%' }}
                />
              )}
              <Tap
                feedback
                accessibilityRole="button"
                accessibilityLabel={(expanded ? 'Simpan kartu ' : 'Angkat kartu ') + front.name}
                accessibilityHint="Tekan lama untuk membuka rekening di Akun"
                accessibilityState={{ expanded }}
                accessibilityValue={{ text: `Kartu ${index + 1} dari ${count}, ${money(front.currentBalance)}` }}
                onPress={tap(() => raise(!expanded))}
                onLongPress={tap(() => open(front.id))}
                style={{ flex: 1, height: '100%' }}
              />
              {count > 1 && (
                <Tap
                  accessibilityRole="button"
                  accessibilityLabel={'Tampilkan kartu ' + accounts[(index + 1) % count].name}
                  onPress={tap(() => change((index + 1) % count))}
                  style={{ width: edge, height: '100%' }}
                />
              )}
            </View>
            <Tap
              accessibilityRole="button"
              accessibilityLabel={expanded ? 'Tutup dompet' : 'Buka dompet'}
              accessibilityValue={{ text: `Kartu ${index + 1} dari ${count}` }}
              accessibilityState={{ expanded }}
              feedback
              onPress={tap(() => raise(!expanded))}
              style={{
                ...(stacked ? ({ position: 'absolute', right: 12, bottom: 20, zIndex: 2 } as const) : {}),
                minWidth: 48,
                minHeight: 56,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <View
                style={[
                  s.row,
                  {
                    backgroundColor: colors.paper,
                    borderRadius: 20,
                    gap: 3,
                    width: 40,
                    minHeight: 40,
                    flexDirection: 'column-reverse',
                    justifyContent: 'center',
                  },
                ]}
              >
                {count > 1 &&
                  (count <= 4 ? (
                    <View style={{ flexDirection: 'row', gap: 3 }}>
                      {accounts.map((a, i) => (
                        <PageDot key={a.id} active={index === i} />
                      ))}
                    </View>
                  ) : (
                    <T face="caption" tone={colors.ink}>
                      {index + 1}/{count}
                    </T>
                  ))}
                <Animated.View style={caret}>
                  <ChevronUp size={19} color={colors.ink} />
                </Animated.View>
              </View>
            </Tap>
            <Animated.View
              style={[
                stacked
                  ? {
                      width: '100%',
                      paddingHorizontal: space.lg,
                      paddingBottom: space.lg,
                      paddingRight: 70,
                    }
                  : { flex: 1, paddingLeft: screen < 352 ? 16 : 20 },
                link,
              ]}
            >
              <Tap
                feedback
                accessibilityRole="button"
                accessibilityLabel={'Buka rekening ' + front.name + ', ' + money(front.currentBalance)}
                onPress={tap(() => open(front.id))}
                style={{ minHeight: 56, justifyContent: 'center' }}
              >
                <Animated.View key={front.id} entering={reduced ? undefined : FadeIn.duration(150)} style={{ gap: 3 }}>
                  <View style={[s.spread, { gap: space.xs }]}>
                    <T face="tile" style={{ flexShrink: 1 }} tone={colors.muted}>
                      {front.name}
                    </T>
                  </View>
                  {(count > 1 || front.excludeFromStats) && (
                    <T face="section" style={{ fontSize: screen < 352 ? 15 : 17 }}>
                      {money(front.currentBalance)}
                    </T>
                  )}
                </Animated.View>
              </Tap>
            </Animated.View>
          </Animated.View>
        </GestureDetector>
      )}
    </View>
  );
}
