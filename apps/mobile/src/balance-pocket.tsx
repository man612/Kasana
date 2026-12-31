// The Dashboard slot, lift and independent selection come from BalancePocket.kt
// at 29a65798c. Use the same bundled WebP artwork in Expo.
import { ArrowUpRight, ChevronUp, Landmark, Wallet } from 'lucide-react-native';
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
import Svg, { Defs, LinearGradient, Rect, Stop } from 'react-native-svg';
import { scheduleOnRN } from 'react-native-worklets';

import { deckSwipeIndex, pocketSlots, pocketRatio, pocketPose } from './deck';
import { issuerArt } from './issuer';
import { Cover } from './issuer-art';
import { type Account, kinds, money } from './ledger';
import { tick } from './motion';
import { SwipeContext } from './navigation';
import { colors, s, space, T, Tap } from './ui';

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
    <View pointerEvents="none" style={StyleSheet.absoluteFill}>
      <Image
        accessible={false}
        source={require('../assets/folio/indigo.webp')}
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
  const { fontScale } = useWindowDimensions();
  const label = money(account.currentBalance);
  const compact = width < 317;
  const cardWidth = width * pocketRatio;
  const amountSize = Math.min(compact ? 16 : 19, Math.floor((cardWidth - 72) / (label.length * 0.62 * fontScale)));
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
    opacity: reduced ? 0 : Math.min(0.34, Math.abs(drag.get()) / 450 + lift.get() * 0.14),
  }));
  const detail = useAnimatedStyle(() => ({
    opacity: Math.max(0, 1 - 2 * Math.abs(position.get())),
    transform: [{ translateY: lift.get() * cardWidth * 0.052 }],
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
          borderRadius: 16,
          overflow: 'hidden',
          backgroundColor: art ? shade : '#ECECEA',
          boxShadow: '0 2px 1px #00000099, 0 6px 15px #00000075',
        },
        move,
      ]}
    >
      {art ? <Cover account={account} /> : <CardStock />}
      {art && (
        <Svg style={StyleSheet.absoluteFill} width="100%" height="100%">
          <Defs>
            <LinearGradient id={'print' + art} x1="0" y1="0" x2="0" y2="1">
              <Stop offset={art.startsWith('paspor') ? '.32' : '.3'} stopColor={shade} stopOpacity={0} />
              <Stop
                offset={art.startsWith('paspor') ? '.50' : '.54'}
                stopColor={shade}
                stopOpacity={art.startsWith('paspor') ? 1 : 0.94}
              />
              <Stop offset="1" stopColor={shade} />
            </LinearGradient>
          </Defs>
          <Rect width="100%" height="100%" fill={'url(#print' + art + ')'} />
        </Svg>
      )}
      {!art && (
        <View style={[s.row, { padding: 16 }]}>
          <Icon size={20} color="#2B3544" />
          <T face="caption" tone="#2B3544">
            {kinds[account.accountCategory as keyof typeof kinds] ?? 'Rekening'}
          </T>
        </View>
      )}
      <Animated.View
        style={[{ position: 'absolute', top: art ? '50%' : '39%', left: compact ? 13 : 17, right: 52, gap: 0 }, detail]}
      >
        <T
          numberOfLines={1}
          face="caption"
          tone={art ? '#E2E8F1' : '#233248'}
          style={{
            fontSize: single ? 15 : 13,
            lineHeight: single ? 22 : 18,
            fontFamily: single ? 'JakartaDemi' : 'Jakarta',
          }}
        >
          {account.name}
        </T>
        {(!single || account.excludeFromStats) && fontScale <= 1.15 && amountSize >= 12 && (
          <T
            face="section"
            numberOfLines={1}
            adjustsFontSizeToFit
            tone={art ? colors.paper : '#141821'}
            style={{
              fontSize: amountSize,
              fontFamily: 'JakartaDemi',
              letterSpacing: -0.5,
              fontVariant: ['tabular-nums'],
            }}
          >
            {label}
          </T>
        )}
      </Animated.View>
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
          { borderRadius: 16, borderColor: '#FFFFFF30', borderTopColor: '#FFFFFF7A', borderWidth: 1 },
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
  const expanded = raised && !!front && !hidden;
  useEffect(() => {
    lift.value = reduced
      ? Number(expanded)
      : withSpring(Number(expanded), { duration: expanded ? 410 : 360, dampingRatio: 1, overshootClamping: true });
    if (hidden) raise(false);
  }, [expanded, lift, reduced, hidden]);
  // Both the lip and the row below stay put when the selected bank changes.
  const gap = width * (count === 1 && !front?.excludeFromStats ? 0.435 : 0.496) + (width < 317 ? 10 : 3);
  const fallback =
    !!front &&
    !hidden &&
    (fontScale > 1.15 ||
      front.name.length > 22 ||
      money(front.currentBalance).length * 7.44 * fontScale > width * pocketRatio - 72);
  const edge = Math.max(48, width * 0.18);
  const link = useAnimatedStyle(() => ({
    opacity: reduced ? 1 : Math.max(0, 1 - Math.abs(drag.get()) / 32),
    transform: [
      { translateX: count === 2 ? lift.get() * width * 0.055 : 0 },
      { translateY: -lift.get() * width * 0.049 },
    ],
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
          <Animated.View style={[{ alignItems: 'center', flexDirection: 'row', height: gap }]}>
            <View
              pointerEvents="none"
              aria-hidden
              importantForAccessibility="no-hide-descendants"
              style={{ ...StyleSheet.absoluteFill, alignItems: 'center' }}
            >
              <View
                style={{
                  position: 'absolute',
                  bottom: -38,
                  height: 69,
                  width: '99%',
                  borderTopLeftRadius: 28,
                  borderTopRightRadius: 28,
                  backgroundColor: '#0B1220',
                  boxShadow: 'inset 0 1px 2px #7285A3, inset 0 4px 1px #213049',
                }}
              />
              {slots.map(({ index: i, side }) => (
                <PocketCard
                  pair={count === 2}
                  single={count === 1}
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
            <Animated.View
              style={[
                { position: 'absolute', bottom: width * 0.024, right: width * (count === 2 ? 0.185 : 0.135) },
                link,
              ]}
            >
              <Tap
                feedback
                accessibilityRole="button"
                accessibilityLabel={'Buka rekening ' + front.name + ', ' + money(front.currentBalance)}
                onPress={tap(() => open(front.id))}
                style={[s.row, { alignItems: 'center', justifyContent: 'center', width: 48, height: 48 }]}
              >
                <View
                  style={{
                    borderRadius: 16,
                    padding: 7,
                    backgroundColor: '#FAFAFA',
                    boxShadow: 'inset 0 1px 1px #FFFFFF36',
                  }}
                >
                  <ArrowUpRight color={colors.ink} size={17} />
                </View>
              </Tap>
            </Animated.View>
          </Animated.View>
        </GestureDetector>
      )}
      <View
        style={{
          paddingHorizontal: space.xl,
          paddingTop: 20,
          paddingBottom: 17,
        }}
      >
        <Sleeve />
        {fallback && (
          <View style={{ paddingVertical: 10, borderBottomWidth: 1, borderColor: '#ffffff20' }}>
            <T face="caption">{front.name}</T>
            <T face="button">{money(front.currentBalance)}</T>
          </View>
        )}
        {children}
        {front && !hidden && (
          <Tap
            accessibilityRole="button"
            accessibilityLabel={expanded ? 'Tutup dompet' : 'Buka dompet'}
            accessibilityValue={{ text: `Kartu ${index + 1} dari ${count}` }}
            onPress={() => raise(!expanded)}
            style={{
              position: 'absolute',
              bottom: 15,
              right: 15,
              width: 48,
              height: 54,
              justifyContent: 'center',
              alignItems: 'center',
            }}
          >
            <Animated.View style={caret}>
              <ChevronUp size={19} color={colors.paper} />
            </Animated.View>
            {count > 1 &&
              (count <= 4 ? (
                <View style={{ flexDirection: 'row', gap: 3, marginTop: 5 }}>
                  {accounts.map((a, i) => (
                    <View
                      key={a.id}
                      style={{
                        width: index === i ? 12 : 4,
                        height: 4,
                        borderRadius: 2,
                        backgroundColor: index === i ? colors.paper : '#8390A9',
                      }}
                    />
                  ))}
                </View>
              ) : (
                <T face="caption" tone={colors.muted} style={{ fontSize: 12 }}>
                  {index + 1}/{count}
                </T>
              ))}
          </Tap>
        )}
      </View>
    </View>
  );
}
