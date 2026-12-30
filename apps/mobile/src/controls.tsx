import { ChevronDown, CalendarDays, Check, type LucideIcon } from 'lucide-react-native';
import { useState } from 'react';
import { Keyboard, View, TextInput, useWindowDimensions } from 'react-native';
import Animated, { useAnimatedStyle, withSpring } from 'react-native-reanimated';

import { Calendar } from './calendar';
import { localTime, money, type Zone } from './ledger';
import { useFieldAttention } from './mascot';
import { entryStyle, colors, radius, s, sizes, space, motion, Tap, Field, T, Sheet } from './ui';

type Selection = { items: Record<string, string>; value: string; select: (value: string) => void };
export function Segment({ items, value, select }: Selection) {
  const [width, measure] = useState(0);
  const keys = Object.keys(items);
  const { width: screen, fontScale } = useWindowDimensions();
  const stacked = screen / fontScale < 285;
  const icons = screen / fontScale >= 385;
  const w = width / keys.length;
  const selected = colors.paper;
  const active = useAnimatedStyle(() => ({
    transform: [{ translateX: withSpring(w * keys.indexOf(value), motion.spring) }],
  }));
  return (
    <View
      accessibilityRole="radiogroup"
      accessibilityLabel="Jenis transaksi"
      style={{ padding: 4, borderRadius: stacked ? radius.control : radius.round, backgroundColor: colors.panel }}
    >
      <View style={{ flexDirection: stacked ? 'column' : 'row' }} onLayout={(e) => measure(e.nativeEvent.layout.width)}>
        {!stacked && (
          <Animated.View
            pointerEvents="none"
            style={[
              {
                position: 'absolute',
                width: w,
                top: 0,
                bottom: 0,
                borderRadius: radius.round,
                backgroundColor: selected,
              },
              active,
            ]}
          />
        )}
        {keys.map((k) => {
          const { icon: Icon } = entryStyle[k as keyof typeof entryStyle];
          return (
            <Tap
              key={k}
              accessibilityRole="radio"
              aria-checked={k === value}
              feedback
              style={[
                !stacked && s.grow,
                s.touch,
                { gap: space.xs },
                stacked && k === value && { backgroundColor: selected, borderRadius: radius.control },
              ]}
              onPress={() => select(k)}
            >
              {(icons || stacked) && <Icon size={sizes.smallIcon} color={k === value ? colors.ink : colors.muted} />}
              <T face="button" tone={k === value ? colors.ink : colors.muted}>
                {items[k]}
              </T>
            </Tap>
          );
        })}
      </View>
    </View>
  );
}

export function Pick({
  title,
  icon: Icon,
  items,
  value,
  select,
  inline = false,
  fullWidth = false,
}: { title: string; icon: LucideIcon; inline?: boolean; fullWidth?: boolean } & Selection) {
  const { fontScale } = useWindowDimensions();
  const horizontal = inline && fontScale <= 1.25;
  const [open, setOpen] = useState(false);
  const [query, search] = useState('');
  const close = () => {
    setOpen(false);
    search('');
  };
  const rows = Object.entries(items).filter(([, name]) => name.toLowerCase().includes(query.trim().toLowerCase()));
  return (
    <View style={inline || fullWidth ? undefined : { flexGrow: 1, flexBasis: 128 }}>
      <Tap
        accessibilityRole="button"
        accessibilityLabel={title + ', ' + (items[value] ?? 'Pilih')}
        onPress={() => {
          Keyboard.dismiss();
          setOpen(true);
        }}
        style={[
          s.panel,
          {
            gap: space.sm,
            padding: space.md,
            borderRadius: horizontal ? radius.round : radius.card,
            backgroundColor: horizontal ? colors.panel : colors.raised,
          },
          horizontal ? s.row : { flexGrow: 1 },
        ]}
      >
        <View style={[s.row, { gap: space.sm }, horizontal && s.grow]}>
          <Icon size={sizes.smallIcon} color={colors.accent} />
          <T face="caption" tone={colors.muted} style={s.grow}>
            {title}
          </T>
          {!horizontal && <ChevronDown size={15} color={colors.muted} />}
        </View>
        <T face="button" style={{ flexShrink: 1 }}>
          {items[value] ?? 'Pilih'}
        </T>
        {horizontal && <ChevronDown size={16} color={colors.muted} />}
      </Tap>
      {open && (
        <Sheet title={title} close={close}>
          {Object.keys(items).length > 7 && (
            <Field title={'Cari ' + title.toLowerCase()} value={query} onChangeText={search} />
          )}
          {!rows.length && <T tone={colors.muted}>Pilihan tidak ditemukan.</T>}
          {rows.map(([key, name]) => (
            <Tap
              feedback
              accessibilityRole="radio"
              aria-checked={key === value}
              key={key}
              style={[s.row, { minHeight: sizes.touch }]}
              onPress={() => {
                select(key);
                close();
              }}
            >
              <Icon color={key === value ? colors.accent : colors.muted} size={sizes.icon} />
              <T style={s.grow}>{name}</T>
              {key === value && <Check color={colors.accent} size={sizes.icon} />}
            </Tap>
          ))}
        </Sheet>
      )}
    </View>
  );
}

