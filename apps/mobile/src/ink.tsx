import { Image, View } from 'react-native';
import Animated, { type SharedValue, useAnimatedStyle } from 'react-native-reanimated';

import { original, styles, type Look, type Part } from './oyen';

const parts = Object.keys(styles) as Part[];
export const wearsOriginal = (look: Look) => parts.every((key) => look[key] === original[key]);

// One transparent atlas. Each cel contains the entire drawing down to
// the fingertips, so it can stay planted at the seam as the pose changes.
export function PocketInk({
  size,
  asleep,
  happy,
  watching,
  blink,
  gaze,
  tether,
  animate,
}: {
  size: number;
  asleep: boolean;
  happy: boolean;
  watching: boolean;
  blink: SharedValue<number>;
  gaze?: SharedValue<number>;
  tether?: SharedValue<number>;
  animate: boolean;
}) {
  const width = Math.round(size * 1.4);
  const height = (width * 2) / 3;
  const cel = useAnimatedStyle(() => {
    const glance = animate && (Math.abs(gaze?.get() ?? 0) > 0.32 || (tether?.get() ?? 0) > 0.08);
    const eyesShut = asleep || (animate && !happy && blink.get() < 0.46);
    const right = eyesShut || (!happy && (watching || glance));
    return { transform: [{ translateX: right ? -width : 0 }, { translateY: eyesShut || happy ? -height : 0 }] };
  });
  return (
    <View style={{ width, height, overflow: 'hidden' }}>
      <Animated.View style={[{ width: width * 2, height: height * 2 }, cel]}>
        <Image
          accessible={false}
          source={require('../assets/ink/oyen.webp')}
          fadeDuration={0}
          style={{ width: '100%', height: '100%' }}
        />
      </Animated.View>
    </View>
  );
}

// Optical centers are expressed in cells, not pixels. They leave a small
// gutter so an adjacent picture never appears in a narrow row.
const icons = new Map<string, [number, number, number]>([
  ['food', [2, 0.54, 0.53]],
  ['transportation', [2, 1.43, 0.53]],
  ['income', [2, 0.52, 1.46]],
  ['financial-expenses', [2, 1.42, 1.46]],
  ['shopping', [3, 0.54, 0.55]],
  ['housing', [3, 1.46, 0.56]],
  ['vehicle', [3, 2.4, 0.6]],
  ['life', [3, 0.54, 1.5]],
  ['communication', [3, 1.45, 1.5]],
  ['investments', [3, 2.39, 1.5]],
  ['other', [3, 0.52, 2.44]],
  ['transfer', [3, 1.45, 2.44]],
]);

export function LedgerInk({ category, size = 40 }: { category: string; size?: number }) {
  const [grid, x, y] = icons.get(category) ?? [3, 2.39, 2.44];
  const cell = Math.round(size * 1.08);
  return (
    <View pointerEvents="none" style={{ width: size, height: size, overflow: 'hidden' }}>
      <Image
        source={grid === 2 ? require('../assets/ink/ledger.webp') : require('../assets/ink/categories.webp')}
        accessible={false}
        fadeDuration={0}
        style={{
          position: 'absolute',
          width: cell * grid,
          height: cell * grid,
          left: Math.round(size / 2 - cell * x),
          top: Math.round(size / 2 - cell * y),
        }}
      />
    </View>
  );
}
