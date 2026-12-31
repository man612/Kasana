import { Check, ChevronDown, ChevronLeft, ChevronRight } from 'lucide-react-native';
import { useState } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, {
  FadeInDown,
  useAnimatedStyle,
  useSharedValue,
  withTiming,
  useReducedMotion,
  ReduceMotion,
} from 'react-native-reanimated';

import { PeriodStroke } from './kinetik-ledger';
import { calendarDays, localTime, period, type Zone, type Entry } from './ledger';
import { accents, Sheet, dashboardBlue, Tap, Button, Card, T, s, colors, radius, space } from './ui';

export function MonthNav({
  first,
  offset,
  move,
  future = false,
  compact = false,
  dashboard = false,
  noEarlier = false,
}: {
  first: string;
  offset: number;
  move: (n: number) => void;
  future?: boolean;
  compact?: boolean;
  dashboard?: boolean;
  noEarlier?: boolean;
}) {
  const label = new Date(first).toLocaleString('id-ID', {
    month: compact ? 'short' : 'long',
    year: 'numeric',
    timeZone: 'UTC',
  });
  const [year, showYear] = useState<number>();
  const direction = useSharedValue(0);
  const slide = useAnimatedStyle(() => ({
    opacity: 1 - Math.abs(direction.value) * 0.6,
    transform: [{ translateX: direction.value * 12 }],
  }));
  const monthNumber = Number(first.slice(0, 4)) * 12 + Number(first.slice(5, 7)) - 1;
  const present = monthNumber - offset;
  const reduced = useReducedMotion();
  const go = (to: number) => {
    if (!reduced && to !== offset) {
      direction.value = to < offset ? -1 : 1;
      direction.value = withTiming(0, { duration: 190 });
    }
    showYear(undefined);
    move(to);
  };
  if (dashboard) {
    return (
      <>
        <View style={[s.spread, { paddingLeft: space.sm, minHeight: 48 }]}>
          <Tap
            accessibilityRole="button"
            accessibilityLabel={'Pilih bulan, ' + label}
            feedback
            onPress={() => showYear(Math.floor(monthNumber / 12))}
            style={[s.grow, s.row, { minHeight: 48, gap: space.xs }]}
          >
            <Animated.View style={[s.row, { flexShrink: 1, gap: space.xs }, slide]}>
              <View style={{ flexShrink: 1 }}>
                <T face="section" style={{ flexShrink: 1 }} accessibilityLiveRegion="polite">
                  {label}
                </T>
                <PeriodStroke key={monthNumber} />
              </View>
              <ChevronDown color={colors.muted} size={17} />
            </Animated.View>
          </Tap>
          <View style={[s.row, { gap: 0, backgroundColor: colors.panel, borderRadius: radius.round }]}>
            {[-1, 1].map((delta) => {
              const Icon = delta < 0 ? ChevronLeft : ChevronRight;
              const disabled = delta < 0 ? monthNumber <= 2000 * 12 : offset >= 0;
              return (
                <Tap
                  key={delta}
                  feedback
                  accessibilityRole="button"
                  disabled={disabled}
                  accessibilityState={{ disabled }}
                  accessibilityLabel={delta < 0 ? 'Bulan sebelumnya' : 'Bulan sesudahnya'}
                  onPress={() => go(offset + delta)}
                  style={s.touch}
                >
                  <View
                    style={{
                      width: 36,
                      height: 36,
                      borderRadius: 18,
                      alignItems: 'center',
                      justifyContent: 'center',
                      backgroundColor: disabled ? colors.panel : colors.paper,
                    }}
                  >
                    <Icon size={19} color={disabled ? colors.text : colors.ink} />
                  </View>
                </Tap>
              );
            })}
          </View>
        </View>
        {year !== undefined && (
          <Sheet title="Pilih bulan" close={() => showYear(undefined)} companion={false}>
            <View style={s.spread}>
              <Button
                iconOnly
                icon={ChevronLeft}
                variant="soft"
                title="Tahun sebelumnya"
                disabled={year <= 2000}
                onPress={() => showYear(year - 1)}
              />
              <T face="section">{year}</T>
              <Button
                iconOnly
                icon={ChevronRight}
                variant="soft"
                title="Tahun sesudahnya"
                disabled={year >= Math.floor(present / 12)}
                onPress={() => showYear(year + 1)}
              />
            </View>
            <Animated.View
              key={year}
              entering={reduced ? undefined : FadeInDown.duration(160)}
              style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.sm }}
            >
              {Array.from({ length: 12 }, (_, i) => {
                const n = year * 12 + i;
                const date = new Date(Date.UTC(year, i, 1));
                const active = n === monthNumber;
                const disabled = n > present;
                return (
                  <Tap
                    key={n}
                    disabled={disabled}
                    accessibilityState={{ selected: active, disabled }}
                    accessibilityRole="button"
                    accessibilityLabel={date.toLocaleString('id-ID', {
                      month: 'long',
                      year: 'numeric',
                      timeZone: 'UTC',
                    })}
                    feedback
                    onPress={() => go(n - present)}
                    style={[
                      s.touch,
                      {
                        flexBasis: '29%',
                        flexGrow: 1,
                        borderRadius: radius.round,
                        backgroundColor: active ? dashboardBlue : colors.raised,
                      },
                    ]}
                  >
                    {active && <Check size={16} color={colors.paper} />}
                    <T face="button" tone={colors.paper}>
                      {date.toLocaleString('id-ID', { month: 'short', timeZone: 'UTC' })}
                    </T>
                  </Tap>
                );
              })}
            </Animated.View>
            <Button title="Bulan ini" onPress={() => go(0)} />
          </Sheet>
        )}
      </>
    );
  }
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
          disabled={noEarlier || first.slice(0, 7) <= '2000-01'}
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

