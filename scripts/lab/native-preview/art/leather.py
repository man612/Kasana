# Original parametric pocket. Units in dp at reference width.
import numpy as np
from scipy.ndimage import gaussian_filter, zoom
from scipy.spatial import cKDTree
from PIL import Image
rng=np.random.default_rng(64)
s=4
W,H=358,222
y,x=np.mgrid[:H*s,:W*s].astype(float)/s
def noise(r):
    out=zoom(rng.normal(size=(int(H/r)+2,int(W/r)+2)),(r*s,r*s),order=3)
    return out[:H*s,:W*s]
def bell(d,b):return np.exp(-(d/b)**2)
def sat(d):return d.clip(0,1)
def ramp(d):
    a=sat(d)
    return a*a*(3-2*a)
def roundbox(x,y,w,h,r):
    a=abs(x-w*.5)-w*.5+r
    b=abs(y-h*.5)-h*.5+r
    return r-np.hypot(a.clip(0),b.clip(0))-np.minimum(np.maximum(a,b),0)
def grain(scale):
    p=(rng.random((int((W+10)*(H*1.24+10)/scale**2),2))*[W+10,H*1.24+10])-5
    d=cKDTree(p).query(np.dstack((x+noise(1.7)*.14,y*1.24+noise(.93)*.13)),k=2)[0]
    return np.tanh((d[:,:,1]-d[:,:,0])/(scale*.35))
def shade(z):
    dy,dx=np.gradient(z*s)
    return (.46*dx+.62*dy+.635)/np.sqrt(1+dx**2+dy**2)
# Cured grain with fine pores, burnished ridge and inset stitch channel
g=grain(2.55)*.245+grain(.99)*.075+noise(.41)*.019+noise(5)*.025
g=gaussian_filter(g,.62)
def edge(x):
    return 11+26*ramp((x-31)/105)*ramp((W-31-x)/105)
d=np.minimum(y-edge(x),roundbox(x,y-11,W,H-11,21))
d0=np.minimum(x,W-x)
bead=2.65
z=g*(.45+.55*ramp(d/5))+1.34*ramp(d/3.7)+1.32*ramp(d/16)+.37*bell(d-1,.48)-.4*bell(d-2,.45)-.29*bell(d-6.5,.92)
lighting=shade(z)
grainlight=(lighting-.635)*71+(lighting.clip(0)**14)*51
pool=12*bell(x-46,162)*bell(y-10,108)+4*bell(x-330,120)
base=(31+pool+noise(40)*.8+noise(.22)*1.3+grainlight+6*bell(d-3,7)-9*bell(d-6.5,1.24)-15*bell(d,1.2)-12*bell(d-2,.46))
v=np.dstack([base*.91,base*.97,base*1.04])
# Saddle-stitched seam: parametric arclength with rounded corners
px=np.linspace(21,W-21,900)
py=edge(px)+6.5
curve=[(px,py)]
def arc(cx,cy,a):
    t=np.linspace(a,a+np.pi/2,80)[1:]
    curve.append((cx+14.5*np.cos(t),cy+14.5*np.sin(t)))
arc(W-21,32,-np.pi/2)
curve.append(([W-6.5],[H-21]))
arc(W-21,H-21,0)
curve.append(([21],[H-6.5]))
arc(21,H-21,np.pi/2)
curve.append(([6.5],[32]))
arc(21,32,np.pi)
X,Y=[np.concatenate(a) for a in zip(*curve)]
L=np.r_[0,np.cumsum(np.hypot(np.diff(X),np.diff(Y)))]
for start in np.arange(0,L[-1],L[-1]/round(L[-1]/5.65)):
    a,b=np.interp([start,start+4.55],L,X)
    c,e=np.interp([start,start+4.55],L,Y)
    ix=np.s_[max(0,int((min(c,e)-2)*s)):int((max(c,e)+2)*s), max(0,int((min(a,b)-2)*s)):int((max(a,b)+2)*s)]
    angle=np.arctan2(e-c,b-a)-.094
    u=x[ix]-(a+b)*.5
    w=y[ix]-(c+e)*.5
    along=u*np.cos(angle)+w*np.sin(angle)
    cross=-u*np.sin(angle)+w*np.cos(angle)
    dist=np.hypot((abs(along)-1.84).clip(0),cross)
    v[ix]*=(1-.9*bell(np.hypot(abs(along)-2.24,cross),.85)-.42*bell(dist,.88)).clip(.12,1)[:,:,None]
    thread=(.35+.65*bell(cross+.18,.39))*(.87+.13*np.sin(9*along+5*cross))*(1-.5*bell(abs(along)-2.16,.5))
    amount=sat((.6-dist)*4)[:,:,None]
    v[ix]=v[ix]*(1-amount)+amount*thread[:,:,None]*[173,168,148]
def save(name,rgb,alpha):
    img=Image.fromarray(np.dstack((rgb,alpha*255)).clip(0,255).astype('uint8'))
    height=78 if name=="folio_lining" else H
    img=img.crop((0,0,W*s,height*s))
    img.resize((W*3,height*3),Image.Resampling.LANCZOS).save(name+'.webp',quality=94,method=6)
    img.resize((W,height),Image.Resampling.LANCZOS).save('./'+name+'.png')
shadow=.82*ramp((60-y)/18)*np.exp(-abs(d)/4.7)*ramp((d+11)/5)
save('folio_pocket',np.where((d>=0)[:,:,None],v,0),np.where(d>=0,1,shadow))
d=roundbox(x,y-4,W,H-4,22)
v=40+shade(g+.78*bell(d-1.6,.8)+1.4*ramp(d/6))*55-29-22*ramp(d/11)+noise(.3)
save('folio_lining',np.dstack([v*.93,v*.98,v*1.05]),sat(d*4))
