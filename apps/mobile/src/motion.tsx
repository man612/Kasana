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
  onPress,
  ...props
}: Omit<PressableProps, 'style'> & { style?: StyleProp<ViewStyle>; feedback?: boolean }) {
  const reduced = useReducedMotion();
  const down = useSharedValue(0);
  const disabled = props.disabled;
  const response = useAnimatedStyle(() => ({
    opacity: disabled ? 0.46 : 1 - down.value * 0.24,
    transform: [{ scale: 1 - down.value * (reduced ? 0 : 0.039) }],
  }));
  return (
    <Touch
      {...props}
      onPressIn={() => {
        down.value = withTiming(1, { duration: 76 });
      }}
      onPressOut={() => {
        down.value = withSpring(0, motion.spring);
      }}
      onPress={(event) => {
        if (feedback && !reduced) tick();
        onPress?.(event);
      }}
      style={[style, response]}
    />
  );
}
