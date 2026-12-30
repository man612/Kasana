import { X, type LucideIcon } from 'lucide-react-native';
import { useEffect, useState, type ReactNode } from 'react';
import {
  AppState,
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
  type TextInputProps,
  type TextProps,
  type ViewProps,
} from 'react-native';
import Animated, { FadeInDown, ReduceMotion } from 'react-native-reanimated';
import { SafeAreaView } from 'react-native-safe-area-context';
import Svg, { Path } from 'react-native-svg';

export const colors = {
  bg: '#0C1016',
  panel: '#161C25',
  raised: '#212A37',
  border: '#2B3542',
  text: '#F2F6FB',
  muted: '#A1ACBE',
  mint: '#7DECC0',
  expense: '#FF9B8D',
  lavender: '#BBB3FF',
  ink: '#0A201B',
  veil: '#030609AB',
};
export const space = { xs: 4, sm: 8, md: 12, lg: 16, xl: 22, xxl: 30 };
export const radius = { control: 14, card: 22, round: 99 };
export const sizes = { icon: 21, smallIcon: 17, touch: 46 };
export const motion = { duration: 240, step: 38, damping: 20, stiffness: 190 };
const faces = StyleSheet.create({
  title: { fontSize: 28, letterSpacing: -1, fontWeight: '700' },
  balance: { fontSize: 35, letterSpacing: -1.4, fontWeight: '700', fontVariant: ['tabular-nums'] },
  section: { fontWeight: '600', fontSize: 18, letterSpacing: -0.35 },
  body: { fontSize: 15, lineHeight: 21 },
  button: { fontSize: 15, fontWeight: '600' },
  caption: { fontSize: 13, lineHeight: 18 },
  label: { fontSize: 11, fontWeight: '600', letterSpacing: 1.3 },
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
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: colors.border,
  },
  field: {
    color: colors.text,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radius.control,
    backgroundColor: colors.panel,
    fontSize: 16,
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
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: 54, gap: space.xs },
  dock: {
    paddingHorizontal: space.md,
    paddingVertical: space.sm,
    borderTopColor: colors.border,
    borderTopWidth: StyleSheet.hairlineWidth,
    backgroundColor: colors.bg,
  },
});
export function T({
  face = 'body',
  tone = colors.text,
  style,
  ...props
}: TextProps & { face?: keyof typeof faces; tone?: string }) {
  return <Text {...props} style={[faces[face], { color: tone }, style]} />;
}
export function Card({ style, ...props }: ViewProps) {
  return <View {...props} style={[s.panel, style]} />;
}
export function Enter({ children, i = 0 }: { children: ReactNode; i?: number }) {
  return (
    <Animated.View
      entering={FadeInDown.duration(motion.duration)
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
  disabled = false,
  iconOnly = false,
}: {
  title: string;
  icon?: LucideIcon;
  onPress: () => void;
  variant?: 'primary' | 'soft' | 'link';
  disabled?: boolean;
  iconOnly?: boolean;
}) {
  const tone = variant === 'primary' ? colors.ink : variant === 'soft' ? colors.text : colors.mint;
  return (
    <Pressable
      disabled={disabled}
      accessibilityRole="button"
      accessibilityLabel={title}
      onPress={onPress}
      style={({ pressed }) => [
        s.touch,
        {
          paddingHorizontal: iconOnly || variant === 'link' ? 0 : space.lg,
          backgroundColor: variant === 'primary' ? colors.mint : variant === 'soft' ? colors.raised : 'transparent',
          opacity: disabled ? 0.45 : pressed ? 0.65 : 1,
        },
      ]}
    >
      {Icon && <Icon size={sizes.icon} color={tone} />}
      {!iconOnly && (
        <T face="button" tone={tone}>
          {title}
        </T>
      )}
    </Pressable>
  );
}
export function Field({ title, style, ...props }: TextInputProps & { title: string }) {
  return (
    <View style={{ gap: space.sm }}>
      <T face="caption" tone={colors.muted}>
        {title}
      </T>
      <TextInput
        accessibilityLabel={title}
        placeholderTextColor={colors.muted}
        selectionColor={colors.mint}
        keyboardAppearance="dark"
        {...props}
        style={[s.field, style]}
      />
    </View>
  );
}
export function Choices({
  title,
  items,
  value,
  select,
}: {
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
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.sm }}>
        {Object.entries(items).map(([key, label]) => (
          <Pressable
            key={key}
            accessibilityRole="radio"
            accessibilityState={{ checked: value === key }}
            onPress={() => select(key)}
            style={[
              s.touch,
              {
                minHeight: 40,
                paddingHorizontal: space.md,
                borderRadius: radius.round,
                backgroundColor: key === value ? colors.mint : colors.raised,
              },
            ]}
          >
            <T face="caption" tone={value === key ? colors.ink : colors.text}>
              {label}
            </T>
          </Pressable>
        ))}
      </View>
    </View>
  );
}
export function Sheet({
  title,
  close,
  children,
  concealed = false,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
  concealed?: boolean;
}) {
  const [revealed, reveal] = useState(false);
  useEffect(() => {
    if (!concealed || !revealed) return;
    const sub = AppState.addEventListener('change', (state) => {
      if (state !== 'active') reveal(false);
    });
    return () => sub.remove();
  }, [concealed, revealed]);
  return (
    <Modal visible transparent animationType="none" onRequestClose={close}>
      <SafeAreaView style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: colors.veil }}>
        <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={{ maxHeight: '95%' }}>
          <Animated.View
            entering={FadeInDown.duration(motion.duration).reduceMotion(ReduceMotion.System)}
            style={{
              flexShrink: 1,
              backgroundColor: colors.bg,
              borderTopLeftRadius: radius.card,
              borderTopRightRadius: radius.card,
            }}
          >
            <ScrollView contentContainerStyle={s.body} keyboardShouldPersistTaps="handled">
              <View style={s.spread}>
                <T face="section">{title}</T>
                <Button title="Tutup" variant="soft" iconOnly icon={X} onPress={close} />
              </View>
              {concealed && !revealed ? (
                <>
                  <T tone={colors.muted}>Nominal disembunyikan. Saldo di halaman lain tetap tersembunyi.</T>
                  <Button title="Tampilkan hanya di sini" onPress={() => reveal(true)} />
                </>
              ) : (
                children
              )}
            </ScrollView>
          </Animated.View>
        </KeyboardAvoidingView>
      </SafeAreaView>
    </Modal>
  );
}
export function Brand() {
  return (
    <View className="flex-row items-center" style={{ gap: space.md }}>
      <Svg width={30} height={30} viewBox="0 0 32 32">
        <Path d="M2 26L11 6H18L9 26Z M14 26L23 6H30L21 26Z" fill={colors.mint} />
      </Svg>
      <T face="title">
        Lajur
        <T face="title" tone={colors.mint}>
          .
        </T>
      </T>
    </View>
  );
}
export function Notice({ message }: { message?: string }) {
  return message ? (
    <T accessibilityRole="alert" tone={colors.expense}>
      {message}
    </T>
  ) : null;
}
