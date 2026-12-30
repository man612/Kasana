import { ArrowUpRight } from 'lucide-react-native';
import { useContext } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, { FadeIn, ReduceMotion } from 'react-native-reanimated';
import Svg, { Circle, Path } from 'react-native-svg';

import { share } from './ring';
import { Accent, colors, motion, s, space, T, Tap } from './ui';

// Fifty divisions on a half circle. The pin uses the unrounded fraction.
function point(r: number, f: number) {
  const a = Math.PI * f;
  return { x: 80 - r * Math.cos(a), y: 79 - r * Math.sin(a) };
}
const scale = Array.from({ length: 51 }, (_, i) => {
  const a = point(i % 5 === 0 ? 51 : 56, i / 50),
    b = point(71, i / 50);
  return 'M' + a.x + ' ' + a.y + 'L' + b.x + ' ' + b.y;
});
export function CategoryDial({
  label,
  amount,
  total,
  open,
}: {
  label: string;
  amount: number;
  total: number;
  open: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const accent = useContext(Accent);
  const small = width / fontScale < 375;
  const fraction = total > 0 ? amount / total : 0;
  const cut = Math.round(fraction * 50);
  const pin = point(65, fraction);
  const text = share(amount, total);
  return (
    <Tap
      accessibilityRole="button"
      accessibilityLabel="Analisis pengeluaran"
      accessibilityValue={{ text: total > 0 ? label + ', ' + text : label }}
      feedback
      onPress={open}
      style={{
        flexGrow: 1,
        borderRadius: 26,
        backgroundColor: colors.accent,
        paddingHorizontal: space.md,
        paddingVertical: space.md,
        gap: space.xs,
        justifyContent: 'space-between',
      }}
    >
      <View style={[s.spread, { gap: 2 }]}>
        <T face="button" style={{ fontSize: 13, flexShrink: 1 }} tone={colors.ink}>
          {small ? 'Pengeluaran' : 'Analisis pengeluaran'}
        </T>
        <ArrowUpRight color={colors.ink} size={17} />
      </View>
      {total > 0 && (
        <Animated.View
          entering={FadeIn.duration(motion.duration).reduceMotion(ReduceMotion.System)}
          style={{ alignItems: 'center', justifyContent: 'flex-end' }}
        >
          <Svg width="100%" height={small ? 60 : 76} viewBox="0 0 160 84">
            <Path d={scale.join('')} stroke="#C7C7C7" strokeWidth={2.4} strokeLinecap="round" />
            {cut > 0 && (
              <Path d={scale.slice(0, cut + 1).join('')} stroke={colors.ink} strokeWidth={2.6} strokeLinecap="round" />
            )}
            <Circle cx={pin.x} cy={pin.y} r={7.6} fill={accent.pin} stroke={colors.accent} strokeWidth={2.4} />
          </Svg>
          <T
            face="title"
            tone={colors.ink}
            style={{
              position: fontScale > 1.18 ? 'relative' : 'absolute',
              fontSize: small || text.length > 3 ? 19 : 24,
            }}
          >
            {text}
          </T>
        </Animated.View>
      )}
      <T face="caption" tone={colors.ink} numberOfLines={2} style={{ textAlign: 'center' }}>
        {label}
      </T>
    </Tap>
  );
}
