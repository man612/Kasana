import { getSvgPath } from 'figma-squircle';
import {
  ArrowDownLeft,
  ArrowLeftRight,
  ArrowUpRight,
  CircleAlert,
  Check,
  Search,
  X,
  type LucideIcon,
} from 'lucide-react-native';
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import {
  ActivityIndicator,
  Image,
  AppState,
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
  type TextInputProps,
  type TextProps,
  type ViewProps,
} from 'react-native';
import { Gesture, GestureDetector, GestureHandlerRootView } from 'react-native-gesture-handler';
import Animated, {
  FadeIn,
  FadeInUp,
  ReduceMotion,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { SafeAreaView } from 'react-native-safe-area-context';
import Svg, { Path } from 'react-native-svg';
import { scheduleOnRN } from 'react-native-worklets';

import Illumination from './illumination';
import { Oyen, useFieldAttention } from './mascot';
import { motion, Tap } from './motion';
export { motion, Tap } from './motion';
export const colors = {
  bg: '#121212',
  graphite: '#181818',
  panel: '#1D1D1D',
  raised: '#262626',
  border: '#303030',
  text: '#FAFAFA',
  muted: '#BEBEBE',
  accent: '#FFFFFF',
  goldWash: '#383838',
  paper: '#FFFFFF',
  pulp: '#ECECEC',
  mint: '#FFFFFF',
  expense: '#BDBDBD',
  alert: '#FF9FAB',
  lavender: '#D9D9D9',
  ink: '#121212',
  veil: '#070707D9',
};
// Keep action colour independent of transaction direction. Explicit blue and white selections stay available.
export const accents = {
  vivid: { action: '#456AEE', glyph: '#FFFFFF', pin: '#275D98', edge: '#2C77CA', signal: '#82BBFE', light: '#408BF3' },
  white: { action: '#FFFFFF', glyph: '#111111', pin: '#111111', edge: '#999999', signal: '#FFFFFF', light: '#FFFFFF' },
  blue: { action: '#2462DD', glyph: '#FFFFFF', pin: '#1957CF', edge: '#245ECC', signal: '#75AEFF', light: '#6FA4F4' },
};
export const Accent = createContext(accents.vivid);
export const ink = { income: '#24D6A3', expense: '#FF5B69', transfer: '#ADB8C9' };
// Small type needs more luminance than a filled bar or arc.
export const dataBlue = '#407BFF';
export const blueLabel = '#6091FF';
export const amber = '#FFB423';
// Inset metric groups share the direction, order and scale of the paired bars.
export const selectedBlue = '#3159D9';
export const cashTone = {
  income: { surface: '#103D34', ink: '#48E7B8' },
  expense: { surface: selectedBlue, ink: '#FFFFFF' },
};
// Shared between the inset above the status bar, the wallet and the entry cradle.
export function pocketTone(accent: typeof accents.vivid) {
  return accent === accents.white ? '#353535' : accent === accents.vivid ? '#3B5FDF' : accent.action;
}
export const dashboardBlue = '#456AEE';
// A category keeps its hue when sorting by a different month's totals.
export function categoryInk(key?: string) {
  switch (key) {
    case 'food':
    case 'housing':
      return dataBlue;
    case 'shopping':
    case 'life':
      return amber;
    case 'income':
    case 'vehicle':
    case 'transportation':
      return ink.income;
    default:
      return '#A1AEC6';
  }
}
export function widgetTone(id: string) {
  return id === 'balance-trend' ? colors.graphite : colors.panel;
}
export const panelShape = { borderRadius: 26 };
export const tileShape = { borderRadius: 22, padding: 12 };
export const space = { xs: 4, sm: 8, md: 12, lg: 16, xl: 20, xxl: 30 };
export const radius = { control: 12, card: 20, round: 99 };
export const sizes = { icon: 21, smallIcon: 17, touch: 48 };

const faces = StyleSheet.create({
  title: { fontSize: 23, letterSpacing: -1, fontFamily: 'JakartaBold' },
  balance: { fontSize: 28, letterSpacing: -1.2, fontFamily: 'JakartaBold', fontVariant: ['tabular-nums'] },
  section: { fontFamily: 'JakartaSemi', fontSize: 16, letterSpacing: -0.35 },
  body: { fontFamily: 'Jakarta', fontSize: 15, lineHeight: 21 },
  button: { fontSize: 14, fontFamily: 'JakartaSemi' },
  tile: { fontFamily: 'JakartaSemi', fontSize: 13, lineHeight: 18 },
  caption: { fontFamily: 'Jakarta', fontSize: 13, lineHeight: 18 },
  label: { fontSize: 11, fontFamily: 'JakartaSemi', letterSpacing: 1.3 },
});
export const s = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.md },
  spread: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: space.sm },
  grow: { flex: 1 },
  stack: { gap: space.lg },
  compact: { gap: space.xs },
  body: {
    paddingHorizontal: space.xl,
    paddingVertical: space.lg,
    gap: space.xl,
    width: '100%',
    maxWidth: 560,
    alignSelf: 'center',
  },
  panel: {
    padding: space.lg,
    gap: space.lg,
    backgroundColor: colors.panel,
    borderRadius: radius.card,
  },
  field: {
    color: colors.text,
    borderWidth: 1,
    borderColor: 'transparent',
    borderRadius: radius.control,
    backgroundColor: colors.raised,
    fontSize: 16,
    fontFamily: 'Jakarta',
    padding: space.md,
    minHeight: 50,
  },
  touch: {
    justifyContent: 'center',
    alignItems: 'center',
    minHeight: sizes.touch,
    minWidth: sizes.touch,
    borderRadius: radius.control,
    flexDirection: 'row',
    gap: space.sm,
  },
  line: { height: StyleSheet.hairlineWidth, backgroundColor: colors.border },
  icon: {
    width: 42,
    height: 42,
    borderRadius: radius.control,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.raised,
  },
});
export function T({
  face = 'body',
  tone = colors.text,
  style,
  ...props
}: TextProps & { face?: keyof typeof faces; tone?: string }) {
  return <Text {...props} style={[faces[face], { fontVariant: ['tabular-nums'] }, { color: tone }, style]} />;
}
export const entryStyle = {
  income: { tone: colors.mint, icon: ArrowDownLeft },
  expense: { tone: colors.expense, icon: ArrowUpRight },
  transfer: { tone: colors.lavender, icon: ArrowLeftRight },
};

