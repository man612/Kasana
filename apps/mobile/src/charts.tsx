import { Check, type LucideIcon } from 'lucide-react-native';
import { type ReactNode, useState } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, { FadeIn } from 'react-native-reanimated';
import Svg, { Circle, Path } from 'react-native-svg';

import { money, type MonthlyBalance } from './ledger';
import { sliceAt, share, dialPath } from './ring';
import { Amount, Progress, Tap, space, sizes, colors, motion, s, T } from './ui';

const hues = [colors.paper, '#969696', '#D1D1D1', '#777777', '#B9B9B9'];
export const seriesColor = (index: number) => hues[index % hues.length];
// Always pair the chart with exact text. No arcs, paths or inferred proportions when masked.
export function Breakdown({
  values,
  label,
  amount,
  hidden,
  selection,
  tones,
}: {
  tones?: (string | undefined)[];
  values: number[];
  label: string;
  amount: string;
  hidden: boolean;
  selection?: { index: number; select: (index: number) => void };
}) {
  const { width, fontScale } = useWindowDimensions();
  const stacked = selection
    ? width / fontScale < 320 || amount.length > 11
    : width / fontScale < 365 || amount.length > 10;
  const index = selection?.index ?? -1;
  const sum = values.reduce((acc, v) => acc + v, 0);
  let offset = 0;
  const circumference = 2 * Math.PI * 45;
  return (
    <View style={stacked ? { gap: space.sm, alignItems: 'center' } : s.row}>
      {!hidden && sum > 0 && values.every((v) => v >= 0) && (
        <Animated.View entering={FadeIn.duration(motion.duration)}>
          <View pointerEvents="none">
            <Svg width={100} height={100} viewBox="0 0 100 100">
              {values.map((v, i) => {
                if (selection && values.length > 1) {
                  const start = offset;
                  offset += v / sum;
                  return (
                    <Path
                      key={i}
                      d={dialPath(start, v / sum, i === index ? 29 : 34)}
                      fill={tones?.[i] ?? seriesColor(i)}
                    />
                  );
                }
                const length = (circumference * v) / sum;
                const start = offset;
                offset += length;
                return v > 0 ? (
                  <Circle
                    key={i}
                    cx={50}
                    cy={50}
                    r={45}
                    fill="none"
                    stroke={tones?.[i] ?? seriesColor(i)}
                    strokeOpacity={index < 0 || index === i ? 1 : 0.3}
                    strokeWidth={index < 0 || index === i ? 9 : 5}
                    strokeDasharray={[length, Math.max(0, circumference - length)]}
                    strokeDashoffset={-start}
                    transform="rotate(-90 50 50)"
                  />
                ) : null;
              })}
            </Svg>
          </View>
          {selection && (
            <Tap
              feedback
              accessibilityRole="button"
              accessibilityLabel={index < 0 ? 'Sorot kategori terbesar' : 'Lihat semua kategori'}
              onPress={({ nativeEvent: e }) => {
                // TalkBack and keyboard activation don't always supply touch coordinates.
                // RN Web forwards a DOM click. RN Android gives local responder coordinates.
                const x = 'offsetX' in e && typeof e.offsetX === 'number' ? e.offsetX : e.locationX;
                const y = 'offsetY' in e && typeof e.offsetY === 'number' ? e.offsetY : e.locationY;
                const hit = sliceAt(values, x, y);
                selection.select(hit < 0 && index < 0 ? 0 : hit === index ? -1 : hit);
              }}
              style={{ position: 'absolute', width: 100, height: 100, alignItems: 'center', justifyContent: 'center' }}
            >
              <T pointerEvents="none" face="button" tone={index < 0 ? colors.muted : colors.paper}>
                {index < 0 ? 'Semua' : share(values[index], sum)}
              </T>
            </Tap>
          )}
        </Animated.View>
      )}
      <View style={[stacked ? { width: '100%', alignItems: 'center' } : s.grow, s.compact]}>
        <T face={selection ? 'button' : 'caption'} tone={colors.muted}>
          {label}
        </T>
        {selection && !stacked ? (
          <T face="title" numberOfLines={1} adjustsFontSizeToFit style={{ fontSize: width < 365 ? 20 : 25 }}>
            {amount}
          </T>
        ) : (
          <Amount value={amount} large center={stacked} />
        )}
      </View>
    </View>
  );
}
type Slice = { tone?: string; id: string; name: string; amount: number; icon: LucideIcon };
export function Spending({
  rows,
  hidden,
  filter,
  income,
  ready,
}: {
  rows: Slice[];
  hidden: boolean;
  filter: ReactNode;
  income: boolean;
  ready: boolean;
}) {
  const [focus, choose] = useState<string>();
  const index = hidden ? -1 : rows.findIndex((row) => row.id === focus);
  const selected = rows[index];
  const total = rows.reduce((sum, row) => sum + row.amount, 0);
  const top = rows[0];
  return (
    <>
      {ready && (
        <Breakdown
          label={selected?.name ?? (income ? 'Pemasukan' : 'Pengeluaran bersih')}
          amount={hidden ? '••••••' : money(selected?.amount ?? total)}
          hidden={hidden}
          tones={rows.map((r) => r.tone)}
          values={rows.map((row) => row.amount)}
          selection={{ index, select: (i) => choose(rows[i]?.id) }}
        />
      )}
      {filter}
      {!hidden && top && (
        <T accessibilityLiveRegion="polite" tone={colors.muted} style={{ fontSize: 14, textAlign: 'center' }}>
          {selected
            ? selected.name + ' · ' + share(selected.amount, total) + ' dari ' + money(total)
            : 'Porsi terbesar · ' + top.name + ' (' + share(top.amount, total) + ')'}
        </T>
      )}
      {ready && !rows.length && <T>Belum ada {income ? 'pemasukan' : 'pengeluaran'} di bulan ini.</T>}
      {!!rows.length && (
        <View style={{ backgroundColor: colors.raised, borderRadius: 20 }}>
          {rows.map((row, i) => {
            const active = i === index;
            const tone = row.tone ?? seriesColor(i);
            const Icon = row.icon;
            if (hidden)
              return (
                <View key={row.id} style={[s.spread, { padding: space.md }]}>
                  <T style={{ flexShrink: 1 }}>{row.name}</T>
                  <T>••••••</T>
                </View>
              );
            return (
              <Tap
                key={row.id}
                feedback
                accessibilityRole="button"
                accessibilityState={{ selected: active }}
                accessibilityLabel={
                  (active ? 'Lepas sorotan ' : 'Sorot ') +
                  row.name +
                  ', ' +
                  money(row.amount) +
                  ', ' +
                  share(row.amount, total)
                }
                onPress={() => choose(active ? undefined : row.id)}
                style={[
                  s.row,
                  {
                    minHeight: sizes.touch,
                    paddingHorizontal: space.md,
                    paddingVertical: space.sm,
                    gap: space.sm,
                    borderRadius: 18,
                    backgroundColor: active ? colors.border : 'transparent',
                  },
                ]}
              >
                <View style={[s.icon, { width: 36, height: 36, backgroundColor: active ? colors.paper : tone + '26' }]}>
                  {active ? <Check color={colors.ink} size={20} /> : <Icon color={colors.paper} size={19} />}
                </View>
                <View style={[s.grow, { gap: space.xs }]}>
                  <View style={[s.spread, { flexWrap: 'wrap', gap: space.xs }]}>
                    <T face="button" style={{ flexShrink: 1 }}>
                      {row.name}
                    </T>
                    <T tone={colors.muted} face="tile">
                      {share(row.amount, total)}
                    </T>
                  </View>
                  <Progress fraction={row.amount / total} tone={tone} />
                  <T face="body">{money(row.amount)}</T>
                </View>
              </Tap>
            );
          })}
        </View>
      )}
      {!income && (
        <T face="caption" tone={colors.muted}>
          Pengembalian dana mengurangi pengeluaran pada bulan asalnya. Transfer dan jadwal yang belum dibayar tidak
          dihitung.
        </T>
      )}
    </>
  );
}
export function HistoryLine({ report }: { report: MonthlyBalance }) {
  if (!report.days.length) return null;
  const balances = [report.opening, ...report.days.map((d) => d.balance)];
  const min = Math.min(...balances),
    max = Math.max(...balances);
  const y = (v: number) => (min === max ? 38 : 70 - ((v - min) * 64) / (max - min));
  const points = [...report.days].reverse();
  const lastDay = Number(points[points.length - 1].day.slice(8, 10));
  if (!lastDay) return null;
  const path =
    'M0 ' +
    y(report.opening) +
    points.map((d) => ' H' + (Number(d.day.slice(8, 10)) / lastDay) * 300 + ' V' + y(d.balance)).join('');
  return (
    <Svg width="100%" height={76} viewBox="0 0 304 76" preserveAspectRatio="none">
      <Path d={path + ' V76 H0Z'} fill={colors.accent} opacity={0.08} />
      <Path d={path} stroke={colors.accent} strokeWidth={2} fill="none" />
      <Circle cx={300} cy={y(report.days[0].balance)} r={3} fill={colors.accent} />
    </Svg>
  );
}
