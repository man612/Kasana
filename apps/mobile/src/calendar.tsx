import { ChevronLeft, ChevronRight } from 'lucide-react-native';
import { useState } from 'react';
import { View } from 'react-native';
import Animated, { FadeInDown, ReduceMotion } from 'react-native-reanimated';

import { calendarDays, localTime, period, type Zone, type Entry } from './ledger';
import { Tap, Button, Card, T, s, colors, radius, space } from './ui';

export function MonthNav({
  first,
  offset,
  move,
  future = false,
  compact = false,
}: {
  first: string;
  offset: number;
  move: (n: number) => void;
  future?: boolean;
  compact?: boolean;
}) {
  const label = new Date(first).toLocaleString('id-ID', {
    month: compact ? 'short' : 'long',
    year: 'numeric',
    timeZone: 'UTC',
  });
  return (
    <View style={s.spread}>
      <Animated.View key={first} style={s.grow} entering={FadeInDown.duration(150).reduceMotion(ReduceMotion.System)}>
        <T face="section">{label}</T>
      </Animated.View>
      <View style={[s.row, { gap: 0, backgroundColor: colors.panel, borderRadius: radius.round }]}>
        <Button
          title="Bulan sebelumnya"
          icon={ChevronLeft}
          iconOnly
          variant="link"
          disabled={first.slice(0, 7) <= '2000-01'}
          onPress={() => move(offset - 1)}
        />
        <Button
          title="Bulan sesudahnya"
          icon={ChevronRight}
          iconOnly
          variant="link"
          disabled={!future && offset === 0}
          onPress={() => move(offset + 1)}
        />
      </View>
    </View>
  );
}

export function Calendar({
  zone,
  rows,
  dueDates,
  day,
  choose,
}: {
  zone: Zone;
  rows: Entry[];
  dueDates: string[];
  day: string;
  choose: (date: string) => void;
}) {
  const [offset, move] = useState(0);
  const now = new Date().toISOString();
  const today = localTime(now, zone).slice(0, 10);
  const first = localTime(period(now, zone, offset).from, zone);
  const slots = calendarDays(first);
  const marked = new Set(rows.map((r) => localTime(r.time, zone).slice(0, 10)));
  const bills = new Set(dueDates);
  return (
    <Card style={{ gap: space.sm }}>
      <MonthNav
        first={first}
        offset={offset}
        move={(n) => {
          move(n);
          choose('');
        }}
        future
      />
      <View style={{ flexDirection: 'row' }}>
        {['Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab', 'Min'].map((d) => (
          <T key={d} style={[s.grow, { textAlign: 'center' }]} face="caption" tone={colors.muted}>
            {d}
          </T>
        ))}
      </View>
      {slots.map((week, i) => (
        <View key={i} style={{ flexDirection: 'row' }}>
          {week.map((date, j) => {
            if (!date) return <View key={j} style={s.grow} />;
            const active = day === date;
            const hasPlan = marked.has(date);
            const hasBill = bills.has(date);
            return (
              <Tap
                feedback
                key={date}
                accessibilityLabel={date + (hasPlan ? ', ada jadwal' : '') + (hasBill ? ', ada tagihan' : '')}
                accessibilityRole="button"
                accessibilityState={{ selected: active }}
                style={[
                  s.grow,
                  {
                    minHeight: 44,
                    alignItems: 'center',
                    justifyContent: 'center',
                    borderRadius: radius.control,
                    backgroundColor: active ? colors.accent : today === date ? colors.raised : undefined,
                  },
                ]}
                onPress={() => choose(active ? '' : date)}
              >
                <T tone={active ? colors.ink : date === today ? colors.accent : colors.text}>
                  {Number(date.slice(-2))}
                </T>
                <View
                  style={{
                    width: space.xs,
                    height: space.xs,
                    borderRadius: radius.round,
                    backgroundColor: hasPlan || hasBill ? (active ? colors.ink : colors.accent) : 'transparent',
                  }}
                />
              </Tap>
            );
          })}
        </View>
      ))}
      <View style={s.spread}>
        <T face="caption" tone={colors.muted}>
          {day || (bills.size ? 'Jadwal dan tagihan' : 'Titik menandai jadwal')}
        </T>
        {(!!day || offset !== 0) && (
          <Button
            title="Semua jadwal"
            variant="link"
            onPress={() => {
              move(0);
              choose('');
            }}
          />
        )}
      </View>
    </Card>
  );
}
