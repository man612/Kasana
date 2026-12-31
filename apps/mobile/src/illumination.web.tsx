import { WithSkiaWeb } from '@shopify/react-native-skia/lib/module/web';

import type { LightProps } from './reflector';
export default function Illumination(props: LightProps) {
  return (
    <WithSkiaWeb<LightProps>
      opts={{ locateFile: () => '/canvaskit.wasm' }}
      getComponent={() => import('./reflector')}
      componentProps={props}
    />
  );
}
