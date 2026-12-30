// The Dashboard slot, lift and independent selection come from BalancePocket.kt
// at 29a65798c. Card art and the stitched sleeve are drawn locally for Expo.
import { ArrowUpRight, ChevronDown, ChevronUp, Landmark, Wallet } from 'lucide-react-native';
import { memo, useContext, useEffect, useState, type ReactNode } from 'react';
import { Image, StyleSheet, View, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  type SharedValue,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
} from 'react-native-reanimated';
import Svg, { RadialGradient, Defs, Stop, Rect } from 'react-native-svg';
import { scheduleOnRN } from 'react-native-worklets';

import { deckSwipeIndex, pocketSlots, pocketRatio, pocketPose } from './deck';
import { type Account, kinds, money } from './ledger';
import { tick } from './motion';
import { SwipeContext } from './navigation';
import { Accent, colors, motion, s, space, T, Tap } from './ui';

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

const Sleeve = memo(function Sleeve() {
  return (
    <View pointerEvents="none" style={[StyleSheet.absoluteFill, { overflow: 'hidden', borderRadius: 26 }]}>
      <Image
        source={require('../assets/folio/leather.png')}
        fadeDuration={0}
        resizeMode="stretch"
        style={{ width: '100%', height: '100%' }}
      />
    </View>
  );
});

function PocketCard({
  lights,
  account,
  side,
  lift,
  drag,
  width,
  reduced,
}: {
  lights: boolean;
  account: Account;
  side: number;
  lift: SharedValue<number>;
  drag: SharedValue<number>;
  width: number;
  reduced: boolean;
}) {
  const accent = useContext(Accent);
  const position = useSharedValue(side);
  useEffect(() => {
    position.value = reduced ? side : withSpring(side, motion.spring);
  }, [position, side, reduced]);
  const move = useAnimatedStyle(() => {
    const { x, y, angle, scale } = pocketPose(width, position.value, lift.value, reduced ? 0 : drag.value);
    return { transform: [{ translateX: x }, { translateY: y }, { rotateZ: angle + 'deg' }, { scale }] };
  });
  const glint = useAnimatedStyle(() => ({
    opacity: reduced ? 0 : Math.min(0.22, Math.abs(drag.value) / 380 + lift.value * (1 - lift.value) * 0.65),
    transform: [{ translateX: drag.value * 1.65 + lift.value * width * 0.42 }, { rotate: '22deg' }],
  }));
  const Icon = account.accountCategory === 'current-account' ? Landmark : Wallet;
  return (
    <Animated.View
      testID="folio-card"
      style={[
        {
          position: 'absolute',
          top: 0,
          width: width * pocketRatio,
          boxShadow: '0 3px 12px #00000055',
          aspectRatio: 1.586,
          borderRadius: 18,
          borderWidth: 1,
          borderColor: side ? '#FFFFFF30' : '#FFFFFF',
          overflow: 'hidden',
          backgroundColor: side ? (side < 0 ? accent.edge : '#515151') : '#EEEEEE',
        },
        move,
      ]}
    >
      {!side && <CardStock />}
      {lights && (
        <Animated.View
          style={[
            { position: 'absolute', height: 300, width: 48, top: -55, left: '28%', backgroundColor: '#FFFFFF' },
            glint,
          ]}
        />
      )}
      <View style={{ padding: width < 320 ? space.md : space.lg, gap: space.xs, width: '74%' }}>
        <View style={[s.row, { gap: space.sm }]}>
          {!side && <Icon size={18} color={colors.ink} />}
          {!side && (
            <T face="button" numberOfLines={1} style={s.grow} tone={colors.ink}>
              {account.name}
            </T>
          )}
        </View>
        {!side && (
          <T numberOfLines={1} face="caption" tone={colors.ink}>
            {kinds[account.accountCategory as keyof typeof kinds] ?? 'Rekening'}
          </T>
        )}
      </View>
    </Animated.View>
  );
}

