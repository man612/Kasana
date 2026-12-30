import { View } from 'react-native';
import Animated, { FadeIn } from 'react-native-reanimated';
import Svg, { Circle, Path } from 'react-native-svg';

import { type MonthlyBalance } from './ledger';
import { Amount, colors, motion, s, T } from './ui';

const hues = [colors.expense, colors.accent, colors.lavender, colors.mint, colors.muted];
export const seriesColor = (index: number) => hues[index % hues.length];
// Always pair the chart with exact text. No arcs, paths or inferred proportions when masked.
export function Breakdown({
  values,
  label,
  amount,
  hidden,
}: {
  values: number[];
  label: string;
  amount: string;
  hidden: boolean;
}) {
  const sum = values.reduce((acc, v) => acc + v, 0);
  let offset = 0;
  const circumference = 2 * Math.PI * 45;
  return (
    <View style={s.row}>
      {!hidden && sum > 0 && values.every((v) => v >= 0) && (
        <Animated.View entering={FadeIn.duration(motion.duration)} pointerEvents="none">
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
                  stroke={seriesColor(i)}
                  strokeWidth={9}
                  strokeDasharray={[length, Math.max(0, circumference - length)]}
                  strokeDashoffset={-start}
                  transform="rotate(-90 50 50)"
                />
              ) : null;
            })}
          </Svg>
        </Animated.View>
      )}
      <View style={[s.grow, s.compact]}>
        <T face="caption" tone={colors.muted}>
          {label}
        </T>
        <Amount value={amount} large />
      </View>
    </View>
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
