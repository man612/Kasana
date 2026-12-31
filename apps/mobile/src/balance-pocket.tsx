// The Dashboard slot, lift and independent selection come from BalancePocket.kt
// at 29a65798c. Use the same bundled WebP artwork in Expo.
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
import { scheduleOnRN } from 'react-native-worklets';

import { deckSwipeIndex, pocketSlots, pocketRatio, pocketPose } from './deck';
import { issuerArt } from './issuer';
import { Cover } from './issuer-art';
import { type Account, kinds, money } from './ledger';
import { tick } from './motion';
import { SwipeContext } from './navigation';
import { Accent, accents, colors, motion, s, space, T, Tap } from './ui';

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
        source={require('../assets/folio/folio_pocket.webp')}
        fadeDuration={0}
        resizeMode="stretch"
        style={{ width: '100%', height: '100%' }}
      />
    </View>
  );
});

function PocketCard({
  lights,
  multiple,
  account,
  side,
  lift,
  drag,
  width,
  reduced,
}: {
  lights: boolean;
  multiple: boolean;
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
    opacity: reduced ? 0.04 : Math.min(0.14, Math.abs(drag.value) / 1050 + lift.value * 0.08),
  }));
  const { fontScale } = useWindowDimensions();
  const vivid = accent === accents.vivid;
  const art = issuerArt(account.name, account.accountCategory);
  const pigment = '#101621';
  const label = money(account.currentBalance);
  const compact = width < 317;
  const maxWidth = width * pocketRatio * 0.62;
  const numberSize = Math.min(compact ? 17 : 20, Math.floor(maxWidth / (label.length * 0.61 * fontScale)));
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
          borderColor: side ? '#FFFFFF38' : '#FFFFFF85',
          overflow: 'hidden',
          backgroundColor: art ? '#0B213A' : side ? (vivid ? '#224D57' : '#4B4B53') : '#EEEEEE',
        },
        move,
      ]}
    >
      {art ? <Cover account={account} /> : !side ? <CardStock /> : null}
      {lights && !side && (
        <Animated.View testID="pocket-light" style={[StyleSheet.absoluteFill, { backgroundColor: '#ffffff' }, glint]} />
      )}
      {!side && art?.startsWith('paspor') && (
        <View style={{ position: 'absolute', top: '52%', width: '100%', alignItems: 'center', paddingTop: 5 }}>
          <T face="caption" tone="#D3E5F8" style={{ fontSize: 11 }}>
            Contoh kartu
          </T>
        </View>
      )}
      {!side && !art && (
        <View style={{ paddingLeft: compact ? 13 : 17, paddingTop: compact ? 13 : 16, width: '68%', gap: 5 }}>
          <View style={[s.row, { gap: 6 }]}>
            <Icon size={17} color={pigment} />
            <T face="button" numberOfLines={1} tone={pigment} style={{ flexShrink: 1, fontSize: compact ? 13 : 14 }}>
              {account.name}
            </T>
          </View>
          {multiple && numberSize >= 13 ? (
            <T
              face="section"
              numberOfLines={1}
              adjustsFontSizeToFit
              tone={pigment}
              style={{ fontSize: numberSize, fontFamily: 'JakartaBold', letterSpacing: -0.45 }}
            >
              {label}
            </T>
          ) : (
            <T face="caption" numberOfLines={1} tone={'#293344'}>
              {kinds[account.accountCategory as keyof typeof kinds] ?? 'Rekening'}
            </T>
          )}
        </View>
      )}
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
  const displayed = front && !hidden ? issuerArt(front.name, front.accountCategory) : undefined;
  const paspor = displayed?.startsWith('paspor');
  const expanded = raised && !!front && !hidden;
  useEffect(() => {
    lift.value = reduced
      ? Number(expanded)
      : withSpring(Number(expanded), { ...motion.spring, overshootClamping: true });
    if (hidden) raise(false);
  }, [expanded, lift, reduced, hidden]);
  const gap = useAnimatedStyle(() => ({
    height: paspor
      ? Math.max(48, width * 0.3 - 34) + lift.value * (38 + 14 * Math.max(0, fontScale - 1))
      : Math.max(width * (displayed ? 0.287 : 0.318), displayed ? 76 : 68 + 24 * fontScale) +
        lift.value * width * (displayed ? 0.069 : 0.13),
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
      {!!front && !hidden && (
        <GestureDetector gesture={pan}>
          <Animated.View style={[{ alignItems: 'center', flexDirection: 'row' }, gap]}>
            <View
              pointerEvents="none"
              aria-hidden
              importantForAccessibility="no-hide-descendants"
              style={{ ...StyleSheet.absoluteFill, alignItems: 'center' }}
            >
              {slots.map(({ index: i, side }) => (
                <PocketCard
                  multiple={count > 1}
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
                style={{ width: '18%', height: '100%' }}
              />
            )}
          </Animated.View>
        </GestureDetector>
      )}
      <View
        style={{
          paddingHorizontal: space.xl,
          paddingTop: expanded || displayed ? 45 : 21,
          paddingBottom: width < 320 ? 20 : 24,
        }}
      >
        <Sleeve />
        {(expanded || displayed) && (
          <Tap
            feedback
            accessibilityRole="button"
            accessibilityLabel={'Buka rekening ' + front.name + ', ' + money(front.currentBalance)}
            onPress={() => open(front.id)}
            style={[s.row, { minHeight: 48, borderBottomWidth: 1, borderColor: colors.border, flexWrap: 'wrap' }]}
          >
            <View style={[s.grow, { minWidth: 75 }]}>
              <T face="caption" tone={colors.muted} numberOfLines={2}>
                {front.name}
              </T>
            </View>
            <T face="button">{money(front.currentBalance)}</T>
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
              bottom: 16,
              right: 11,
              width: 48,
              height: 48,
              justifyContent: 'center',
              alignItems: 'center',
            }}
          >
            {expanded ? <ChevronDown size={18} color={colors.paper} /> : <ChevronUp size={18} color={colors.paper} />}
            {count > 1 && (
              <T face="caption" tone={colors.muted} style={{ fontSize: 11 }}>
                {index + 1}/{count}
              </T>
            )}
          </Tap>
        )}
      </View>
    </View>
  );
}
