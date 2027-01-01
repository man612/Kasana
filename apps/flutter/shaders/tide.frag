#include <flutter/runtime_effect.glsl>
uniform vec2 size;
uniform float impulse;
uniform float direction;
out vec4 fragColor;

// Two cut-paper edges. Everything is opaque except for one pixel of AA.
void main() {
  vec2 p = FlutterFragCoord().xy;
  vec2 q = p / size;
  float x = q.x - .5;
  float swell = exp(-18.0*x*x);
  float edge = size.y - (size.y < 150.0 ? 17.0 - 11.0*swell : 34.0 - 21.0*swell);
  edge += impulse * (4.0 + 6.0 * sin(8.0*x + direction*1.7));
  vec3 ink = vec3(54., 92., 225.) / 255.;
  float hill = .75 - .28 * cos(q.x*4.0 - 3.65 + impulse*.22);
  float distanceToFold = p.y - size.y*hill;
  vec3 lapis = vec3(33., 65., 184.) / 255.;
  vec3 color = mix(ink,lapis,smoothstep(-.55,.55,distanceToFold));
  color = mix(color, vec3(.099,.187,.49), smoothstep(edge-5.,edge-4.,p.y));
  float a = 1. - smoothstep(edge-.5,edge+.5,p.y);
  fragColor = vec4(color*a,a);
}
