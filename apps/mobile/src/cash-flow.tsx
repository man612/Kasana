import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight, ArrowDownLeft } from 'lucide-react-native';
import { useContext, useEffect, useRef, useState, type ComponentRef } from 'react';
import { ScrollView, View, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  FadeIn,
  Easing,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { api } from './api';
import { MonthBar, InkMarker } from './kinetik-ledger';
import { localTime, money, period, type Zone } from './ledger';
import { SwipeContext } from './navigation';
import {
  Loading,
  Amount,
  Tap,
  Card,
  Enter,
  Notice,
  T,
  s,
  Accent,
  accents,
  ink,
  dataBlue,
  cashTone,
  colors,
  space,
  radius,
  tileShape,
  widgetTone,
  sizes,
} from './ui';

type Month = { periodStart: string; income: number; expenses: number; netFlow: number };
const monthName = (day: string) =>
  new Date(day + 'T12:00:00Z').toLocaleDateString('id-ID', { month: 'short', timeZone: 'UTC' });
function useFlow(anchor: string, zone: Zone, accountIds: string, enabled = true) {
  const from = localTime(period(anchor, zone, -5).from, zone).slice(0, 10);
  const to = localTime(period(anchor, zone).to, zone).slice(0, 10);

  return useQuery({
    enabled,
    queryKey: ['book', 'cash-flow', zone, accountIds, from, to],
    queryFn: async () =>
      api<{ periods: Month[] }>(
        '/stats/cash-flow?' +
          new URLSearchParams({
            from,
            to,
            accountIds,
            granularity: 'monthly',
            excludePlanned: 'true',
            alignToPayday: 'false',
          }),
        undefined,
        { 'X-Timezone': zone },
      ),
  });
}

// Zero is shared by all six bars. A drag selects data, never a fabricated in-between value.
function NetBar({ value, active, tone, zero }: { zero: number; value: number; active: boolean; tone: string }) {
  const reduced = useReducedMotion();
  const height = useSharedValue(reduced ? Math.abs(value) : 0);
  useEffect(() => {
    height.set(
      reduced
        ? Math.abs(value)
        : withTiming(Math.abs(value), { duration: 400, easing: Easing.bezier(0.22, 1, 0.36, 1) }),
    );
  }, [height, value, reduced]);
  const motion = useAnimatedStyle(() => ({
    height: height.get(),
    transform: [{ scaleX: withTiming(active ? 1 : 0.88, { duration: reduced ? 0 : 150 }) }],
  }));
  return (
    <Animated.View
      style={[
        {
          width: '72%',
          maxWidth: 34,
          backgroundColor: tone,
          borderRadius: Math.min(10, Math.abs(value) / 3),
          position: 'absolute',
        },
        value < 0 ? { top: zero } : { bottom: zero },
        motion,
      ]}
    />
  );
}

type MonthSelection = { index: number; choose: (i: number) => void };
export function TrendBars({
  anchor,
  zone,
  accountIds,
  flip,
  square,
  index,
  choose,
}: MonthSelection & {
  anchor: string;
  zone: Zone;
  accountIds: string;
  flip: () => void;
  square?: number;
}) {
  const flow = useFlow(anchor, zone, accountIds);
  const months = flow.data?.periods ?? [];
  const accent = useContext(Accent);
  const vivid = accent === accents.vivid;
  const reduced = useReducedMotion();
  const [width, measure] = useState(0);
  const parent = useContext(SwipeContext);
  const selected = months[index];
  const high = Math.max(0, ...months.map((m) => m.netFlow));
  const low = Math.min(0, ...months.map((m) => m.netFlow));
  const count = months.length;
  const empty = count > 0 && months.every((m) => !m.income && !m.expenses && !m.netFlow);
  const step = width / Math.max(1, count);
  const height = square ? square - 96 : 78;
  // Preserve a single scale for positive and negative flows, even when only one side is populated.
  const scale = (height - 8) / Math.max(1, high - low);
  const zero = high === low ? height / 2 : high * scale + 4;
  const marker = useAnimatedStyle(() => ({
    width: step,
    transform: [
      {
        translateX: withTiming(step * index, { duration: reduced ? 0 : 250, easing: Easing.bezier(0.22, 1, 0.36, 1) }),
      },
    ],
  }));
  const pick = (n: number) => {
    if (n !== index) choose(n);
  };
  const selectAt = (x: number) => {
    'worklet';
    return Math.max(0, Math.min(count - 1, Math.floor(x / step)));
  };
  const column = useSharedValue(index);
  const pan = Gesture.Pan()
    .enabled(step > 0)
    .activeOffsetX([-5, 5])
    .failOffsetY([-10, 10])
    .onStart((e) => {
      column.set(selectAt(e.x));
      scheduleOnRN(choose, column.get());
    })
    .onUpdate((e) => {
      const n = selectAt(e.x);
      if (column.get() !== n) {
        column.set(n);
        scheduleOnRN(choose, n);
      }
    });
  if (parent) pan.blocksExternalGesture(parent);
  const tap = Gesture.Tap()
    .enabled(step > 0)
    .onEnd((e, ok) => {
      if (ok) scheduleOnRN(pick, selectAt(e.x));
    });
  const label = selected ? monthName(selected.periodStart) + ' ' + selected.periodStart.slice(0, 4) : '';
  return (
    <View
      style={[
        tileShape,
        {
          paddingVertical: 0,
          flexGrow: 1,
          backgroundColor: widgetTone('net-flow'),
          minHeight: square ?? (empty ? 100 : 172),
        },
      ]}
    >
      <Tap
        feedback
        accessibilityRole="button"
        accessibilityLabel="Bandingkan enam bulan"
        onPress={flip}
        style={[s.spread, { minHeight: square ? 48 : 60, paddingBottom: square ? space.md : 0, gap: 2 }]}
      >
        {!square && selected && !empty ? (
          <>
            <View style={{ flexShrink: 1, paddingLeft: 4 }}>
              <View style={[s.row, { gap: 4, flexWrap: 'wrap' }]}>
                <T face="caption" tone={colors.muted}>
                  Bersih · {monthName(selected.periodStart)}
                </T>
                {selected.periodStart.slice(0, 4) !== anchor.slice(0, 4) && (
                  <T face="caption" tone={colors.muted}>
                    {selected.periodStart.slice(0, 4)}
                  </T>
                )}
              </View>
              <Animated.View key={label} entering={reduced ? undefined : FadeIn.duration(150)}>
                <T
                  face="section"
                  style={{ fontSize: 18 }}
                  tone={vivid && selected.netFlow ? (selected.netFlow < 0 ? '#FF808A' : '#39E0B3') : colors.text}
                >
                  {selected.netFlow > 0 ? '+' : ''}
                  {money(selected.netFlow)}
                </T>
              </Animated.View>
            </View>
            <View
              style={[
                s.row,
                { gap: 5, borderRadius: 22, backgroundColor: colors.paper, paddingHorizontal: 12, minHeight: 34 },
              ]}
            >
              <T face="tile" tone={colors.ink}>
                6 bulan
              </T>
              <ArrowUpRight size={16} color={colors.ink} />
            </View>
          </>
        ) : (
          <>
            <T face="tile" style={{ flexShrink: 1 }}>
              Tren 6 bulan
            </T>
            <ArrowUpRight size={16} color={colors.muted} />
          </>
        )}
      </Tap>
      {selected && !empty ? (
        <>
          <GestureDetector gesture={Gesture.Race(pan, tap)}>
            <Animated.View
              testID="trend-bars"
              accessible
              accessibilityRole="adjustable"
              accessibilityLabel="Arus bersih per bulan"
              accessibilityHint="Geser mendatar untuk memilih bulan"
              aria-valuemin={1}
              aria-valuemax={count}
              aria-valuenow={index + 1}
              aria-valuetext={
                label +
                ', ' +
                (selected.netFlow < 0 ? 'defisit ' : selected.netFlow > 0 ? 'surplus ' : '') +
                money(Math.abs(selected.netFlow))
              }
              accessibilityActions={[{ name: 'increment' }, { name: 'decrement' }]}
              onAccessibilityAction={(e) =>
                pick(Math.min(count - 1, Math.max(0, index + (e.nativeEvent.actionName === 'increment' ? 1 : -1))))
              }
              onLayout={(e) => measure(e.nativeEvent.layout.width)}
              style={{ height: square ? height : height + 32, marginHorizontal: square ? 0 : -8, flexDirection: 'row' }}
            >
              <Animated.View
                pointerEvents="none"
                style={[
                  {
                    position: 'absolute',
                    top: square ? -9 : 0,
                    bottom: square ? -1 : 7,
                    borderRadius: square ? 8 : 17,
                    backgroundColor: square ? colors.border : '#323232',
                  },
                  marker,
                ]}
              >
                {square ? (
                  <View
                    style={{
                      position: 'absolute',
                      top: -2,
                      alignSelf: 'center',
                      width: 12,
                      height: 3,
                      borderRadius: 2,
                      backgroundColor: colors.paper,
                    }}
                  />
                ) : (
                  <View
                    style={{
                      position: 'absolute',
                      bottom: 0,
                      left: 2,
                      right: 2,
                      height: 24,
                      borderRadius: 14,
                      backgroundColor: vivid ? '#3159D9' : colors.border,
                    }}
                  />
                )}
              </Animated.View>
              <View
                pointerEvents="none"
                style={{ position: 'absolute', top: zero, left: 0, right: 0, height: 1, backgroundColor: '#5D6677' }}
              />
              {months.map((m, i) => (
                <View key={i} pointerEvents="none" style={{ flex: 1, height, alignItems: 'center' }}>
                  <NetBar
                    zero={m.netFlow < 0 ? zero : height - zero}
                    value={m.netFlow * scale}
                    active={i === index}
                    tone={
                      vivid
                        ? m.netFlow < 0
                          ? ink.expense
                          : i === index || square
                            ? dataBlue
                            : '#A7BFFD'
                        : accent.signal
                    }
                  />
                  {!square && (
                    <T
                      face={index === i ? 'tile' : 'caption'}
                      tone={index === i ? colors.paper : colors.muted}
                      style={{ position: 'absolute', top: height + 4 }}
                    >
                      {monthName(m.periodStart)}
                    </T>
                  )}
                </View>
              ))}
            </Animated.View>
          </GestureDetector>
          {square && (
            <Tap
              accessibilityRole="button"
              accessibilityLabel={'Rincian ' + label + ', ' + money(selected.netFlow)}
              onPress={flip}
              style={{ minHeight: 48, paddingBottom: space.xs, justifyContent: 'center' }}
            >
              <Animated.View
                key={label}
                entering={reduced ? undefined : FadeIn.duration(150)}
                style={{ alignItems: 'center' }}
              >
                <T face="caption" tone={colors.muted}>
                  Bersih · {monthName(selected.periodStart)}
                </T>
                <T
                  face="button"
                  tone={vivid && selected.netFlow ? (selected.netFlow < 0 ? ink.expense : ink.income) : colors.text}
                >
                  {selected.netFlow > 0 ? '+' : ''}
                  {money(selected.netFlow)}
                </T>
              </Animated.View>
            </Tap>
          )}
        </>
      ) : (
        <T face="caption" style={{ textAlign: 'center', marginTop: space.md }} tone={colors.muted}>
          {flow.isError ? 'Gagal memuat' : flow.isPending ? 'Memuat…' : 'Belum ada transaksi'}
        </T>
      )}
    </View>
  );
}

export function CompareMonths({
  anchor,
  zone,
  accountIds,
  active,
  index,
  choose,
}: MonthSelection & {
  anchor: string;
  zone: Zone;
  accountIds: string;
  active: boolean;
}) {
  const vivid = useContext(Accent) === accents.vivid;
  const { width, fontScale } = useWindowDimensions();
  const strip = useRef<ComponentRef<typeof ScrollView>>(null);
  const [step, setStep] = useState(0);
  const flow = useFlow(anchor, zone, accountIds, active);
  const months = flow.data?.periods ?? [];
  const picked = months[index];
  const peak = Math.max(1, ...months.flatMap((row) => [row.income, row.expenses]));
  const reduced = useReducedMotion();
  if (!picked)
    return (
      <View style={{ minHeight: 132, justifyContent: 'center' }}>
        <T tone={colors.text}>
          {flow.error?.message ?? (flow.isPending ? 'Memuat arus kas…' : 'Belum ada data bulan ini.')}
        </T>
      </View>
    );
  const stacked =
    fontScale * Math.max(money(picked.income).length, money(picked.expenses).length) * 10 >
    (Math.min(560, width) - 88) / 2;
  return (
    <View style={{ gap: space.sm }}>
      <Animated.View
        key={picked.periodStart}
        entering={reduced ? undefined : FadeIn.duration(150)}
        style={{ paddingHorizontal: space.xs, gap: 2 }}
      >
        <T tone={colors.muted} style={{ fontSize: 14 }}>
          Bersih · {monthName(picked.periodStart)} {picked.periodStart.slice(0, 4)} · {zone}
        </T>
        <T tone={colors.paper} face="title" accessibilityLiveRegion="polite" adjustsFontSizeToFit numberOfLines={1}>
          {picked.netFlow > 0 ? '+' : ''}
          {money(picked.netFlow)}
        </T>
      </Animated.View>
      <ScrollView
        horizontal
        ref={strip}
        style={width < 352 ? { marginHorizontal: -space.sm } : undefined}
        contentContainerStyle={{ flexGrow: 1 }}
        showsHorizontalScrollIndicator={false}
        onContentSizeChange={(w) => {
          setStep(w / months.length);
          if (index === months.length - 1) strip.current?.scrollToEnd({ animated: false });
        }}
      >
        <InkMarker step={step} index={index} tone={colors.text} />
        {months.map((m, i) => {
          const selected = index === i;
          const label = monthName(m.periodStart);
          return (
            <Tap
              feedback
              key={m.periodStart}
              accessibilityRole="button"
              aria-selected={selected}
              accessibilityLabel={
                'Bandingkan ' +
                label +
                ' ' +
                m.periodStart.slice(0, 4) +
                ', masuk ' +
                money(m.income) +
                ', keluar ' +
                money(m.expenses)
              }
              onPress={() => choose(i)}
              style={{
                flex: 1,
                minWidth: Math.max(sizes.touch, 38 * fontScale),
                alignItems: 'center',
                paddingTop: 12,
                paddingBottom: space.xs,
                borderRadius: radius.control,
                gap: space.sm,
              }}
            >
              <View
                style={{
                  flexDirection: 'row',
                  gap: space.xs,
                  alignItems: 'flex-end',
                }}
              >
                <MonthBar fraction={m.income / peak} tone={vivid ? ink.income : colors.paper} active={selected} />
                <MonthBar fraction={m.expenses / peak} tone={vivid ? dataBlue : colors.muted} active={selected} />
              </View>
              <View
                style={{
                  borderRadius: radius.round,
                  minWidth: 40,
                  minHeight: 28,
                  alignItems: 'center',
                  justifyContent: 'center',
                  backgroundColor: selected ? colors.paper : 'transparent',
                }}
              >
                <T face="tile" tone={selected ? colors.ink : colors.muted}>
                  {label}
                </T>
              </View>
            </Tap>
          );
        })}
      </ScrollView>
      <View
        style={{
          flexDirection: stacked ? 'column' : 'row',
          gap: space.xs,
          marginHorizontal: -space.xs,
          borderRadius: radius.card,
          overflow: 'hidden',
        }}
      >
        {(['income', 'expense'] as const).map((k) => {
          const incoming = k === 'income';
          const label = incoming ? 'Masuk' : 'Keluar';
          const Icon = incoming ? ArrowDownLeft : ArrowUpRight;
          const value = money(incoming ? picked.income : picked.expenses);
          const tone = vivid ? cashTone[k] : { surface: colors.raised, ink: colors.paper };
          return (
            <View
              key={k}
              accessible
              accessibilityLabel={label + ' ' + value}
              style={{
                flex: stacked ? undefined : 1,
                padding: space.md,
                gap: space.xs,
                backgroundColor: tone.surface,
                borderRadius: radius.control,
              }}
            >
              <View style={[s.row, { gap: space.xs }]}>
                <Icon size={18} color={tone.ink} />
                <T face="button" tone={tone.ink}>
                  {label}
                </T>
              </View>
              <Amount value={value} />
            </View>
          );
        })}
      </View>
    </View>
  );
}
export function CashFlow({
  anchor,
  zone,
  accountIds,
  hidden,
}: {
  anchor: string;
  zone: Zone;
  accountIds: string;
  hidden: boolean;
}) {
  const [index, choose] = useState(5);
  const flow = useFlow(anchor, zone, accountIds);
  const rows = flow.data?.periods ?? [];
  const selected = rows[index];
  const peak = Math.max(1, ...rows.flatMap((m) => [m.income, m.expenses]));
  const show = (value: number) => (hidden ? '••••••' : money(value));
  if (flow.isPending) return <Loading label="Memuat arus kas…" />;
  if (!selected) return <Notice message={flow.error?.message ?? 'Belum ada data bulan ini.'} />;
  return (
    <Enter>
      <Card>
        <T face="caption" tone={colors.muted}>
          SELISIH BERSIH · {monthName(selected.periodStart).toUpperCase()} {selected.periodStart.slice(0, 4)} · {zone}
        </T>
        <Amount large value={show(selected.netFlow)} />
        {!hidden && (
          <View style={{ flexDirection: 'row' }}>
            {rows.map((m, i) => (
              <Tap
                feedback
                key={m.periodStart}
                accessibilityRole="button"
                accessibilityState={{ selected: i === index }}
                accessibilityLabel={
                  monthName(m.periodStart) +
                  ' ' +
                  m.periodStart.slice(0, 4) +
                  ', masuk ' +
                  money(m.income) +
                  ', keluar ' +
                  money(m.expenses)
                }
                onPress={() => choose(i)}
                style={[
                  s.grow,
                  s.compact,
                  {
                    alignItems: 'center',
                    borderRadius: radius.control,
                    backgroundColor: i === index ? colors.raised : colors.panel,
                    paddingVertical: space.sm,
                  },
                ]}
              >
                <View style={{ height: sizes.touch * 2, flexDirection: 'row', alignItems: 'flex-end', gap: space.xs }}>
                  {[m.income, m.expenses].map((v, k) => (
                    <View
                      key={k}
                      style={{
                        width: space.sm,
                        height: v > 0 ? Math.max(space.xs, (sizes.touch * 2 * v) / peak) : 1,
                        borderRadius: radius.round,
                        backgroundColor: v <= 0 ? colors.muted : k ? colors.expense : colors.mint,
                      }}
                    />
                  ))}
                </View>
                <T face="caption" tone={i === index ? colors.text : colors.muted}>
                  {monthName(m.periodStart)}
                </T>
              </Tap>
            ))}
          </View>
        )}
        <View style={s.spread}>
          <T tone={colors.mint}>Masuk bersih</T>
          <T face="button">{show(selected.income)}</T>
        </View>
        <View style={s.spread}>
          <T tone={colors.expense}>Keluar bersih</T>
          <T face="button">{show(selected.expenses)}</T>
        </View>
      </Card>
      <T tone={colors.muted}>
        Enam bulan sampai bulan yang dipilih. Ketuk bulan untuk melihat rinciannya. Pengembalian dana mengurangi
        pengeluaran asal. Transfer antarrekening dan jadwal belum dibayar tidak dihitung.
      </T>
    </Enter>
  );
}
