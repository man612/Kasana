import { ArrowUpRight, ChartPie } from 'lucide-react-native';
import { useContext, useState } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Svg, { Circle } from 'react-native-svg';

import { money } from './ledger';
import { share } from './ring';
import { Accent, accents, colors, s, T, Tap } from './ui';

export function CategoryDial({
  label,
  amount,
  total,
  slices,
  open,
}: {
  label: string;
  amount: number;
  total: number;
  slices: { id: string; amount: number; tone?: string }[];
  open: () => void;
}) {
  const accent = useContext(Accent);
  const vivid = accent === accents.vivid;
  const { fontScale } = useWindowDimensions();
  const [width, setWidth] = useState(0);
  const wide = width / fontScale > 232;
  const text = share(amount, total);
  const hue = vivid ? (slices[0]?.tone ?? '#8ABDF8') : accent.signal;
  const perim = 2 * Math.PI * 42;
  let offset = 0;
  const dial =
    total > 0 ? (
      <View style={{ alignItems: 'center', justifyContent: 'center' }}>
        <Svg width={82} height={82} viewBox="0 0 100 100">
          {slices.map((slice, i) => {
            const len = (perim * slice.amount) / total;
            const start = offset;
            offset += len;
            const gap = slices.length > 1 ? Math.min(4, len * 0.08) : 0;
            return (
              <Circle
                key={slice.id}
                cx={50}
                cy={50}
                r={42}
                fill="none"
                stroke={vivid ? (slice.tone ?? '#56677F') : accent.signal}
                strokeOpacity={vivid || !i ? 1 : 0.28}
                strokeWidth={i === 0 ? 13 : 10}
                strokeDasharray={[len - gap, perim - len + gap]}
                strokeDashoffset={-start - gap / 2}
                transform="rotate(-90 50 50)"
              />
            );
          })}
        </Svg>
        <T
          face="button"
          style={{ position: fontScale <= 1.16 ? 'absolute' : 'relative', fontSize: text.length > 3 ? 15 : 17 }}
        >
          {text}
        </T>
      </View>
    ) : null;
  return (
    <Tap
      onLayout={(e) => setWidth(e.nativeEvent.layout.width)}
      accessibilityRole="button"
      accessibilityLabel="Analisis pengeluaran"
      accessibilityValue={{ text: total > 0 ? label + ', ' + text + ', ' + money(amount) : label }}
      feedback
      onPress={open}
      style={{
        flexGrow: 1,
        borderRadius: 23,
        padding: 15,
        gap: 9,
        backgroundColor: vivid ? '#142135' : accent === accents.blue ? '#10233a' : '#212126',
        boxShadow: 'inset 0 1px 1px #ffffff17',
        justifyContent: 'space-between',
      }}
    >
      <View style={[s.spread, { gap: 4 }]}>
        <View style={[s.row, { gap: 6, flexShrink: 1 }]}>
          <ChartPie size={16} color={hue} />
          <T face="button" style={{ fontSize: 13, flexShrink: 1 }}>
            {total ? 'Terbesar' : 'Pengeluaran'}
          </T>
        </View>
        <ArrowUpRight size={16} color={colors.muted} />
      </View>
      <View style={{ alignItems: 'center', flexDirection: wide ? 'row' : 'column', gap: wide ? 16 : 7 }}>
        {dial}
        <View style={{ alignItems: wide ? 'flex-start' : 'center', gap: 2, flexShrink: 1 }}>
          <T face="button" style={{ fontSize: 13, textAlign: wide ? 'left' : 'center' }}>
            {label}
          </T>
          {total > 0 && (
            <T face="button" tone={hue} style={{ fontSize: 14 }}>
              {money(amount)}
            </T>
          )}
        </View>
      </View>
    </Tap>
  );
}