export function EntryHeading({ kind, label }: { kind: keyof typeof entryStyle; label: string }) {
  const { icon: Icon } = entryStyle[kind];
  const tone = colors.ink;
  return (
    <View style={[s.spread, { flexWrap: 'wrap' }]}>
      <View style={[s.row, { gap: space.xs }]}>
        <Icon color={tone} size={sizes.icon} />
        <T face="button" tone={tone}>
          {label}
        </T>
      </View>
      <T
        face="label"
        tone={colors.ink}
        style={{ paddingHorizontal: 8, paddingVertical: 4, borderRadius: 12, backgroundColor: '#00000012' }}
      >
        DRAF
      </T>
    </View>
  );
}

export function Perforation({ background = colors.bg }: { background?: string } = {}) {
  return (
    <View accessible={false} style={[s.row, { marginHorizontal: -space.lg, gap: space.sm }]}>
      <View style={{ width: 16, height: 16, borderRadius: 8, marginLeft: -8, backgroundColor: background }} />
      <View style={s.grow}>
        <Svg width="100%" height={2}>
          <Path d="M0 1H560" stroke={colors.muted} strokeOpacity={0.55} strokeDasharray="4 5" strokeWidth={1} />
        </Svg>
      </View>
      <View style={{ width: 16, height: 16, borderRadius: 8, marginRight: -8, backgroundColor: background }} />
    </View>
  );
}

