import {
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  Layers,
  List,
  Plus,
  Scan,
  Wallet,
  Landmark,
  ArrowLeft,
} from 'lucide-react-native';
import { memo, useContext, useState, useEffect } from 'react';
import { View, StyleSheet, BackHandler, Platform, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  useSharedValue,
  useAnimatedStyle,
  useReducedMotion,
  withSpring,
  LinearTransition,
  FadeIn,
  FadeInUp,
  ZoomIn,
} from 'react-native-reanimated';
import Svg, { Defs, LinearGradient, Stop, Rect, Path, Circle } from 'react-native-svg';
import { scheduleOnRN } from 'react-native-worklets';

import { deckPeek, deckSwipeIndex } from './deck';
import { fanCard } from './kinetik';
import { type Account, kinds, money } from './ledger';
import { tick } from './motion';
import { SwipeContext } from './navigation';
import { Amount, Button, Progress, T, Tap, colors, s, space, motion, radius } from './ui';

// Engraving belongs to Lajur. Issuer names are plain text, never inferred account numbers or logos.
const material = [
  ['#163E43', '#388081', '#9DDFCA'],
  ['#3C2822', '#8C5036', '#FFD58F'],
  ['#232B46', '#49617E', '#B5D9FF'],
  ['#412933', '#884759', '#FFB89F'],
];
const typeOf = (a: Account) => kinds[a.accountCategory as keyof typeof kinds] ?? 'Aset';
const intaglio = Array.from(
  { length: 36 },
  (_, i) =>
    'M ' +
    (104 + i * 3) +
    ' 241 C ' +
    (154 + i * 3) +
    ' ' +
    (130 + i * 1.6) +
    ' ' +
    (372 - i * 2) +
    ' ' +
    (214 - i * 3.6) +
    ' ' +
    (330 + i * 2) +
    ' 80 S ' +
    (213 + i * 5) +
    ' 2 ' +
    (249 + i * 4) +
    ' -57',
).join(' ');
const Etching = memo(function Etching({ index }: { index: number }) {
  const [ink, light, foil] = material[index % material.length];
  return (
    <View renderToHardwareTextureAndroid style={StyleSheet.absoluteFill} pointerEvents="none">
      <Svg width="100%" height="100%" viewBox="0 0 360 214" preserveAspectRatio="none">
        <Defs>
          <LinearGradient id="body" x1="0%" y1="90%" x2="90%" y2="0%">
            <Stop stopColor={ink} offset="0%" />
            <Stop stopColor={light} offset="72%" />
            <Stop stopColor={ink} offset="100%" />
          </LinearGradient>
          <LinearGradient id="foil" x1="0%" y1="0%" x2="85%" y2="100%">
            <Stop stopColor="#FFF6D9" offset="0%" />
            <Stop stopColor={foil} offset="48%" />
            <Stop stopColor={ink} offset="100%" />
          </LinearGradient>
        </Defs>
        <Rect width="360" height="214" fill="url(#body)" />
        <Circle cx="300" cy="70" r="49" fill="url(#foil)" />
        <Circle cx="300" cy="70" r="55" fill="none" stroke={foil} strokeWidth=".6" />
        <Path d="M110 214Q234 60 279 97Q341 139 360 36V214Z" fill={ink} opacity={0.67} />
        <Path d={intaglio} stroke={foil} strokeWidth=".66" opacity={0.64} fill="none" />
        <Path d="M286 86L299 54H307L294 86Z M300 86L313 54H321L308 86Z" fill={ink} />
      </Svg>
    </View>
  );
});
const travel = LinearTransition.springify().damping(24).stiffness(255);
function Mark({ account, index }: { account: Account; index: number }) {
  const issuer = account.name.match(
    /\b(BCA|BRI|BNI|BSI|BTN|Mandiri|Jago|DANA|GoPay|OVO|Jenius|LinkAja|ShopeePay)\b/i,
  )?.[0];
  const Icon = account.accountCategory === 'current-account' ? Landmark : Wallet;
  const [ink, , foil] = material[index % material.length];
  return (
    <View style={[s.icon, { backgroundColor: ink }]}>
      {issuer ? (
        <T numberOfLines={1} adjustsFontSizeToFit tone={foil} face="button" style={{ paddingHorizontal: 4 }}>
          {issuer.slice(0, 3).toUpperCase()}
        </T>
      ) : (
        <Icon size={20} color={foil} />
      )}
    </View>
  );
}
export function WalletStack({
  accounts,
  id,
  choose,
  hidden,
  open,
  create,
}: {
  accounts: Account[];
  id?: string;
  choose: (id: string) => void;
  hidden: boolean;
  open: (id: string) => void;
  create: () => void;
}) {
  const parent = useContext(SwipeContext);
  const { width, fontScale } = useWindowDimensions();
  const [measured, measure] = useState(0);
  const peek = deckPeek(measured || Math.min(width, 560) - 2 * space.xl, fontScale);
  const [list, setList] = useState(false);
  const [inspect, setInspect] = useState(false);
  const index = Math.max(
      0,
      accounts.findIndex((a) => a.id === id),
    ),
    account = accounts[index];
  const total = accounts.reduce(
    (sum, a) => sum + (a.excludeFromStats || a.currentBalance < 0 ? 0 : a.currentBalance),
    0,
  );
  const share =
    total > 0 && !account.excludeFromStats && account.currentBalance > 0 ? account.currentBalance / total : 0;
  const x = useSharedValue(0);
  const reduced = useReducedMotion();
  const layout = reduced ? undefined : travel;
  const show = (a: Account) => (hidden ? '••••••' : money(a.currentBalance));
  const change = (next: number) => {
    choose(accounts[next].id);
    if (!reduced) tick();
  };
  const count = accounts.length;
  const pan = Gesture.Pan()
    .enabled(!list && count > 1)
    .maxPointers(1)
    .activeOffsetX([-9, 9])
    .failOffsetY([-14, 14])
    .onStart(() => {
      x.value = 0;
    })
    .onChange((e) => {
      x.value = Math.min(112, Math.max(-112, x.value + e.changeX));
    })
    .onFinalize((e, ok) => {
      const next = ok ? deckSwipeIndex(index, count, x.value, e.velocityX) : null;
      if (next !== null) scheduleOnRN(change, next);
      x.value = reduced ? 0 : withSpring(0, motion.spring);
    });
  if (parent) pan.blocksExternalGesture(parent);
  const move = useAnimatedStyle(() => {
    const distance = reduced ? 0 : x.value;
    const pull = distance / 112;
    return {
      transform: [
        { perspective: 1000 },
        { translateX: distance },
        { translateY: -11 * Math.abs(pull) },
        { rotateY: -15 * pull + 'deg' },
        { rotateZ: 7 * pull + 'deg' },
      ],
    };
  });
  const depth = Math.min(2, accounts.length - 1);
  const fanFront = useAnimatedStyle(() => fanCard(reduced ? 0 : x.value, 1, depth + 1));
  const fanBack = useAnimatedStyle(() => fanCard(reduced ? 0 : x.value, 2, depth + 1));
  const glint = useAnimatedStyle(() => ({
    opacity: reduced ? 0 : Math.min(0.19, Math.abs(x.value) * 0.002),
    transform: [{ translateX: x.value * 1.6 }, { rotate: '24deg' }],
  }));
  useEffect(() => {
    if (!inspect || Platform.OS !== 'android') return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      setInspect(false);
      return true;
    });
    return () => sub.remove();
  }, [inspect]);
  return (
    <View style={s.stack} onLayout={(e) => measure(e.nativeEvent.layout.width)}>
      <View style={s.spread}>
        <Button title="Tambah" icon={Plus} variant="link" onPress={create} />
        <Button
          icon={list ? Layers : List}
          title={list ? 'Tumpukan' : 'Daftar'}
          variant="soft"
          onPress={() => {
            setInspect(false);
            setList(!list);
          }}
        />
      </View>
      <Animated.View layout={layout} style={s.stack}>
        {!list && (
          <Animated.View layout={layout} style={{ paddingTop: inspect ? 0 : depth * peek }}>
            {!inspect &&
              Array.from({ length: depth }, (_, k) => depth - k).map((d) => {
                const i = (index + d) % accounts.length,
                  a = accounts[i];
                return (
                  <Animated.View
                    key={a.id}
                    layout={layout}
                    entering={reduced ? undefined : FadeIn.duration(motion.duration)}
                    style={[
                      w.behind,
                      d === 1 ? fanFront : fanBack,
                      {
                        top: peek * (depth - d),
                        height: peek + radius.card,
                        left: 11 * d,
                        right: 11 * d,
                        backgroundColor: material[i % material.length][0],
                      },
                    ]}
                  >
                    <Tap
                      onPress={() => change(i)}
                      accessibilityRole="button"
                      accessibilityLabel={'Pilih ' + a.name}
                      style={[s.row, { height: peek, paddingHorizontal: space.lg }]}
                    >
                      <Mark account={a} index={i} />
                      <T face="button" style={s.grow} numberOfLines={2}>
                        {a.name}
                      </T>
                      <ChevronRight size={16} color={colors.paper} />
                    </Tap>
                  </Animated.View>
                );
              })}
            <GestureDetector gesture={pan}>
              <Animated.View layout={layout} style={move}>
                <Animated.View
                  entering={
                    reduced
                      ? undefined
                      : ZoomIn.withInitialValues({ transform: [{ scale: 0.96 }] }).duration(motion.duration)
                  }
                  style={w.card}
                >
                  {material.slice(0, Math.min(4, count)).map((_, i) => (
                    <View key={i} style={[StyleSheet.absoluteFill, { opacity: index % 4 === i ? 1 : 0 }]}>
                      <Etching index={i} />
                    </View>
                  ))}
                  <Animated.View pointerEvents="none" style={[w.glint, glint]} />
                  <View style={w.content}>
                    <Tap
                      accessibilityRole="button"
                      accessibilityLabel={'Buka jurnal ' + account.name}
                      onPress={() => open(account.id)}
                      style={{ width: '67%', gap: space.xs }}
                    >
                      <T face="label" tone={colors.paper}>
                        {typeOf(account).toUpperCase()} / IDR
                      </T>
                      <T face="section" numberOfLines={2}>
                        {account.name}
                      </T>
                    </Tap>
                    <Tap
                      feedback
                      accessibilityRole="button"
                      accessibilityLabel={inspect ? 'Kembalikan kartu' : 'Periksa kartu'}
                      onPress={() => setInspect(!inspect)}
                    >
                      <T face="caption" tone={colors.paper}>
                        Saldo rekening
                      </T>
                      <Amount value={show(account)} large />
                    </Tap>
                  </View>
                </Animated.View>
              </Animated.View>
            </GestureDetector>
            <View style={[s.spread, { marginTop: space.sm, flexWrap: 'wrap' }]}>
              <Button
                title="Kartu sebelumnya"
                iconOnly
                icon={ChevronLeft}
                variant="soft"
                disabled={accounts.length < 2}
                onPress={() => change((index + count - 1) % count)}
              />
              <T face="label" tone={colors.muted}>
                {index + 1} / {accounts.length}
              </T>
              <Button
                title={inspect ? 'Kembali' : 'Periksa'}
                icon={inspect ? ArrowLeft : Scan}
                variant="link"
                onPress={() => setInspect(!inspect)}
              />
              <Button
                title="Kartu berikutnya"
                iconOnly
                icon={ChevronRight}
                variant="soft"
                disabled={accounts.length < 2}
                onPress={() => change((index + 1) % count)}
              />
            </View>
          </Animated.View>
        )}
        {inspect ? (
          <Animated.View entering={reduced ? undefined : FadeInUp.duration(motion.duration)} style={s.panel}>
            <T face="section">{account.name}</T>
            <T tone={colors.muted}>
              {account.excludeFromStats ? 'Tidak masuk statistik' : 'Masuk statistik'} · {typeOf(account)}
            </T>
            {!hidden && share > 0 && (
              <>
                <Progress fraction={share} />
                <T face="caption">
                  {(share * 100).toLocaleString('id-ID', { maximumFractionDigits: 1 })}% dari total saldo positif dalam
                  statistik
                </T>
              </>
            )}
            <Button title="Buka jurnal rekening" icon={ArrowUpRight} onPress={() => open(account.id)} />
          </Animated.View>
        ) : (
          <Animated.View layout={layout} style={s.stack}>
            <T face="section">Rekening saya</T>
            {accounts.map((a, i) => (
              <Animated.View layout={layout} key={a.id}>
                <Tap accessibilityRole="button" style={[s.row, { minHeight: 56 }]} onPress={() => open(a.id)}>
                  <Mark account={a} index={i} />
                  <View style={[s.grow, s.compact]}>
                    <T face="button" numberOfLines={1}>
                      {a.name}
                    </T>
                    <T face="caption" tone={colors.muted}>
                      {typeOf(a)}
                    </T>
                  </View>
                  <T face="button" style={{ maxWidth: '50%' }} adjustsFontSizeToFit numberOfLines={1}>
                    {show(a)}
                  </T>
                  <ChevronRight color={colors.muted} size={16} />
                </Tap>
              </Animated.View>
            ))}
          </Animated.View>
        )}
      </Animated.View>
    </View>
  );
}
const w = StyleSheet.create({
  behind: {
    position: 'absolute',
    borderTopWidth: 1,
    borderColor: '#FFFFFF44',
    borderRadius: radius.card,
    overflow: 'hidden',
  },
  card: {
    overflow: 'hidden',
    borderRadius: radius.card,
    backgroundColor: colors.panel,
    boxShadow: '0 9px 17px #0004',
    borderColor: '#FFFFFF30',
    borderWidth: 1,
  },
  glint: { position: 'absolute', width: 52, top: -120, bottom: -120, left: '45%', backgroundColor: colors.paper },
  content: { minHeight: 218, padding: space.xl, justifyContent: 'space-between', gap: space.xl },
});
