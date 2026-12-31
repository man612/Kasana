// Adapted from Kinetik Status Button. MIT license and attribution in kinetik.ts.
// Keep the press target fixed. The outbox owns acknowledgement, so loading never
// resolves to a check mark here. The sheet can close on a queued write.
import { ArrowRight, ArrowUpRight, RotateCcw } from 'lucide-react-native';
import { useContext, useEffect } from 'react';
import { ActivityIndicator, Pressable, View, useWindowDimensions } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

import { tick } from './motion';
import { Accent, T, accents, colors, s } from './ui';

export function EntryAction({
  review,
  busy,
  action,
  disabled,
  failed,
  onPress,
}: {
  review: boolean;
  busy: boolean;
  action: string;
  disabled: boolean;
  failed: boolean;
  onPress: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const accent = useContext(Accent),
    blue = accent === accents.blue;
  const reduced = useReducedMotion();
  const pressed = useSharedValue(0),
    loading = useSharedValue(0);
  useEffect(() => {
    loading.set(reduced ? Number(busy) : withTiming(Number(busy), { duration: 140 }));
  }, [busy, loading, reduced]);
  const press = (down: boolean) => {
    pressed.set(
      reduced ? 0 : withSpring(Number(down), down ? { stiffness: 520, damping: 38 } : { stiffness: 260, damping: 22 }),
    );
  };
  const shell = useAnimatedStyle(() => ({ transform: [{ scale: 1 - pressed.get() * 0.017 }] }));
  const icon = useAnimatedStyle(() => ({
    transform: [{ translateX: pressed.get() * 2 }, { scale: 1 - pressed.get() * 0.11 - loading.get() * 0.07 }],
  }));
  const Icon = failed ? RotateCcw : review ? ArrowUpRight : ArrowRight;
  const vivid = accent === accents.vivid;
  const dark = blue || vivid;
  const text = accent.glyph;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={action}
      accessibilityState={{ busy, disabled }}
      disabled={disabled}
      style={[fontScale <= 1.18 && s.grow, { minHeight: 56, opacity: disabled && !busy ? 0.46 : 1 }]}
      onPressIn={() => press(true)}
      onPressOut={() => press(false)}
      onPress={() => {
        if (!reduced) tick();
        onPress();
      }}
    >
      <Animated.View
        style={[
          s.spread,
          {
            flexGrow: 1,
            paddingLeft: review && width < 350 ? 10 : 18,
            gap: 4,
            paddingRight: 6,
            paddingVertical: 6,
            borderRadius: 29,
            backgroundColor: accent.action,
          },
          shell,
        ]}
      >
        <T face="button" tone={text} style={{ flexShrink: 1 }}>
          {action}
        </T>
        <Animated.View
          style={[
            {
              width: review && width < 350 ? 36 : 44,
              height: review && width < 350 ? 36 : 44,
              borderRadius: 22,
              backgroundColor: dark ? colors.paper : colors.ink,
              alignItems: 'center',
              justifyContent: 'center',
            },
            icon,
          ]}
        >
          {busy ? (
            reduced ? (
              <View style={{ width: 12, height: 2, backgroundColor: dark ? accent.action : colors.paper }} />
            ) : (
              <ActivityIndicator color={dark ? accent.action : colors.paper} />
            )
          ) : (
            <Icon size={20} color={dark ? accent.action : colors.paper} strokeWidth={2.2} />
          )}
        </Animated.View>
      </Animated.View>
    </Pressable>
  );
}
