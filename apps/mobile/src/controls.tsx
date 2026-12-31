import { ChevronDown, CalendarDays, Check, type LucideIcon } from 'lucide-react-native';
import { useEffect, useRef, useState } from 'react';
import { type LayoutChangeEvent, Keyboard, View, TextInput, useWindowDimensions } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, useReducedMotion, withSpring } from 'react-native-reanimated';

import { Calendar } from './calendar';
import { localTime, money, type Zone } from './ledger';
import { useFieldAttention } from './mascot';
import { glass, entrySurface, entryStyle, colors, radius, s, sizes, space, Tap, Field, T, Sheet } from './ui';

type Selection = { items: Record<string, string>; value: string; select: (value: string) => void };
export function Segment({ items, value, select }: Selection) {
  const keys = Object.keys(items);
  const { width: screen, fontScale } = useWindowDimensions();
  const stacked = screen / fontScale < 285;
  const icons = screen / fontScale >= 380;
  const selected = glass.selected;
  const reduced = useReducedMotion();
  // Kinetik Segment Bar by Nurullah Turgut. MIT notice in kinetik.ts.
  // Retain its measured spring and first placement, plus LAJUR's stacked large text mode.
  const slots = useRef<Record<string, { x: number; width: number }>>({});
  const [measured, setMeasured] = useState(0);
  const x = useSharedValue(0);
  const w = useSharedValue(0);
  const placed = useRef(false);

  useEffect(() => {
    const slot = slots.current[value];
    if (!slot) return;
    // The first placement jumps; later ones glide.
    if (!placed.current || reduced) {
      x.set(slot.x);
      w.set(slot.width);
      placed.current = true;
      return;
    }
    x.set(withSpring(slot.x, { stiffness: 210, damping: 27, mass: 1 }));
    w.set(withSpring(slot.width, { stiffness: 210, damping: 27, mass: 1 }));
  }, [value, measured, reduced, x, w]);

  const onSlotLayout = (key: string) => (e: LayoutChangeEvent) => {
    const { x: sx, width } = e.nativeEvent.layout;
    slots.current[key] = { x: sx, width };
    setMeasured((m) => m + 1);
  };

  const pill = useAnimatedStyle(() => ({
    width: w.get(),
    transform: [{ translateX: x.get() }],
    opacity: w.get() > 0 ? 1 : 0,
  }));

  return (
    <View
      accessibilityRole="radiogroup"
      accessibilityLabel="Jenis transaksi"
      style={{ padding: 3, borderRadius: stacked ? radius.control : radius.round, backgroundColor: glass.track }}
    >
      <View style={{ flexDirection: stacked ? 'column' : 'row' }}>
        {!stacked && (
          <Animated.View
            pointerEvents="none"
            style={[
              {
                position: 'absolute',
                left: 0,
                boxShadow: glass.rim,
                top: 0,
                bottom: 0,
                borderRadius: radius.round,
                backgroundColor: selected,
              },
              pill,
            ]}
          />
        )}
        {keys.map((k) => {
          const { icon: Icon } = entryStyle[k as keyof typeof entryStyle];
          return (
            <Tap
              key={k}
              onLayout={onSlotLayout(k)}
              accessibilityRole="radio"
              aria-checked={k === value}
              feedback
              style={[
                !stacked && s.grow,
                s.touch,
                { gap: space.xs },
                stacked && k === value && { backgroundColor: selected, borderRadius: radius.control },
              ]}
              onPress={() => {
                if (k !== value) select(k);
              }}
            >
              {(icons || stacked) && <Icon size={sizes.smallIcon} color={k === value ? colors.text : '#D5D3DA'} />}
              <T face="button" tone={k === value ? colors.text : '#D5D3DA'}>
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
  entry = false,
  fullWidth = false,
}: { title: string; icon: LucideIcon; inline?: boolean; entry?: boolean; fullWidth?: boolean } & Selection) {
  const { fontScale, width } = useWindowDimensions();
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
          entry && {
            minHeight: inline ? sizes.touch : 74,
            justifyContent: 'center',
            borderRadius: 0,
            backgroundColor: 'transparent',
            paddingHorizontal: inline ? space.sm : width < 350 ? space.md : space.lg,
            gap: space.sm,
          },
        ]}
      >
        <View style={[s.row, { gap: space.sm }, horizontal && s.grow]}>
          <Icon size={sizes.smallIcon} color={entry ? entrySurface.subtle : colors.accent} />
          <T
            face={entry && horizontal ? 'body' : 'caption'}
            tone={entry ? (horizontal ? colors.text : entrySurface.subtle) : colors.muted}
            style={s.grow}
          >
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
  const { width, fontScale } = useWindowDimensions();
  const attention = useFieldAttention();
  const text = value ? money(Number(value)).slice(2) : '';
  const points = Math.max(18, Math.min(width < 350 ? 40 : 49, (width - 88) / (0.67 * fontScale * (text.length + 1))));
  return (
    <View style={[s.row, { justifyContent: 'center', alignItems: 'baseline', gap: space.xs }]}>
      <T face="section" style={{ fontSize: Math.max(17, points * 0.57) }} tone={colors.accent}>
        Rp
      </T>
      <TextInput
        {...attention}
        accessibilityLabel={title}
        value={text}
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
          width: Math.max(
            48,
            Math.ceil(points * fontScale * (value.length * 0.65 + (text.length - value.length) * 0.32 + 0.12)),
          ),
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
        style={[s.touch, { alignSelf: 'center', maxWidth: '100%' }]}
      >
        <View
          style={[
            s.row,
            {
              gap: space.sm,
              maxWidth: '100%',
              paddingHorizontal: 14,
              paddingVertical: 10,
              borderRadius: radius.round,
              backgroundColor: 'transparent',
            },
          ]}
        >
          <CalendarDays size={17} color={colors.accent} />
          <T face="caption" style={{ flexShrink: 1, textAlign: 'center' }}>
            {display} · {value ? '12.00' : 'Sekarang'} {zone}
          </T>
          <ChevronDown size={15} color={colors.muted} />
        </View>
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
