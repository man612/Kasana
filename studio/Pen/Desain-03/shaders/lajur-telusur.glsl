precision highp float;
/** @resolution */
uniform vec2 res;
/** @mouse */
uniform vec2 pointer;
/** @content */
uniform sampler2D page;
/** @label Angka harian */
uniform sampler2D daily;
/**
 * @label Hari terpilih
 * @default 0
 * @range 0,14
 */
uniform float day;
/**
 * @label Cahaya penunjuk
 * @color
 * @default #FFEECC
 */
uniform vec3 light;
void main(){
 vec2 uv=gl_FragCoord.xy/res;
 vec2 m=pointer/res;
 vec2 p=vec2(uv.x,1.-uv.y)*vec2(390.,350.);
 vec4 src=texture2D(page,uv);
 float i=clamp(floor((m.x*390.-24.)/342.*13.+.5),0.,13.);
 if(day>0.) i=floor(day+.5)-1.;
 float x=24.+342.*i/13.;
 float y=217.+(i<.5?72.:i<2.5?15.:i<6.5?20.7:i<10.5?24.52:i<11.5?45.61:i<12.5?47.89:54.16);
 bool activeDay=day>0. || (m.x>.01 && m.x<.99 && m.y>.016 && m.y<.39);
 if(activeDay){
 if(p.y<216.){
 vec2 pt=p-vec2(20.,105.);
 if(pt.x>=0.&&pt.x<350.&&pt.y>=0.&&pt.y<110.){
 vec2 off=vec2(mod(i,2.)*350.,floor(i/2.)*110.);
 vec2 samplePos=(pt+off)/vec2(700.,770.);
 src=texture2D(daily,vec2(samplePos.x,1.-samplePos.y));
 } else src=vec4(0.);
 } else {
 float d=length(p-vec2(x,y));
 float line=(1.-smoothstep(.35,1.1,abs(p.x-x)))*smoothstep(215.,y,p.y)*(1.-smoothstep(303.,330.,p.y));
 float a=min(1.,.8*line+.26*exp(-abs(p.x-x)*.12)+(1.-smoothstep(4.,5.,d)));
 src=vec4(light*a,a)+src*(1.-a);
 }
 }
 gl_FragColor=src;
}