export function Card({ style, ...props }: ViewProps) {
  return <View {...props} style={[s.panel, style]} />;
}
export function Enter({ children, i = 0 }: { children: ReactNode; i?: number }) {
  return (
    <Animated.View
      entering={FadeIn.duration(motion.duration)
        .delay(i * motion.step)
        .reduceMotion(ReduceMotion.System)}
      style={s.stack}
    >
      {children}
    </Animated.View>
  );
}
export function Button({
  title,
  icon: Icon,
  onPress,
  variant = 'primary',
  tint,
  disabled = false,
  iconOnly = false,
}: {
  title: string;
  icon?: LucideIcon;
  onPress: () => void;
  tint?: string;
  variant?: 'primary' | 'soft' | 'link';
  disabled?: boolean;
  iconOnly?: boolean;
}) {
  const tone = tint ?? (variant === 'primary' ? colors.ink : colors.text);
  return (
    <Tap
      feedback
      disabled={disabled}
      accessibilityRole="button"
      accessibilityLabel={title}
      onPress={onPress}
      style={[
        s.touch,
        {
          borderRadius: iconOnly || variant === 'primary' ? radius.round : radius.control,
          paddingHorizontal: iconOnly || variant === 'link' ? 0 : space.lg,
          backgroundColor: variant === 'primary' ? colors.accent : variant === 'soft' ? colors.raised : 'transparent',
          opacity: disabled ? 0.45 : 1,
        },
        iconOnly && variant === 'soft' && glass.key,
      ]}
    >
      {Icon && <Icon size={sizes.icon} color={tone} />}
      {!iconOnly && (
        <T face="button" tone={tone} style={{ flexShrink: 1, textAlign: 'center' }}>
          {title}
        </T>
      )}
    </Tap>
  );
}
export function Field({ title, style, ...props }: TextInputProps & { title: string }) {
  const attention = useFieldAttention(props.secureTextEntry);
  const [focus, setFocus] = useState(false);
  const search = title === 'Cari di jurnal';
  return (
    <View style={{ gap: space.sm }}>
      <T face="caption" tone={colors.muted}>
        {title}
      </T>
      <View>
        {search && (
          <Search color={colors.muted} style={{ position: 'absolute', top: 15, left: 14, zIndex: 1 }} size={20} />
        )}
        <TextInput
          accessibilityLabel={title}
          placeholderTextColor={colors.muted}
          selectionColor={colors.accent}
          keyboardAppearance="dark"
          {...props}
          onFocus={(event) => {
            setFocus(true);
            attention.onFocus();
            props.onFocus?.(event);
          }}
          onBlur={(event) => {
            setFocus(false);
            attention.onBlur();
            props.onBlur?.(event);
          }}
          style={[s.field, search && { paddingLeft: 44 }, focus && { borderColor: accents.vivid.signal }, style]}
        />
      </View>
    </View>
  );
}
export function Choices({
  compact = false,
  title,
  items,
  value,
  select,
}: {
  compact?: boolean;
  title?: string;
  items: Record<string, string>;
  value: string;
  select: (k: string) => void;
}) {
  return (
    <View style={{ gap: space.sm }}>
      {title && (
        <T tone={colors.muted} face="caption">
          {title}
        </T>
      )}
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: compact ? space.xs : space.sm }}>
        {Object.entries(items).map(([key, label]) => (
          <Tap
            feedback
            key={key}
            accessibilityRole="radio"
            aria-checked={value === key}
            onPress={() => select(key)}
            style={[
              s.touch,
              {
                minHeight: sizes.touch,
                maxWidth: '100%',
                paddingHorizontal: compact ? 7 : space.md,
                gap: compact ? 3 : space.sm,
                borderRadius: radius.round,
                backgroundColor: key === value ? colors.paper : colors.raised,
              },
            ]}
          >
            {value === key && <Check size={16} color={colors.ink} />}
            <T face="caption" tone={value === key ? colors.ink : colors.text}>
              {label}
            </T>
          </Tap>
        ))}
      </View>
    </View>
  );
}
// Screeny reference, seen straight on. The lighting on the action keys is separate.
export const glass = {
  inset: 2.5,
  track: '#2C2C2CF5',
  selected: colors.text,
  label: '#FFFFFF',
  rim: '0 2px 5px #00000021',
  key: { backgroundColor: colors.raised },
};
// Only layout changes rebuild the path. Reanimated moves the whole surface on the UI thread.
export function TabSurface({ selected = false }: { selected?: boolean }) {
  const [path, setPath] = useState('');
  return (
    <View
      pointerEvents="none"
      accessible={false}
      style={StyleSheet.absoluteFill}
      onLayout={(event) => {
        const { width, height } = event.nativeEvent.layout;
        // Limit the end caps when a large text setting puts tabs on multiple rows.
        const span = Math.min(width, height, 62);
        setPath(
          span > 0
            ? getSvgPath({
                width,
                height,
                cornerRadius: span / 2,
                cornerSmoothing: 0.6,
                preserveSmoothing: true,
              })
            : '',
        );
      }}
    >
      {path !== '' && (
        <Svg width="100%" height="100%" pointerEvents="none">
          <Path d={path} fill={selected ? glass.selected : glass.track} />
        </Svg>
      )}
    </View>
  );
}

