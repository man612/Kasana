// The same SkSL runs on Android Skia and on CanvasKit in Expo's browser tests.
import { Canvas, Fill, Shader, Skia } from '@shopify/react-native-skia';
import { useEffect, useState } from 'react';
import { AppState, StyleSheet, View } from 'react-native';
import {
  cancelAnimation,
  Easing,
  useDerivedValue,
  useReducedMotion,
  useSharedValue,
  withRepeat,
  withTiming,
} from 'react-native-reanimated';

// Two stationary, broad lamps over a brushed, slightly curved graphite surface.
// Only the roughness and irradiance change. Outputs premultiplied alpha.
const source = Skia.RuntimeEffect.Make(`
uniform float2 size;
uniform float phase;
uniform float blue;
uniform float3 tint;
float grain(float2 p) {
  float3 q=fract(float3(p.xyx)*float3(.1031,.1030,.0973));
  q+=dot(q,q.yzx+33.33);
  return fract((q.x+q.y)*q.z)-.5;
}
half4 main(float2 coord){
  float2 uv=coord/size;
  float2 p=float2((uv.x-.5)*1.9,uv.y*1.54);
  float g=grain(floor(coord*1.6));
  float3 n=normalize(float3(-.15*p.x,.17*p.y+.019*g,1.0));
  float3 a=float3(-.34,-.35,.81)-float3(p,0.);
  float3 b=float3(.51,-.06,.54)-float3(p,0.);
  float3 h=normalize(normalize(a)+float3(0.,0.,1.));
  float diffuse=max(dot(n,normalize(a)),0.)/(.7+dot(a,a));
  float spec=pow(max(dot(n,h),0.),19.+phase*8.);
  float rim=max(dot(n,normalize(b)),0.)/(1.+dot(b,b));
  float mask=1.-smoothstep(.2,1.,uv.y);
  float3 cold=mix(float3(.92,.946,1.),tint,blue);
  float3 reflected=(diffuse*(.15+.11*phase)+spec*(.12+.09*phase))*cold
     +rim*(.09-.038*phase)*mix(float3(.9,.91,.94),float3(.32,.4,.89),blue);
  reflected+=float3((.009+.019*diffuse)*g);
  reflected+=float3(.24*exp(-coord.y*1.65)*diffuse);
  float3 rgb=clamp(reflected*mask,0.,1.);
  return half4(rgb,max(max(rgb.r,rgb.g),rgb.b));
}`);
const lamps = { dashboard: [0.045, 0.49, 0.97], sheet: [0.24, 0.42, 0.69], mono: [0.2, 0.5, 1] };
export type LightProps = { blue: boolean; paused?: boolean; tint?: keyof typeof lamps };
export default function Reflector({ blue, paused, tint = 'mono' }: LightProps) {
  const reduced = useReducedMotion();
  const phase = useSharedValue(0.38);
  const [size, setSize] = useState([0, 0]);
  useEffect(() => {
    const sync = (state: string) => {
      cancelAnimation(phase);
      if (reduced) {
        phase.value = 0.38;
        return;
      }
      if (state === 'active' && !paused) {
        const next = phase.value > 0.5 ? 0.12 : 0.88;
        phase.value = withRepeat(withTiming(next, { duration: 10900, easing: Easing.inOut(Easing.sin) }), -1, true);
      }
    };
    sync(AppState.currentState ?? 'active');
    const sub = AppState.addEventListener('change', sync);
    return () => {
      sub.remove();
      cancelAnimation(phase);
    };
  }, [reduced, paused, phase]);
  const lamp = lamps[tint];
  const uniforms = useDerivedValue(
    () => ({ size, tint: lamp, blue: blue ? 1 : 0, phase: phase.value }),
    [size, lamp, blue, phase],
  );
  return (
    <View
      style={StyleSheet.absoluteFill}
      pointerEvents="none"
      onLayout={(e) => {
        const { width, height } = e.nativeEvent.layout;
        setSize([width, height]);
      }}
    >
      <Canvas style={StyleSheet.absoluteFill}>
        {source && size[0] > 0 && size[1] > 0 && (
          <Fill>
            <Shader source={source} uniforms={uniforms} />
          </Fill>
        )}
      </Canvas>
    </View>
  );
}