const weekdays = ['Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab', 'Min'];
function localDateLabel(iso: string) {
  return new Date(iso + 'T00:00:00Z').toLocaleDateString('id-ID', {
    weekday: 'long',
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  });
}

export function Calendar({
  zone,
  rows,
  dueDates,
  day,
  choose,
  mode = 'schedule',
}: {
  zone: Zone;
  rows: Entry[];
  dueDates: string[];
  day: string;
  choose: (date: string) => void;
  mode?: 'plan' | 'post' | 'schedule';
}) {
  const stamp = localTime(new Date().toISOString(), zone);
  const today = stamp.slice(0, 10);
  const picker = mode !== 'schedule';
  const blocked = (d: string) => (mode === 'post' ? d > today : mode === 'plan' && d + 'T12:00:00.000Z' <= stamp);
  const valid =
    /^\d{4}-\d{2}-\d{2}$/.test(day) &&
    Number.isFinite(Date.parse(day)) &&
    new Date(day).toISOString().slice(0, 10) === day &&
    !blocked(day);
  const [draft, select] = useState(valid ? day : '');
  const selected = picker ? draft : day;
  const [offset, move] = useState(() =>
    picker && valid
      ? (Number(day.slice(0, 4)) - Number(today.slice(0, 4))) * 12 + Number(day.slice(5, 7)) - Number(today.slice(5, 7))
      : 0,
  );
  const first = localTime(period(new Date().toISOString(), zone, offset).from, zone);
  const slots = calendarDays(first);
  const marked = new Set(rows.map((r) => localTime(r.time, zone).slice(0, 10)));
  const bills = new Set(dueDates);
  const { width, fontScale } = useWindowDimensions();
  const [available, measure] = useState(width - 56);
  // Seven weekday columns only fit at 336 dp. Below that, each date carries
  // its own weekday, in chronological order, without shared column headings.
  const cell = Math.max(48, Math.ceil(40 * fontScale));
  const week = available >= 7 * cell;
  const columns = week ? 7 : Math.min(5, Math.max(1, Math.floor(available / cell)));
  const days = week ? slots.flat() : slots.flat().filter(Boolean);
  const lines = Array.from({ length: Math.ceil(days.length / columns) }, (_, i) =>
    days.slice(i * columns, (i + 1) * columns),
  );
  return (
    <Card style={{ gap: space.xs, padding: space.sm, borderRadius: 24 }}>
      <View style={{ paddingHorizontal: space.xs }}>
        <MonthNav
          first={first}
          compact={!week}
          offset={offset}
          noEarlier={mode === 'plan' && offset === 0}
          move={(n) => {
            move(n);
            if (picker) select('');
            else choose('');
          }}
          future={mode !== 'post'}
        />
      </View>
      <View onLayout={(e) => measure(e.nativeEvent.layout.width)}>
        {week && (
          <View style={{ flexDirection: 'row', paddingVertical: space.xs }}>
            {weekdays.map((d) => (
              <T key={d} style={[s.grow, { textAlign: 'center' }]} face="caption" tone={colors.muted}>
                {d}
              </T>
            ))}
          </View>
        )}
        {lines.map((line, i) => (
          <View key={i} style={{ flexDirection: 'row' }}>
            {Array.from({ length: columns }, (_, j) => {
              const date = line[j];
              if (!date) return <View key={j} style={s.grow} />;
              const active = selected === date;
              const now = date === today;
              const disabled = blocked(date);
              const hasPlan = marked.has(date),
                hasBill = bills.has(date);
              const desc =
                localDateLabel(date) +
                (now ? ', hari ini' : '') +
                (hasPlan ? ', ada jadwal' : '') +
                (hasBill ? ', ada tagihan' : '');
              return (
                <Tap
                  key={date}
                  testID={'day-' + date}
                  feedback
                  accessibilityRole="button"
                  accessibilityLabel={desc}
                  accessibilityState={{ selected: active, disabled }}
                  disabled={disabled}
                  onPress={() => (picker ? select(date) : choose(active ? '' : date))}
                  style={[
                    s.grow,
                    { minHeight: week ? cell : Math.max(52, cell + 4), alignItems: 'center', justifyContent: 'center' },
                  ]}
                >
                  <View
                    style={{
                      justifyContent: 'center',
                      alignItems: 'center',
                      minWidth: cell - 6,
                      minHeight: week ? cell - 6 : cell,
                      borderWidth: 1.5,
                      borderColor: now ? accents.vivid.signal : 'transparent',
                      borderRadius: week ? radius.round : radius.control,
                      backgroundColor: active ? colors.paper : 'transparent',
                    }}
                  >
                    {!week && (
                      <T face="caption" tone={active ? colors.ink : colors.muted}>
                        {weekdays[(new Date(date).getUTCDay() + 6) % 7]}
                      </T>
                    )}
                    <T face="button" tone={active ? colors.ink : colors.text}>
                      {Number(date.slice(-2))}
                    </T>
                    {(hasPlan || hasBill) && (
                      <View
                        style={{
                          position: 'absolute',
                          bottom: 2,
                          width: 4,
                          height: 4,
                          borderRadius: 2,
                          backgroundColor: active ? colors.ink : accents.vivid.signal,
                        }}
                      />
                    )}
                  </View>
                </Tap>
              );
            })}
          </View>
        ))}
      </View>
      <View
        style={[
          s.spread,
          {
            backgroundColor: colors.raised,
            borderRadius: 18,
            paddingLeft: space.md,
            paddingRight: space.xs,
            minHeight: 56,
            flexWrap: 'wrap',
          },
        ]}
      >
        <T accessibilityLiveRegion="polite" face="button" style={{ flexGrow: 1, flexShrink: 1 }}>
          {selected
            ? localDateLabel(selected)
            : picker
              ? mode === 'plan'
                ? 'Pilih tanggal mendatang'
                : 'Pilih tanggal'
              : bills.size
                ? 'Jadwal dan tagihan'
                : 'Titik menandai jadwal'}
        </T>
        {picker ? (
          <Button title="Pilih" disabled={!draft || blocked(draft)} onPress={() => choose(draft)} />
        ) : (
          (!!day || offset !== 0) && (
            <Button
              title="Semua jadwal"
              variant="link"
              onPress={() => {
                move(0);
                choose('');
              }}
            />
          )
        )}
      </View>
    </Card>
  );
}