// Transaction materials stay local to the entry flow, including its review.
export const entrySurface = {
  base: colors.bg,
  group: colors.raised,
  choice: colors.raised,
  subtle: colors.muted,
};

export function ReviewRow({ icon: Icon, label, value }: { icon: LucideIcon; label: string; value?: string }) {
  return (
    <View style={[s.spread, { flexWrap: 'wrap', minHeight: 26 }]}>
      <View style={s.row}>
        <Icon size={18} color={entrySurface.subtle} />
        <T tone={entrySurface.subtle}>{label}</T>
      </View>
      <T face="button" style={{ flexShrink: 1 }}>
        {value}
      </T>
    </View>
  );
}

function EntryLight() {
  return (
    <View
      pointerEvents="none"
      accessible={false}
      testID="entry-light"
      style={{ position: 'absolute', top: 0, left: 0, right: 0, height: 270, opacity: 0.2 }}
    >
      <Illumination blue={false} />
    </View>
  );
}

export function Sheet({
  title,
  close,
  children,
  concealed = false,
  companion = true,
  entry,
  step,
  print,
  pending = false,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
  concealed?: boolean;
  companion?: boolean;
  entry?: { kind: keyof typeof ink; lights: boolean; actions: ReactNode; onBack?: () => void };
  step?: string;
  print?: { word: string; tone: string };
  pending?: boolean;
}) {
  const { height, width, fontScale } = useWindowDimensions();
  const peek = companion && !entry && height >= 560;
  const compact = height < 740 || width < 350;
  const pin = entry && height / fontScale >= 530;
  const [revealed, reveal] = useState(false);
  useEffect(() => {
    if (!concealed) {
      reveal(false);
      return;
    }
    const mask = () => reveal(false);
    const sub = AppState.addEventListener('change', (state) => {
      if (state !== 'active') mask();
    });
    // Android can keep the app active behind the notification shade.
    const blur = Platform.OS === 'android' ? AppState.addEventListener('blur', mask) : undefined;
    return () => {
      sub.remove();
      blur?.remove();
    };
  }, [concealed]);
  const reduced = useReducedMotion();
  const offset = useSharedValue(0);
  // Animate paint only. Layout entering animations can pin the sheet to its
  // first frame on web, leaving a gap underneath when the review gets shorter.
  const entering = useSharedValue(reduced ? 1 : 0);
  useEffect(() => {
    entering.value = reduced ? 1 : withTiming(1, { duration: motion.duration });
  }, [entering, reduced]);
  function finish() {
    close();
    offset.value = 0;
  }
  function dismiss() {
    if (reduced || Platform.OS === 'web') {
      close();
      return;
    }
    offset.value = withTiming(1100, { duration: motion.quick }, (done) => {
      if (done) scheduleOnRN(finish);
    });
  }
  const drag = Gesture.Pan()
    .maxPointers(1)
    .activeOffsetY(7)
    .onUpdate((e) => {
      if (!reduced) offset.value = Math.max(0, e.translationY);
    })
    .onFinalize((e, ok) => {
      if (ok && (e.translationY > 116 || (e.translationY > 16 && e.velocityY > 950))) scheduleOnRN(dismiss);
      else offset.value = withSpring(0, motion.spring);
    });
  // The large type is printed on the layer behind the moving header.
  const parallax = useAnimatedStyle(() => ({
    transform: [
      { translateY: reduced ? 0 : -Math.min(64, offset.value * 0.45) },
      { translateX: reduced ? 0 : Math.min(18, offset.value * 0.13) },
      { rotate: '-5deg' },
      { skewX: '-9deg' },
    ],
  }));
  const shift = useAnimatedStyle(() => ({
    opacity: entering.value,
    transform: [{ translateY: offset.value + (1 - entering.value) * 64 }],
  }));
  const dim = useAnimatedStyle(() => ({ opacity: Math.max(0, 1 - offset.value / 480) }));
  return (
    <Modal visible transparent animationType="none" onRequestClose={entry?.onBack ?? dismiss}>
      <GestureHandlerRootView style={s.grow}>
        <SafeAreaView style={{ flex: 1, justifyContent: 'flex-end' }}>
          <Animated.View style={[StyleSheet.absoluteFill, { backgroundColor: colors.veil }, dim]}>
            <Pressable accessible={false} onPress={dismiss} style={StyleSheet.absoluteFill} />
          </Animated.View>
          <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={{ maxHeight: '95%' }}>
            <Animated.View style={[{ flexShrink: 1 }, shift]}>
              {peek && print && !(concealed && !revealed) && (
                <Animated.View
                  key={print.word}
                  pointerEvents="none"
                  aria-hidden
                  importantForAccessibility="no-hide-descendants"
                  entering={FadeIn.duration(motion.quick).reduceMotion(ReduceMotion.System)}
                  style={[
                    { position: 'absolute', top: 20, ...(step === 'review' ? { left: 18 } : { right: 18 }) },
                    parallax,
                  ]}
                >
                  <T
                    face="title"
                    allowFontScaling={false}
                    tone={print.tone}
                    style={{ fontSize: Math.min(44, (width - 156) / (print.word.length * 0.67)), letterSpacing: -1.6 }}
                  >
                    {print.word}
                  </T>
                </Animated.View>
              )}
              {peek && (
                <Oyen panel peek pending={pending} review={step === 'review'} size={72} nap={concealed && !revealed} />
              )}
              <View
                style={{
                  flexShrink: 1,
                  overflow: 'hidden',
                  borderTopLeftRadius: 32,
                  borderTopRightRadius: 32,
                  backgroundColor: entry ? entrySurface.base : colors.bg,
                }}
              >
                {entry?.lights && <EntryLight />}
                <GestureDetector gesture={drag}>
                  <View
                    collapsable={false}
                    testID="sheet-handle"
                    style={{ paddingHorizontal: space.sm, flexDirection: 'row', alignItems: 'stretch', gap: space.xs }}
                  >
                    {entry ? (
                      <>
                        <View
                          style={[
                            s.grow,
                            {
                              justifyContent: 'center',
                              alignItems: 'flex-start',
                              paddingLeft: space.md,
                              paddingTop: space.lg,
                              paddingBottom: space.sm,
                              minHeight: compact ? 54 : 64,
                            },
                          ]}
                        >
                          <View
                            style={{
                              position: 'absolute',
                              top: 8,
                              left: '50%',
                              marginLeft: 9,
                              width: 34,
                              height: 4,
                              borderRadius: 2,
                              backgroundColor: '#FFFFFF55',
                            }}
                          />
                          <T face="section" accessibilityRole="header" style={{ fontSize: 17 }}>
                            {title}
                          </T>
                        </View>
                      </>
                    ) : (
                      <View
                        style={[
                          s.spread,
                          {
                            flex: 1,
                            paddingHorizontal: space.lg,
                            paddingBottom: space.sm,
                            paddingTop: space.lg,
                            minHeight: 60,
                            backgroundColor: colors.bg,
                          },
                        ]}
                      >
                        <View
                          style={{
                            position: 'absolute',
                            top: 8,
                            left: '50%',
                            marginLeft: -17,
                            height: 4,
                            width: 34,
                            borderRadius: 2,
                            backgroundColor: colors.muted,
                          }}
                        />
                        <T face="section" style={s.grow}>
                          {title}
                        </T>
                        {companion && !peek && (
                          <Oyen
                            panel
                            pending={pending}
                            review={step === 'review'}
                            size={39}
                            nap={concealed && !revealed}
                          />
                        )}
                      </View>
                    )}
                    <Tap
                      accessibilityRole="button"
                      accessibilityLabel="Tutup"
                      feedback
                      onPress={dismiss}
                      style={[
                        s.touch,
                        !entry && {
                          alignSelf: 'center',
                          width: 48,
                          height: 48,
                          borderRadius: 24,
                          backgroundColor: colors.text,
                        },
                      ]}
                    >
                      {entry ? (
                        <View style={[s.icon, { width: 36, height: 36, borderRadius: 18, ...glass.key }]}>
                          <X size={20} color={colors.text} />
                        </View>
                      ) : (
                        <X size={23} color={colors.bg} />
                      )}
                    </Tap>
                  </View>
                </GestureDetector>
                <ScrollView
                  key={step}
                  style={
                    entry
                      ? { flexShrink: 1 }
                      : {
                          backgroundColor: colors.bg,
                          borderTopLeftRadius: 32,
                          borderTopRightRadius: 32,
                          overflow: 'hidden',
                        }
                  }
                  contentContainerStyle={[
                    s.body,
                    entry && {
                      paddingHorizontal: compact ? space.lg : space.xl,
                      paddingTop: 0,
                      paddingBottom: pin ? space.sm : space.lg,
                      gap: compact ? space.sm : space.md,
                    },
                  ]}
                  keyboardShouldPersistTaps="handled"
                  keyboardDismissMode="on-drag"
                >
                  {concealed && !revealed ? (
                    <>
                      <T tone={colors.muted}>Nominal disembunyikan. Saldo di halaman lain tetap tersembunyi.</T>
                      <Button title="Tampilkan hanya di sini" onPress={() => reveal(true)} />
                    </>
                  ) : (
                    <>
                      {children}
                      {entry && !pin && entry.actions}
                    </>
                  )}
                </ScrollView>
                {entry && pin && (!concealed || revealed) && (
                  <View
                    style={{
                      paddingHorizontal: compact ? space.lg : space.xl,
                      paddingTop: space.sm,
                      paddingBottom: compact ? space.md : space.xl,
                    }}
                  >
                    {entry.actions}
                  </View>
                )}
              </View>
            </Animated.View>
          </KeyboardAvoidingView>
        </SafeAreaView>
      </GestureHandlerRootView>
    </Modal>
  );
}
export function Brand({ compact = false }: { compact?: boolean } = {}) {
  const accent = useContext(Accent);
  return (
    <View className="flex-row items-center" style={{ gap: compact ? 7 : space.md }}>
      <Svg width={compact ? 22 : 30} height={compact ? 22 : 30} viewBox="0 0 32 32">
        <Path d="M2 26L11 6H18L9 26Z M14 26L23 6H30L21 26Z" fill={compact ? colors.paper : accent.signal} />
      </Svg>
      <T face="title" style={compact && { fontSize: 20, letterSpacing: -0.65 }}>
        Lajur
        <T face="title" style={compact && { fontSize: 20 }} tone={colors.accent}>
          .
        </T>
      </T>
    </View>
  );
}
export function Notice({ message }: { message?: string }) {
  return message ? (
    <View style={[s.row, { backgroundColor: colors.alert + '10', borderRadius: radius.control, padding: space.md }]}>
      <CircleAlert color={colors.alert} size={sizes.icon} />
      <T style={s.grow} accessibilityRole="alert" tone={colors.alert}>
        {message}
      </T>
    </View>
  ) : null;
}

