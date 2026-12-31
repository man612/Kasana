import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight } from 'lucide-react-native';
import { useContext, useRef, useState, type ComponentRef } from 'react';
import { ScrollView, View, useWindowDimensions } from 'react-native';
import Svg, { Path, Circle } from 'react-native-svg';

import { api } from './api';
import { flowPaths, flowFocus, matrixBacking } from './flow-matrix';
import { MonthBar, InkMarker } from './kinetik-ledger';
import { localTime, money, period, type Zone } from './ledger';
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

// Each column is one civil month. Zero sits on the centre line.
export function DotFlow({
  anchor,
  zone,
  accountIds,
  flip,
}: {
  anchor: string;
  zone: Zone;
  accountIds: string;
  flip: () => void;
}) {
  const flow = useFlow(anchor, zone, accountIds);
  const months = flow.data?.periods ?? [];
  const { width, fontScale } = useWindowDimensions();
  const accent = useContext(Accent);
  const vivid = accent === accents.vivid;
  const net = months.map((m) => m.netFlow);
  const dots = flowPaths(net);
  const focus = flowFocus(net);
  const last = months.at(-1);
  const tone = vivid ? '#6289FF' : accent.signal;
  return (
    <Tap
      feedback
      accessibilityRole="button"
      accessibilityLabel="Bandingkan enam bulan"
      accessibilityValue={last ? { text: monthName(last.periodStart) + ', ' + money(last.netFlow) } : undefined}
      accessibilityHint="Lihat selisih tiap bulan. Titik di atas garis berarti surplus, di bawah berarti defisit."
      onPress={flip}
      style={{
        flexGrow: 1,
        justifyContent: 'space-between',
        ...tileShape,
        backgroundColor: widgetTone('net-flow'),
        minHeight: 171,
        paddingTop: 18,
        gap: space.xs,
      }}
    >
      <View style={s.spread}>
        <T face="button" style={{ fontSize: 13, flexShrink: 1 }}>
          Tren 6 bulan
        </T>
        <ArrowUpRight size={16} color={colors.muted} />
      </View>
      {months.length > 0 && (
        <View style={{ alignItems: 'center' }}>
          <Svg width={width / fontScale < 380 ? 106 : 128} height={86} viewBox="0 -4 126 100">
            <Path d={matrixBacking(months.length)} fill="#FFFFFF" opacity={0.19} />
            {dots.map((d, i) =>
              d ? <Path key={i} d={d} opacity={[0.26, 0.65, 1][i]} fill={i === 2 ? '#F5FCFB' : '#CBDBD9'} /> : null,
            )}
            {focus && (
              <>
                <Circle cx={focus.x} cy={focus.y} r={10} fill={tone} opacity={0.14} />
                <Circle cx={focus.x} cy={focus.y} r={6} fill={tone} />
              </>
            )}
          </Svg>
        </View>
      )}
      <View style={{ alignItems: 'center', gap: 2 }}>
        <T face="caption" style={{ textAlign: 'center' }} tone={colors.muted}>
          {flow.isError
            ? 'Gagal memuat'
            : flow.isPending
              ? 'Memuat…'
              : last
                ? 'Bersih · ' + monthName(last.periodStart)
                : 'Belum ada data'}
        </T>
        {last && (
          <T face="button" style={{ fontSize: 15 }}>
            {last.netFlow > 0 ? '+' : ''}
            {money(last.netFlow)}
          </T>
        )}
      </View>
    </Tap>
  );
}

export function CompareMonths({
  anchor,
  zone,
  accountIds,
  active,
}: {
  anchor: string;
  zone: Zone;
  accountIds: string;
  active: boolean;
}) {
  const vivid = useContext(Accent) === accents.vivid;
  const { width, fontScale } = useWindowDimensions();
  const strip = useRef<ComponentRef<typeof ScrollView>>(null);
  const [index, choose] = useState(5);
  const [step, setStep] = useState(0);
  const flow = useFlow(anchor, zone, accountIds, active);
  const months = flow.data?.periods ?? [];
  const picked = months[index];
  const peak = Math.max(1, ...months.flatMap((row) => [row.income, row.expenses]));
  const compact = width < 360 || fontScale > 1.12;
  if (!picked)
    return (
      <View style={{ minHeight: 132, justifyContent: 'center' }}>
        <T tone={colors.text}>
          {flow.error?.message ?? (flow.isPending ? 'Memuat arus kas…' : 'Belum ada data bulan ini.')}
        </T>
      </View>
    );
  return (
    <View style={s.compact}>
      <View style={[s.spread, { flexWrap: 'wrap' }]}>
        <T tone={colors.text} face="caption">
          {monthName(picked.periodStart)} {picked.periodStart.slice(0, 4)} · {zone}
        </T>
        <T tone={colors.text} face="section" accessibilityLiveRegion="polite">
          {picked.netFlow > 0 ? '+' : ''}
          {money(picked.netFlow)}
        </T>
      </View>
      <ScrollView
        horizontal
        ref={strip}
        style={width < 352 ? { marginHorizontal: -space.md } : undefined}
        contentContainerStyle={{ flexGrow: 1, paddingBottom: space.sm }}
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
                paddingVertical: space.xs,
                borderRadius: radius.control,
                gap: space.xs,
              }}
            >
              <View
                style={{
                  flexDirection: 'row',
                  gap: space.xs,
                  alignItems: 'flex-end',
                  borderBottomWidth: 1,
                  borderColor: selected ? colors.muted : '#787878',
                }}
              >
                <MonthBar fraction={m.income / peak} tone={vivid ? ink.income : colors.paper} active={selected} />
                <MonthBar fraction={m.expenses / peak} tone={vivid ? ink.expense : colors.muted} active={selected} />
              </View>
              <T face="caption" tone={selected ? colors.paper : colors.muted}>
                {label}
              </T>
            </Tap>
          );
        })}
      </ScrollView>
      <View style={[s.spread, { flexWrap: 'wrap' }]}>
        <T face={compact ? 'caption' : 'button'} tone={vivid ? ink.income : colors.paper}>
          Masuk {money(picked.income)}
        </T>
        <T face={compact ? 'caption' : 'button'} tone={vivid ? ink.expense : colors.muted}>
          Keluar {money(picked.expenses)}
        </T>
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
