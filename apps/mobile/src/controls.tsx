import { ChevronDown, CalendarDays, Check, type LucideIcon } from 'lucide-react-native';
import { useContext, useEffect, useRef, useState, type ComponentRef } from 'react';
import { Keyboard, Pressable, View, TextInput, useWindowDimensions } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, useReducedMotion, withSpring } from 'react-native-reanimated';

import { Calendar } from './calendar';
import { LedgerInk } from './ink';
import { localTime, money, type Zone } from './ledger';
import { useFieldAttention } from './mascot';
import {
  Accent,
  accents,
  selectedBlue,
  glass,
  TabSurface,
  entrySurface,
  colors,
  radius,
  s,
  sizes,
  space,
  Tap,
  Field,
  T,
  Sheet,
} from './ui';

type Selection = { items: Record<string, string>; value: string; select: (value: string) => void };
export function Segment({ items, value, select, label = 'Jenis transaksi' }: Selection & { label?: string }) {
  const keys = Object.keys(items);
  const { width: screen, height, fontScale } = useWindowDimensions();
  const stacked = screen / fontScale < 285;
  const reduced = useReducedMotion();
  const index = keys.indexOf(value);
  const position = useSharedValue(index);
  const [width, measure] = useState(0);
  // Kinetik Segment Bar by Nurullah Turgut. MIT notice in kinetik.ts.
  // Spring between equal slots. A resize changes the stride, never the selected index.
  useEffect(() => {
    position.set(reduced || stacked ? index : withSpring(index, { stiffness: 210, damping: 27, mass: 1 }));
  }, [index, reduced, stacked, position]);
  const stride = width / keys.length;
  const tall = !stacked && height >= 770 && screen >= 350;
  const pill = useAnimatedStyle(() => ({ transform: [{ translateX: position.get() * stride }] }));

  return (
    <View accessibilityRole="radiogroup" accessibilityLabel={label} style={{ padding: glass.inset }}>
      <TabSurface />
      <View onLayout={(e) => measure(e.nativeEvent.layout.width)} style={{ flexDirection: stacked ? 'column' : 'row' }}>
        {!stacked && stride > 0 && (
          <Animated.View
            pointerEvents="none"
            testID={label === 'Jenis transaksi' ? 'kind-pill' : undefined}
            style={[{ position: 'absolute', left: 0, top: 0, bottom: 0, width: stride }, pill]}
          >
            <TabSurface selected />
          </Animated.View>
        )}
        {keys.map((k) => (
          <Tap
            key={k}
            accessibilityRole="radio"
            aria-checked={k === value}
            feedback
            style={[!stacked && s.grow, s.touch, tall && { minHeight: 54 }]}
            onPress={() => {
              if (k !== value) select(k);
            }}
          >
            {stacked && k === value && <TabSurface selected />}
            <T
              face="body"
              tone={k === value ? colors.ink : glass.label}
              style={{ fontSize: tall ? 15 : 14, flexShrink: 1, textAlign: 'center' }}
            >
              {items[k]}
            </T>
          </Tap>
        ))}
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
  categoryKeys,
}: {
  title: string;
  icon: LucideIcon;
  inline?: boolean;
  entry?: boolean;
  fullWidth?: boolean;
  categoryKeys?: Record<string, string>;
} & Selection) {
  const { fontScale, width } = useWindowDimensions();
  const accent = useContext(Accent);
  const illustrated = categoryKeys && accent === accents.vivid;
  const selectedFill = accent === accents.vivid ? selectedBlue : accent.action;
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
          {illustrated ? (
            <LedgerInk size={20} category={categoryKeys[value]} />
          ) : (
            <Icon size={sizes.smallIcon} color={entry ? entrySurface.subtle : colors.accent} />
          )}
          <T
            face={entry && horizontal ? 'body' : 'caption'}
            tone={entry ? (horizontal ? colors.text : entrySurface.subtle) : colors.muted}
            style={[s.grow, entry && !horizontal && { fontSize: 14 }]}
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
          {!!rows.length && (
            <View style={{ padding: space.xs, gap: space.xs, borderRadius: 22, backgroundColor: colors.panel }}>
              {rows.map(([key, name]) => (
                <Tap
                  feedback
                  accessibilityRole="radio"
                  aria-checked={key === value}
                  key={key}
                  style={[
                    s.row,
                    {
                      minHeight: sizes.touch,
                      paddingHorizontal: space.md,
                      paddingVertical: space.sm,
                      borderRadius: 18,
                      backgroundColor: key === value ? selectedFill : colors.panel,
                    },
                  ]}
                  onPress={() => {
                    select(key);
                    close();
                  }}
                >
                  {illustrated ? (
                    <LedgerInk size={32} category={categoryKeys[key]} />
                  ) : (
                    <Icon color={key === value ? accent.glyph : colors.muted} size={sizes.icon} />
                  )}
                  <T style={s.grow} tone={key === value ? accent.glyph : colors.text}>
                    {name}
                  </T>
                  {key === value && <Check color={accent.glyph} size={sizes.icon} />}
                </Tap>
              ))}
            </View>
          )}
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
  const input = useRef<ComponentRef<typeof TextInput>>(null);
  const [available, measure] = useState(width - 136);
  const [focus, setFocus] = useState(false);
  const points = Math.max(
    18,
    Math.min(width < 350 ? 25 : 28, (available - 8) / (fontScale * (1.1 + text.length * 0.65))),
  );
  return (
    <Pressable
      accessible={false}
      onPress={() => input.current?.focus()}
      onLayout={(e) => measure(e.nativeEvent.layout.width)}
      style={[s.row, { alignItems: 'baseline', minHeight: 50, gap: space.xs }]}
    >
      <T face="section" style={{ fontSize: Math.max(15, points * 0.62) }} tone={colors.ink}>
        Rp
      </T>
      <TextInput
        ref={input}
        onFocus={() => {
          attention.onFocus();
          setFocus(true);
        }}
        onBlur={() => {
          attention.onBlur();
          setFocus(false);
        }}
        accessibilityLabel={title}
        value={text}
        onChangeText={(v) => change(v.replace(/\./g, ''))}
        placeholder="0"
        placeholderTextColor="#565656"
        keyboardType="number-pad"
        selectionColor="#4A76FB50"
        cursorColor={colors.ink}
        keyboardAppearance="dark"
        style={{
          flex: 1,
          minWidth: 0,
          outlineWidth: 0,
          outlineStyle: 'solid',
          fontFamily: 'JakartaBold',
          fontSize: points,
          color: colors.ink,
          textAlign: 'left',
          minHeight: 50,
          fontVariant: ['tabular-nums'],
          padding: 0,
        }}
      />
      {focus && (
        <View
          pointerEvents="none"
          style={{
            position: 'absolute',
            left: 0,
            bottom: 4,
            right: 0,
            height: 3,
            borderRadius: 2,
            backgroundColor: selectedBlue,
          }}
        />
      )}
    </Pressable>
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
          <T face="caption" style={{ flexShrink: 1, fontSize: 14, textAlign: 'center' }}>
            {display} · {value ? '12.00' : 'Sekarang'} {zone}
          </T>
          <ChevronDown size={15} color={colors.muted} />
        </View>
      </Tap>
      {planned && <Field title={'Tanggal (YYYY-MM-DD) · 12.00 ' + zone} value={value} onChangeText={change} />}
      {open && (
        <Sheet title="Tanggal transaksi" companion={false} close={() => setOpen(false)}>
          <Calendar
            zone={zone}
            day={day}
            mode={planned ? 'plan' : 'post'}
            rows={[]}
            dueDates={[]}
            choose={(d) => {
              if (d) {
                change(!planned && d === stamp.slice(0, 10) ? '' : d);
                setOpen(false);
              }
            }}
          />
        </Sheet>
      )}
    </View>
  );
}