export function Senja({ children }: { children: ReactNode }) {
  return (
    <View style={{ minHeight: 204, overflow: 'hidden', borderRadius: radius.card, backgroundColor: colors.panel }}>
      <Image
        accessible={false}
        source={require('../assets/senja.jpg')}
        style={{ ...StyleSheet.absoluteFill, width: '100%', height: '100%' }}
      />
      <View style={[s.grow, { padding: space.lg }]}>{children}</View>
    </View>
  );
}

export function Amount({
  value,
  large = false,
  display = false,
  center = false,
  tone = colors.text,
}: {
  value: string;
  large?: boolean;
  display?: boolean;
  center?: boolean;
  tone?: string;
}) {
  const [width, measure] = useState(0);
  const screen = useWindowDimensions();
  const target = display ? (screen.width < 352 ? 25 : 28) : large ? faces.balance.fontSize : faces.section.fontSize;
  // Android fits the native glyphs. RN Web ignores adjustsFontSizeToFit.
  const fit =
    Platform.OS === 'web' && width > 0 && value.length > 4
      ? Math.min(target, Math.floor(width / (value.length * 0.58)))
      : undefined;
  return (
    <Animated.View
      key={value}
      style={center ? { alignSelf: 'stretch' } : undefined}
      onLayout={Platform.OS === 'web' ? (e) => measure(e.nativeEvent.layout.width) : undefined}
      entering={FadeInUp.duration(motion.quick).reduceMotion(ReduceMotion.System)}
    >
      <T
        face={large ? 'balance' : 'section'}
        adjustsFontSizeToFit
        numberOfLines={1}
        tone={tone}
        style={[
          display && { fontSize: target },
          center && { textAlign: 'center' },
          fit ? { fontSize: fit, letterSpacing: fit > 24 ? -1 : 0 } : undefined,
        ]}
      >
        {value}
      </T>
    </Animated.View>
  );
}
export function Progress({ fraction, tone = colors.accent }: { fraction: number; tone?: string }) {
  const bar = useAnimatedStyle(() => ({
    width: withTiming((Math.min(1, Math.max(0, fraction)) * 100 + '%') as `${number}%`, {
      duration: motion.duration,
      easing: motion.ease,
    }),
  }));
  return (
    <View style={{ height: 6, backgroundColor: colors.border, overflow: 'hidden', borderRadius: radius.round }}>
      <Animated.View style={[{ height: '100%', borderRadius: radius.round, backgroundColor: tone }, bar]} />
    </View>
  );
}
export function Loading({ label }: { label?: string }) {
  return (
    <View style={[s.row, { justifyContent: 'center', minHeight: sizes.touch }]}>
      <ActivityIndicator accessibilityLabel="Memuat" color={colors.accent} />
      {label && <T tone={colors.muted}>{label}</T>}
    </View>
  );
}
export function Empty({ title, icon: Icon }: { title: string; icon: LucideIcon }) {
  return (
    <View style={[s.row, { paddingVertical: space.md }]}>
      <View style={s.icon}>
        <Icon size={sizes.icon} color={colors.muted} />
      </View>
      <T tone={colors.muted} style={s.grow}>
        {title}
      </T>
    </View>
  );
}
