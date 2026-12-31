import { useState } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, { FadeIn } from 'react-native-reanimated';
import Svg, { Circle, Path } from 'react-native-svg';

import { money, type MonthlyBalance } from './ledger';
import { sliceAt, share } from './ring';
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
  const stacked = width / fontScale < 365 || amount.length > 10;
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
              <T
                pointerEvents="none"
                face="button"
                tone={index < 0 ? colors.muted : (tones?.[index] ?? seriesColor(index))}
              >
                {index < 0 ? 'Semua' : share(values[index], sum)}
              </T>
            </Tap>
          )}
        </Animated.View>
      )}
      <View style={[stacked ? { width: '100%', alignItems: 'center' } : s.grow, s.compact]}>
        <T face="caption" tone={colors.muted}>
          {label}
        </T>
        <Amount value={amount} large center={stacked} />
      </View>
    </View>
  );
}
type Slice = { tone?: string; id: string; name: string; amount: number };
export function Spending({ rows, hidden }: { rows: Slice[]; hidden: boolean }) {
  const [focus, choose] = useState<string>();
  const index = hidden ? -1 : rows.findIndex((row) => row.id === focus);
  const selected = rows[index];
  const total = rows.reduce((sum, row) => sum + row.amount, 0);
  const top = rows[0];
  return (
    <>
      <Breakdown
        label={selected?.name ?? 'Pengeluaran bersih'}
        amount={hidden ? '••••••' : money(selected?.amount ?? total)}
        hidden={hidden}
        tones={rows.map((r) => r.tone)}
        values={rows.map((row) => row.amount)}
        selection={{ index, select: (i) => choose(rows[i]?.id) }}
      />
      {!hidden && top && (
        <T accessibilityLiveRegion="polite" tone={colors.muted}>
          {selected
            ? selected.name + ' · ' + share(selected.amount, total) + ' dari ' + money(total)
            : 'Porsi terbesar · ' + top.name + ' (' + share(top.amount, total) + ')'}
        </T>
      )}
      {!rows.length && <T>Belum ada pengeluaran di bulan ini.</T>}
      {rows.map((row, i) => {
        const active = i === index;
        const tone = row.tone ?? seriesColor(i);
        const label = (
          <View style={[s.spread, { flexWrap: 'wrap' }]}>
            <T style={{ flexShrink: 1 }} tone={active ? tone : colors.text}>
              {row.name}
            </T>
            <T face="button">{hidden ? '••••••' : money(row.amount)}</T>
          </View>
        );
        if (hidden) return <View key={row.id}>{label}</View>;
        return (
          <Tap
            key={row.id}
            feedback
            accessibilityRole="button"
            accessibilityLabel={
              (active ? 'Lepas sorotan ' : 'Sorot ') +
              row.name +
              ', ' +
              money(row.amount) +
              ', ' +
              share(row.amount, total)
            }
            onPress={() => choose(active ? undefined : row.id)}
            style={[s.compact, { minHeight: sizes.touch, justifyContent: 'center' }]}
          >
            {label}
            <View style={s.row}>
              <View style={s.grow}>
                <Progress fraction={row.amount / total} tone={tone} />
              </View>
              <T face="caption" tone={active ? tone : colors.muted}>
                {share(row.amount, total)}
              </T>
            </View>
          </Tap>
        );
      })}
      <T face="caption" tone={colors.muted}>
        Pengembalian dana mengurangi pengeluaran pada bulan asalnya. Transfer dan jadwal yang belum dibayar tidak
        dihitung.
      </T>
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
