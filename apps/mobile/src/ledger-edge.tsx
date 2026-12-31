import { ArrowUpRight } from 'lucide-react-native';
import { useContext, useState } from 'react';
import { StyleSheet, View, useWindowDimensions } from 'react-native';
import Animated, { useAnimatedStyle, useReducedMotion, withTiming, Easing, FadeIn } from 'react-native-reanimated';
import Svg, { Circle, Path } from 'react-native-svg';

import { money } from './ledger';
import { share, dialPath, sliceAt } from './ring';
import { Accent, accents, colors, tileShape, widgetTone, s, T, Tap } from './ui';

type Slice = { id: string; name: string; amount: number; tone?: string };

export function CategoryDial({
  label,
  loading,
  total,
  slices,
  open,
}: {
  label: string;
  loading: boolean;
  total: number;
  slices: Slice[];
  open: () => void;
}) {
  const accent = useContext(Accent);
  const vivid = accent === accents.vivid;
  const { fontScale } = useWindowDimensions();
  const [width, setWidth] = useState(0);
  const wide = width / fontScale > 232;
  const [selected, pick] = useState<string>();
  const index = Math.max(
    0,
    slices.findIndex((item) => item.id === selected),
  );
  const current = slices[index];
  const text = share(current?.amount ?? 0, total);
  const reduced = useReducedMotion();
  const diameter = width && width < 155 ? 88 : 96;
  const values = slices.map((x) => x.amount);
  let sum = 0;
  const arcs = slices.map((item, i) => {
    const start = sum / total;
    sum += item.amount;
    const part = item.amount / total;
    return {
      id: item.id,
      fill: vivid ? item.tone : accent.signal,
      angle: (start + part / 2) * Math.PI * 2,
      d: dialPath(start, part),
      alpha: i === index ? 1 : vivid ? 0.9 : 0.35,
    };
  });
  const angle = arcs[index]?.angle ?? 0;
  const lift = useAnimatedStyle(() => {
    const config = { duration: reduced ? 0 : 250, easing: Easing.bezier(0.22, 1, 0.36, 1) };
    return {
      transform: [
        { translateX: withTiming(Math.sin(angle) * 3, config) },
        { translateY: withTiming(-Math.cos(angle) * 3, config) },
      ],
    };
  });
  function choose(n: number) {
    pick(slices[(n + slices.length) % slices.length]?.id);
  }
  const value = current ? current.name + ', ' + text + ', ' + money(current.amount) : label;
  function layer(active: boolean) {
    return (
      <Svg width={diameter} height={diameter} viewBox="0 0 100 100">
        {arcs.length === 1
          ? !active && <Circle cx={50} cy={50} r={38.5} fill="none" stroke={arcs[0].fill} strokeWidth={15} />
          : arcs.map((a, i) =>
              active === (index === i) ? <Path key={a.id} fill={a.fill} opacity={a.alpha} d={a.d} /> : null,
            )}
      </Svg>
    );
  }
  return (
    <View
      onLayout={(e) => setWidth(e.nativeEvent.layout.width)}
      style={{
        ...tileShape,
        flexGrow: 1,
        paddingHorizontal: width < 155 ? 11 : 14,
        paddingVertical: 7,
        minHeight: !wide && loading ? diameter + 103 : undefined,
        backgroundColor: widgetTone('spending-categories'),
        justifyContent: 'space-between',
      }}
    >
      <Tap
        accessibilityRole="button"
        accessibilityLabel="Analisis pengeluaran"
        accessibilityValue={{ text: value }}
        feedback
        onPress={open}
        style={[s.spread, { minHeight: 48, marginTop: -7, gap: 2 }]}
      >
        <T face="button" style={{ fontSize: 13, flexShrink: 1 }}>
          {current ? 'Kategori' : 'Pengeluaran'}
        </T>
        <ArrowUpRight size={16} color={colors.muted} />
      </Tap>
      <View style={{ flexDirection: wide ? 'row' : 'column', alignItems: 'center', gap: wide ? 18 : 0 }}>
        {current && (
          <Tap
            feedback
            accessibilityRole={slices.length > 1 ? 'adjustable' : 'button'}
            accessibilityLabel="Porsi kategori"
            accessibilityValue={{ text: value }}
            accessibilityHint={
              slices.length > 1
                ? 'Pilih irisan atau ketuk tengah untuk kategori berikutnya'
                : 'Buka analisis pengeluaran'
            }
            accessibilityActions={slices.length > 1 ? [{ name: 'increment' }, { name: 'decrement' }] : []}
            onAccessibilityAction={(e) => choose(index + (e.nativeEvent.actionName === 'increment' ? 1 : -1))}
            onPress={(e) => {
              if (slices.length < 2) {
                open();
                return;
              }
              const { locationX, locationY } = e.nativeEvent;
              const n = sliceAt(values, (100 * locationX) / diameter, (100 * locationY) / diameter);
              choose(n < 0 ? index + 1 : n);
            }}
            style={{ alignItems: 'center', justifyContent: 'center', width: diameter, height: diameter }}
          >
            <View pointerEvents="none" style={StyleSheet.absoluteFill}>
              {layer(false)}
              {arcs.length > 1 && <Animated.View style={[StyleSheet.absoluteFill, lift]}>{layer(true)}</Animated.View>}
            </View>
            {fontScale <= 1.25 && (
              <T pointerEvents="none" face="button" style={{ fontSize: text.length > 3 ? 14 : 17 }}>
                {text}
              </T>
            )}
          </Tap>
        )}
        <Tap
          accessibilityRole="button"
          accessibilityLabel={current ? 'Rincian ' + current.name : label}
          feedback
          onPress={open}
          style={{ minHeight: 48, justifyContent: 'center', alignItems: wide ? 'flex-start' : 'center', flexShrink: 1 }}
        >
          <Animated.View
            key={current?.id}
            entering={reduced ? undefined : FadeIn.duration(150)}
            style={{ alignItems: wide ? 'flex-start' : 'center', gap: 1 }}
          >
            <T face="caption" style={{ textAlign: wide ? 'left' : 'center' }}>
              {current?.name ?? label}
            </T>
            {current && (
              <T face="button" style={{ fontSize: 15 }}>
                {fontScale > 1.25 ? text + ' · ' : ''}
                {money(current.amount)}
              </T>
            )}
          </Animated.View>
        </Tap>
      </View>
    </View>
  );
}
