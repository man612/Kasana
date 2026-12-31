import { ArrowUpRight } from 'lucide-react-native';
import { useContext, useState } from 'react';
import { StyleSheet, View, useWindowDimensions } from 'react-native';
import Animated, { useAnimatedStyle, useReducedMotion, withTiming, Easing, FadeIn } from 'react-native-reanimated';
import Svg, { Circle, Path } from 'react-native-svg';

import { money } from './ledger';
import { share, dialPath, sliceAt } from './ring';
import { Accent, accents, colors, tileShape, widgetTone, space, s, T, Tap } from './ui';

type Slice = { id: string; name: string; amount: number; tone?: string };

export function CategoryDial({
  label,
  square,
  loading,
  total,
  slices,
  open,
}: {
  label: string;
  square?: number;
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
  const diameter = square ? Math.max(72, Math.min(104, square - 72)) : width >= 340 ? 116 : 100;
  // Keep edge taps on the dial, including the arc above the central 48 dp band.
  const overlap = square && current ? (diameter - square + 96) / 2 : 0;
  const inner = diameter < 84 ? 37 : 32;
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
      d: dialPath(start, part, inner),
      alpha: i === index || vivid ? 1 : 0.35,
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
          ? !active && (
              <Circle cx={50} cy={50} r={(46 + inner) / 2} fill="none" stroke={arcs[0].fill} strokeWidth={46 - inner} />
            )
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
        paddingVertical: 0,
        minHeight: square ?? (loading ? 146 : undefined),
        borderRadius: square ? 22 : 26,
        backgroundColor: widgetTone('spending-categories'),
        justifyContent: current ? 'space-between' : 'flex-start',
      }}
    >
      <Tap
        accessibilityRole="button"
        accessibilityLabel="Analisis pengeluaran"
        accessibilityValue={{ text: value }}
        feedback
        onPress={open}
        style={[
          s.spread,
          { minHeight: 48, paddingBottom: square ? space.md : 0, paddingHorizontal: square ? 0 : 4, gap: 2 },
        ]}
      >
        <T face={square ? 'tile' : 'section'} style={{ flexShrink: 1 }}>
          {square && current ? 'Kategori' : 'Pengeluaran'}
        </T>
        {wide && current && !square && (
          <T face="button" tone={colors.muted} style={{ marginLeft: 'auto', marginRight: 6, flexShrink: 1 }}>
            {money(total)}
          </T>
        )}
        <ArrowUpRight size={16} color={colors.muted} />
      </Tap>
      <View
        style={{
          flexDirection: wide ? 'row' : 'column',
          alignItems: 'center',
          gap: wide ? 12 : 0,
          marginTop: current ? (square ? -overlap - 5 : 0) : space.xs,
          paddingBottom: wide ? 12 : 0,
        }}
      >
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
            style={{
              alignItems: 'center',
              justifyContent: 'center',
              width: diameter,
              height: diameter,
              marginBottom: square ? 5 - overlap : 0,
              zIndex: 1,
            }}
          >
            <View
              pointerEvents="none"
              style={{
                position: 'absolute',
                width: diameter,
                height: diameter,
                top: 0,
              }}
            >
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
        {wide && current && !square ? (
          <View style={{ flex: 1, paddingRight: 4 }}>
            {slices
              .slice(0, index > 2 ? 2 : 3)
              .concat(index > 2 ? [current] : [])
              .map((item) => {
                const active = item.id === current.id;
                const tone = vivid ? item.tone : accent.signal;
                return (
                  <Tap
                    key={item.id}
                    feedback
                    accessibilityRole="button"
                    accessibilityLabel={item.name + ', ' + money(item.amount)}
                    accessibilityState={{ selected: active }}
                    onPress={() => (active ? open() : pick(item.id))}
                    style={{ minHeight: 52, justifyContent: 'center', gap: 2 }}
                  >
                    <View style={[s.row, { gap: 6 }]}>
                      <View style={{ width: 9, height: 9, borderRadius: 5, backgroundColor: tone }} />
                      <T
                        face={active ? 'button' : 'caption'}
                        tone={active ? colors.text : colors.muted}
                        style={{ flexShrink: 1 }}
                      >
                        {item.name}
                      </T>
                      {active && <ArrowUpRight size={15} color={colors.text} />}
                    </View>
                    <View style={{ marginLeft: 15, gap: 3 }}>
                      <T face="tile">{money(item.amount)}</T>
                      <View style={{ height: 4, borderRadius: 4, backgroundColor: colors.border, overflow: 'hidden' }}>
                        <View
                          style={{
                            height: 4,
                            borderRadius: 4,
                            width: `${(100 * item.amount) / total}%`,
                            backgroundColor: tone,
                          }}
                        />
                      </View>
                    </View>
                  </Tap>
                );
              })}
          </View>
        ) : (
          <Tap
            accessibilityRole="button"
            accessibilityLabel={current ? 'Rincian ' + current.name : label}
            feedback
            onPress={open}
            style={{
              minHeight: 48,
              paddingBottom: space.xs,
              justifyContent: 'center',
              alignItems: wide ? 'flex-start' : 'center',
              flexShrink: 1,
            }}
          >
            <Animated.View
              key={current?.id}
              entering={reduced ? undefined : FadeIn.duration(150)}
              style={{ alignItems: wide ? 'flex-start' : 'center', gap: 0 }}
            >
              <T face="caption" tone={colors.muted} style={{ textAlign: wide ? 'left' : 'center' }}>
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
        )}
      </View>
    </View>
  );
}
