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
import { useContext, useState, useEffect } from 'react';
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
  withTiming,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { CardStock, useCardPress } from './balance-pocket';
import { deckPeek, deckSwipeIndex } from './deck';
import { issuerArt } from './issuer';
import { Cover } from './issuer-art';
import { fanCard } from './kinetik';
import { type Account, kinds, money } from './ledger';
import { tick } from './motion';
import { SwipeContext } from './navigation';
import { Amount, Button, Progress, T, Tap, colors, s, space, motion, radius } from './ui';

const typeOf = (a: Account) => kinds[a.accountCategory as keyof typeof kinds] ?? 'Aset';
const travel = LinearTransition.springify().damping(24).stiffness(255);
function Mark({ account }: { account: Account }) {
  const issuer = account.name.match(
    /\b(BCA|BRI|BNI|BSI|BTN|Mandiri|Jago|DANA|GoPay|OVO|Jenius|LinkAja|ShopeePay)\b/i,
  )?.[0];
  const Icon = account.accountCategory === 'current-account' ? Landmark : Wallet;
  const foil = colors.paper;
  return (
    <View style={[s.icon, { backgroundColor: colors.panel }]}>
      {issuer ? (
        <T numberOfLines={1} adjustsFontSizeToFit tone={foil} face="button" style={{ paddingHorizontal: 4 }}>
          {issuer.toLowerCase() === 'mandiri' ? 'M' : issuer.slice(0, 3).toUpperCase()}
        </T>
      ) : (
        <Icon size={20} color={foil} />
      )}
    </View>
  );
}
export function WalletStack({
  lights,
  accounts,
  id,
  choose,
  hidden,
  open,
  create,
}: {
  lights: boolean;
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
  // The web layout transition also writes a CSS transform. Combining it
  // with the gesture can leave the press target behind the inspection panel.
  const layout = reduced || Platform.OS === 'web' ? undefined : travel;
  const show = (a: Account) => (hidden ? '••••••' : money(a.currentBalance));
  const change = (next: number) => {
    choose(accounts[next].id);
    if (!reduced) tick();
  };
  const { tap, suppressUntil } = useCardPress();
  const count = accounts.length;
  const pan = Gesture.Pan()
    .enabled(!list && count > 1)
    .maxPointers(1)
    .activeOffsetX([-9, 9])
    .failOffsetY([-14, 14])
    .onBegin(() => {
      suppressUntil.value = 0;
    })
    .onStart(() => {
      suppressUntil.value = Number.MAX_SAFE_INTEGER;
      x.value = 0;
    })
    .onChange((e) => {
      x.value = Math.min(112, Math.max(-112, x.value + e.changeX));
    })
    .onFinalize((e, ok) => {
      if (suppressUntil.value) suppressUntil.value = Date.now() + 180;
      const next = ok ? deckSwipeIndex(index, count, x.value, e.velocityX) : null;
      if (next !== null) scheduleOnRN(change, next);
      x.value = reduced ? 0 : withSpring(0, motion.spring);
    });
  if (parent) pan.blocksExternalGesture(parent);
  // A transform-only entrance keeps the face in normal layout. ZoomIn on
  // the nested view could leave it absolutely positioned after a tab switch.
  const entrance = useSharedValue(reduced ? 1 : 0.96);
  useEffect(() => {
    entrance.set(reduced ? 1 : withTiming(1, { duration: motion.duration, easing: motion.ease }));
  }, [entrance, reduced]);
  const move = useAnimatedStyle(() => {
    const distance = reduced ? 0 : x.value;
    const pull = distance / 112;
    return {
      transform: [
        { perspective: 1000 },
        { scale: entrance.get() },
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
    opacity: reduced ? 0 : Math.min(0.065, Math.abs(x.value) * 0.0006),
  }));
  useEffect(() => {
    if (!inspect || Platform.OS !== 'android') return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      setInspect(false);
      return true;
    });
    return () => sub.remove();
  }, [inspect]);
  const artwork = issuerArt(account.name, account.accountCategory);
  const face = artwork ? colors.paper : colors.ink;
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
                        backgroundColor: d === 1 ? colors.raised : colors.border,
                      },
                    ]}
                  >
                    <Tap
                      onPress={() => change(i)}
                      accessibilityRole="button"
                      accessibilityLabel={'Pilih ' + a.name}
                      style={[s.row, { height: peek, paddingHorizontal: space.lg }]}
                    >
                      <Mark account={a} />
                      <T face="button" style={s.grow} numberOfLines={2}>
                        {a.name}
                      </T>
                      <ChevronRight size={16} color={colors.paper} />
                    </Tap>
                  </Animated.View>
                );
              })}
            <GestureDetector gesture={pan}>
              <Animated.View style={move}>
                <View style={[w.card, artwork && { backgroundColor: '#0b182a' }]}>
                  {artwork ? (
                    <View style={{ width: '100%', aspectRatio: 1.586, position: 'absolute' }}>
                      <Cover account={account} />
                    </View>
                  ) : (
                    <CardStock />
                  )}
                  {lights && <Animated.View pointerEvents="none" style={[w.glint, glint]} />}
                  {artwork && (
                    <View pointerEvents="none" style={{ width: '100%', aspectRatio: 1.586, marginBottom: '-32%' }} />
                  )}
                  <View
                    style={
                      artwork
                        ? {
                            padding: 16,
                            gap: 6,
                            backgroundColor: artwork.startsWith('paspor') ? '#0b182a' : '#08090be8',
                          }
                        : w.content
                    }
                  >
                    <Tap
                      accessibilityRole="button"
                      accessibilityLabel={'Buka jurnal ' + account.name}
                      onPress={tap(() => open(account.id))}
                      style={{ width: artwork ? '100%' : '67%', minHeight: 48, gap: space.xs }}
                    >
                      <T face="label" tone={face}>
                        {typeOf(account).toUpperCase()} / IDR{artwork ? ' · CONTOH KARTU' : ''}
                      </T>
                      <T face="section" tone={face} numberOfLines={2}>
                        {account.name}
                      </T>
                    </Tap>
                    <Tap
                      feedback
                      accessibilityRole="button"
                      accessibilityLabel={inspect ? 'Kembalikan kartu' : 'Periksa kartu'}
                      onPress={tap(() => setInspect(!inspect))}
                    >
                      <T face="caption" tone={face}>
                        Saldo rekening
                      </T>
                      <Amount tone={face} value={show(account)} large />
                    </Tap>
                  </View>
                </View>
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
            {accounts.map((a) => (
              <Animated.View layout={layout} key={a.id}>
                <Tap accessibilityRole="button" style={[s.row, { minHeight: 56 }]} onPress={() => open(a.id)}>
                  <Mark account={a} />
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
    backgroundColor: colors.pulp,
    boxShadow: '0 9px 17px #0004',
    borderColor: '#FFFFFF30',
    borderWidth: 1,
  },
  glint: { position: 'absolute', left: 0, right: 0, top: 0, bottom: 0, backgroundColor: colors.paper },
  content: { minHeight: 218, padding: space.xl, justifyContent: 'space-between', gap: space.xl },
});
