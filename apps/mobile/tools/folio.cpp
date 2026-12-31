// LAJUR original pocket. Orthographic relief renderer in dp. Offline only.
// c++ -O3 -std=c++17 folio.cpp -o /tmp/folio
// /tmp/folio | convert -size 2160x1056 -depth 8 rgba:- -resize 1080x528 -quality 95 ../assets/folio/indigo.webp
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdint>
using namespace std;
double sq(double v){return v*v;}
double sat(double v){return clamp(v,0.,1.);}
double smooth(double v){v=sat(v);return v*v*(3-2*v);}
double hash2(int x,int y){
    uint32_t a=x*0x9e3779b9u+y*0x85ebca6bu;
    a=(a^(a>>16))*0x7feb352du;a=(a^(a>>15))*0x846ca68bu;
    return ((a^(a>>16))&65535)/65535.;
}
double noise(double x,double y){
    int i=floor(x),j=floor(y);
    double a=smooth(x-i),b=smooth(y-j);
    return ((1-a)*hash2(i,j)+a*hash2(i+1,j))*(1-b)+((1-a)*hash2(i,j+1)+a*hash2(i+1,j+1))*b;
}
// Continuous scoop, rounded corners, positive inside.
double rim(double x,double y){
    double u=abs(x-180), t=4.5+20*(1-smooth((u-28)/113));
    double a=u-151, b=max(25+t-y,y-147.);
    return 29-min(0.,max(a,b))-sqrt(sq(max(a,0.))+sq(max(b,0.)));
}
double grain(double x,double y){
    double u=x+.34*noise(x/4,y/4),v=y+.35*noise(x/5,y/5);
    // Two interlocking diagonals of pressed calfskin.
    return .38*sin(4.5*u+5.7*v)+.25*cos(5.8*v-4.7*u)+noise(u*2.8,v*2.8)+.55*noise(u*5,v*5);
}
double relief(double x,double y,double d){
    return 2.3*sqrt(1-sq(1-sat(d/3.4)))+.6*smooth((d-9)/6)
        -.21*exp(-sq((d-3.6)/.65))-.33*exp(-sq((d-7.2)/1.2))
        -.13*exp(-sq((d-10)/.52))+.093*grain(x,y)+.15*noise(x/7,y/6);
}
double thread(double x,double y,double d){
    // Arc-length around the perimeter, including the four turns.
    double u=abs(x-180),r=21.8,q;
    if(u<=151)q=y<90 ? u+2.55*smooth((u-28)/113) : 151+2.55+M_PI*r+120+151-u;
    else if(y<27)q=153.55+r*atan2(u-151,27-y);
    else if(y>147)q=153.55+120+r*(M_PI-atan2(u-151,y-147));
    else q=153.55+M_PI*r/2+y-27;
    double s=fmod(q+2.75,5.5)-2.75,v=d-7.2-.11*s;
    double t=sqrt(sq(max(0.,abs(s)-1.64))+sq(v));
    double holes=exp(-sq((abs(s)-2)/.75)-sq(v/.86));
    double fiber=9*sin(10*s+9*v)+5*cos(17*s-5*v);
    return -24*holes-17*exp(-sq((t-.61)/.24))
        +smooth((.6-t)/.27)*(63+fiber-18*v-18*holes);
}
int main(){
    const int scale=6;
    for(int j=0;j<176*scale;j++)for(int i=0;i<360*scale;i++){
        double x=(i+.5)/scale,y=(j+.5)/scale,d=rim(x,y);
        auto write=[](double v){putchar(int(clamp(v,0.,255.)));};
        if(d<0){write(0);write(0);write(0);write(0);continue;}
        auto h=[](double x,double y){return relief(x,y,rim(x,y));};
        double dx=(h(x+.12,y)-h(x-.12,y))/.24,dy=(h(x,y+.12)-h(x,y-.12))/.24;
        double inv=1/sqrt(1+dx*dx+dy*dy);
        double sun=(.46*dx+.74*dy+.48)*inv;
        double spec=pow(max(0.,(.31*dx+.51*dy+.801)*inv),24);
        double fill=pow(max(0.,(-.62*dx+.34*dy+.707)*inv),15);
        double key=exp(-sq((x-53)/184)-sq(y/112)),bounce=exp(-sq((x-339)/82)-sq(y/100));
        double light=9+8*key+6*bounce+sun*(12+12*key)+spec*(32+118*key)+fill*(18+58*bounce)
            -8*exp(-sq((d-7)/2))-5*exp(-sq((d-3.5)/.9))+2*noise(x*.51,y*.51)+thread(x,y,d);
        double dye=(.8+.3*key+.25*bounce)*(.6+.4*smooth(d/3));
        double charcoal=light*.93+10*dye;
        write(charcoal);write(charcoal);write(charcoal);write(255);
    }
}
