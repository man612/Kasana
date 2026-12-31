import * as Haptics from 'expo-haptics';
import { Platform, Pressable, type PressableProps, type StyleProp, type ViewStyle } from 'react-native';
import Animated, {
  Easing,
  ReduceMotion,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

export const motion = {
  duration: 240,
  step: 36,
  quick: 138,
  spring: { damping: 24, stiffness: 330, mass: 0.86, reduceMotion: ReduceMotion.System },
  ease: Easing.out(Easing.cubic),
};
export function tick() {
  if (Platform.OS === 'web') return;
  const feedback =
    Platform.OS === 'android'
      ? Haptics.performAndroidHapticsAsync(Haptics.AndroidHaptics.Segment_Tick)
      : Haptics.selectionAsync();
  void feedback.catch(() => undefined);
}
const Touch = Animated.createAnimatedComponent(Pressable);
export function Tap({
  style,
  feedback = false,
  anchored = false,
  onPress,
  ...props
}: Omit<PressableProps, 'style'> & { style?: StyleProp<ViewStyle>; feedback?: boolean; anchored?: boolean }) {
  const reduced = useReducedMotion();
  const down = useSharedValue(0);
  const disabled = props.disabled;
  const response = useAnimatedStyle(() => ({
    opacity: disabled ? 0.46 : 1 - down.value * 0.15,
    transform: anchored
      ? []
      : [{ translateY: reduced ? 0 : down.value * 1.4 }, { scale: 1 - down.value * (reduced ? 0 : 0.055) }],
  }));
  return (
    <Touch
      {...props}
      onPressIn={() => {
        down.value = reduced ? 1 : withTiming(1, { duration: 68 });
      }}
      onPressOut={() => {
        down.value = reduced ? 0 : withSpring(0, { ...motion.spring, damping: 19 });
      }}
      onPress={(event) => {
        if (feedback && !reduced) tick();
        onPress?.(event);
      }}
      style={[style, response]}
    />
  );
}
