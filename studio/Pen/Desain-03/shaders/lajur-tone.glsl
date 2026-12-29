precision highp float;
/** @resolution */
uniform vec2 r;
/** @content */
uniform sampler2D obj;
void main(){vec4 c=texture2D(obj,gl_FragCoord.xy/r);gl_FragColor=vec4(vec3(dot(c.rgb,vec3(.3,.59,.11))),c.a);}