export function RupiahInput({
  value,
  change,
  title = 'Nominal (Rp)',
}: {
  value: string;
  change: (s: string) => void;
  title?: string;
}) {
  const { width } = useWindowDimensions();
  const attention = useFieldAttention();
  const points = Math.min(32, Math.max(21, (width - 96) / (0.66 * (money(Number(value)).length + 1))));
  return (
    <View style={[s.row, { justifyContent: 'center', gap: space.xs }]}>
      <T face="section" tone={colors.accent}>
        Rp
      </T>
      <TextInput
        {...attention}
        accessibilityLabel={title}
        value={value ? money(Number(value)).slice(2) : ''}
        onChangeText={(v) => change(v.replace(/\./g, ''))}
        placeholder="0"
        placeholderTextColor={colors.muted}
        keyboardType="number-pad"
        selectionColor={colors.accent}
        keyboardAppearance="dark"
        style={{
          fontFamily: 'JakartaBold',
          fontSize: points,
          borderRadius: radius.control,
          color: colors.text,
          textAlign: 'center',
          minHeight: 54,
          minWidth: 38,
          maxWidth: '88%',
          fontVariant: ['tabular-nums'],
          padding: 0,
        }}
      />
    </View>
  );
}

export function DateControl({
  value,
  change,
  zone,
  planned,
}: {
  value: string;
  change: (date: string) => void;
  zone: Zone;
  planned: boolean;
}) {
  const [open, setOpen] = useState(false);
  const stamp = localTime(new Date().toISOString(), zone);
  const day = value || stamp.slice(0, 10);
  const parsed = new Date(day + 'T00:00:00Z');
  const display = Number.isFinite(parsed.getTime())
    ? parsed.toLocaleDateString('id-ID', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' })
    : 'Pilih tanggal';
  return (
    <View style={{ gap: space.sm }}>
      <Tap
        accessibilityRole="button"
        onPress={() => {
          Keyboard.dismiss();
          setOpen(true);
        }}
        style={[
          s.touch,
          {
            alignSelf: 'center',
            paddingHorizontal: space.md,
            backgroundColor: colors.panel,
            borderRadius: radius.round,
          },
        ]}
      >
        <CalendarDays size={17} color={colors.accent} />
        <T face="caption">
          {display} · {value ? '12.00' : 'Sekarang'} {zone}
        </T>
        <ChevronDown size={15} color={colors.muted} />
      </Tap>
      {planned && <Field title={'Tanggal (YYYY-MM-DD) · 12.00 ' + zone} value={value} onChangeText={change} />}
      {open && (
        <Sheet title="Tanggal transaksi" close={() => setOpen(false)}>
          <Calendar
            zone={zone}
            day={day}
            rows={[]}
            dueDates={[]}
            choose={(d) => {
              if (d) {
                change(!planned && d === stamp.slice(0, 10) ? '' : d);
                setOpen(false);
              }
            }}
          />
          <T tone={colors.muted}>{planned ? 'Pilih tanggal mendatang.' : 'Pilih hari ini atau tanggal sebelumnya.'}</T>
        </Sheet>
      )}
    </View>
  );
}