export function BalancePocket({
  lights,
  accounts,
  hidden,
  open,
  children,
}: {
  lights: boolean;
  accounts: Account[];
  hidden: boolean;
  open: (id: string) => void;
  children: ReactNode;
}) {
  const accent = useContext(Accent);
  const [selected, select] = useState<string>();
  const [raised, raise] = useState(false);
  const [measured, measure] = useState(0);
  const { width: screen, fontScale } = useWindowDimensions();
  const width = measured || Math.min(screen - 40, 460);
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
      : withSpring(Number(expanded), { ...motion.spring, overshootClamping: true });
    if (hidden) raise(false);
  }, [expanded, lift, reduced, hidden]);
  const gap = useAnimatedStyle(() => ({
    height: Math.max(width * 0.272, 67 + 20 * fontScale) + lift.value * width * 0.13,
  }));
  function change(i: number) {
    if (!reduced) tick();
    if (accounts[i]) select(accounts[i].id);
  }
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
      drag.value = 0;
    })
    .onUpdate((e) => {
      drag.value = Math.min(112, Math.max(-112, e.translationX));
    })
    .onFinalize((e, ok) => {
      if (suppressUntil.value) suppressUntil.value = Date.now() + 180;
      const next = ok ? deckSwipeIndex(index, count, drag.value, e.velocityX) : null;
      if (next !== null) scheduleOnRN(change, next);
      drag.value = reduced ? 0 : withSpring(0, motion.spring);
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
        maxWidth: 460,
        overflow: 'hidden',
        borderTopLeftRadius: !front || hidden ? 26 : 0,
        borderTopRightRadius: !front || hidden ? 26 : 0,
        borderBottomLeftRadius: 26,
        borderBottomRightRadius: 26,
      }}
    >
      {!!front && !hidden && lights && (
        <View
          pointerEvents="none"
          testID="pocket-light"
          style={{ position: 'absolute', top: 0, left: 0, right: 0, height: 138 }}
        >
          <Svg width="100%" height="100%">
            <Defs>
              <RadialGradient id="pocketLight" cx="50%" cy="50%" rx="50%" ry="50%">
                <Stop offset="0%" stopColor={accent.light} stopOpacity={0.43} />
                <Stop offset="68%" stopColor={accent.light} stopOpacity={0.16} />
                <Stop offset="100%" stopColor={accent.light} stopOpacity={0} />
              </RadialGradient>
            </Defs>
            <Rect width="100%" height="100%" fill="url(#pocketLight)" />
          </Svg>
        </View>
      )}
      {!!front && !hidden && (
        <GestureDetector gesture={pan}>
          <Animated.View style={[{ alignItems: 'center', flexDirection: 'row' }, gap]}>
            <View
              pointerEvents="none"
              aria-hidden
              importantForAccessibility="no-hide-descendants"
              style={{ ...StyleSheet.absoluteFill, alignItems: 'center' }}
            >
              <View
                style={{
                  position: 'absolute',
                  left: 0,
                  right: 0,
                  bottom: -65,
                  height: 80,
                  backgroundColor: '#353535',
                  borderTopLeftRadius: 28,
                  borderTopRightRadius: 28,
                }}
              />
              {slots.map(({ index: i, side }) => (
                <PocketCard
                  lights={lights}
                  key={accounts[i].id}
                  account={accounts[i]}
                  side={side}
                  width={width}
                  reduced={reduced}
                  lift={lift}
                  drag={drag}
                />
              ))}
            </View>
            {count > 2 && (
              <Tap
                accessibilityRole="button"
                accessibilityLabel={'Tampilkan kartu ' + accounts[slots[0].index].name}
                onPress={tap(() => change(slots[0].index))}
                style={{ width: '18%', height: '100%' }}
              />
            )}
            <Tap
              feedback
              accessibilityRole="button"
              accessibilityLabel={(expanded ? 'Simpan kartu ' : 'Angkat kartu ') + front.name}
              accessibilityHint="Tekan lama untuk membuka rekening di Akun"
              accessibilityState={{ expanded }}
              accessibilityValue={{ text: `Kartu ${index + 1} dari ${count}` }}
              onPress={tap(() => raise(!expanded))}
              onLongPress={tap(() => open(front.id))}
              style={{ flex: 1, height: '100%' }}
            />
            {count > 1 && (
              <Tap
                accessibilityRole="button"
                accessibilityLabel={'Tampilkan kartu ' + accounts[(index + 1) % count].name}
                onPress={tap(() => change((index + 1) % count))}
                style={{ width: '18%', height: '100%' }}
              />
            )}
          </Animated.View>
        </GestureDetector>
      )}
      <View
        style={{
          paddingHorizontal: space.xl,
          paddingTop: expanded ? 46 : 26,
          paddingBottom: width < 320 ? space.sm : space.lg,
        }}
      >
        <Sleeve />
        {expanded && (
          <Tap
            feedback
            accessibilityRole="button"
            accessibilityLabel={'Buka rekening ' + front.name + ', ' + money(front.currentBalance)}
            onPress={() => open(front.id)}
            style={[s.spread, { minHeight: 48, borderBottomWidth: 1, borderColor: colors.border }]}
          >
            <View style={s.grow}>
              <T face="caption" tone={colors.muted} numberOfLines={1}>
                Saldo rekening
              </T>
              <T face="button">{money(front.currentBalance)}</T>
            </View>
            <ArrowUpRight color={colors.paper} size={18} />
          </Tap>
        )}
        {children}
        {front && !hidden && (
          <Tap
            accessibilityRole="button"
            accessibilityLabel={expanded ? 'Tutup dompet' : 'Buka dompet'}
            onPress={() => raise(!expanded)}
            style={{
              position: 'absolute',
              top: 0,
              right: 9,
              width: 48,
              height: 48,
              paddingTop: 12,
              alignItems: 'center',
            }}
          >
            {expanded ? <ChevronDown size={18} color={colors.paper} /> : <ChevronUp size={18} color={colors.paper} />}
          </Tap>
        )}
      </View>
    </View>
  );
}
