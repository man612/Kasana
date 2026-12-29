import subprocess as sp,time,re,os,sys,io,statistics as st,math,xml.etree.ElementTree as ET
from pathlib import Path
P='id.lajur.studio.preview'
def adb(*args):
    return sp.check_output([os.path.expandvars(r'%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe'),'-s',os.environ['ANDROID_SERIAL'],*args],timeout=20)
def sh(s): return adb('shell',s).decode('utf8','replace').strip()
def focus():
    if P not in sh('dumpsys window | grep mCurrentFocus'): raise RuntimeError('Not foreground')
def act(cmd,wait=.48):
    focus()
    sh('input '+cmd)
    time.sleep(wait)
def tap(x,y,wait=.48):act(f'tap {x} {y}',wait)
def shot(name):
    focus()
    data=adb('exec-out','screencap','-p')
    Path(name+'.png').write_bytes(data)
    try:
        from PIL import Image
        Image.open(io.BytesIO(data)).convert("RGB").resize((324,720)).save(name+'.jpg',quality=84)
    except ImportError:pass
def ui(name):
    focus()
    s=sh('uiautomator dump /data/local/tmp/lajur-studio-ui.xml >/dev/null && cat /data/local/tmp/lajur-studio-ui.xml')
    root=ET.fromstring(s)
    nodes={}
    for n in root.iter('node'):
        if n.get('package')!=P:continue
        t=n.get('text') or n.get('content-desc')
        if not t:continue
        x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
        nodes[t]=((x+r)//2,(y+b)//2)
    Path(name+'.txt').write_text(str(nodes),encoding='utf8')
    return nodes
def show(name,limit=16):
    shot(name)
    u=ui(name)
    print(name, list(u.items())[:limit],flush=True)
    return u
def latency(layer):
    data=sh("dumpsys SurfaceFlinger --latency '"+layer+"'")
    return [int(x.split()[1]) for x in data.splitlines()[1:] if len(x.split())==3 and 0<int(x.split()[1])<9223372036854775807]
def measure(name,x=605,z=112,y=480,duration=560):
    focus()
    layers=[l for l in sh('dumpsys SurfaceFlinger --list').splitlines() if P+'/lajur.studio.MainActivity#' in l and 'InputSink' not in l and 'ActivityRecord{' not in l]
    if not layers: raise RuntimeError('layer missing')
    layer=next((l for l in layers if 'BLAST' in l),layers[-1])
    sh('dumpsys gfxinfo '+P+' reset >/dev/null')
    m=re.search(r'\{('+re.escape(P)+r'/[^ ]+#\d+)',layer)
    if m:layer=m[1]
    prev=latency(layer)
    act(f'swipe {x} {y} {z} {y} {duration}',.34)
    now=latency(layer)
    ts=sorted(set(t for t in now if t>max(prev,default=0)))
    Path(name+'.sf').write_text(layer+'\n'+str(ts))
    gfx=sh('dumpsys gfxinfo '+P+' framestats')
    Path(name+'.gfx').write_text(gfx,encoding='utf8')
    def report(kind,ts):
        dif=[(b-a)/1e6 for a,b in zip(ts,ts[1:])]
        if not dif:return ''
        return '%s n%d %.1ffps %.1fms p95=%.1f max=%.1f >12.5=%d'%(kind,len(ts),1000/st.mean(dif),st.median(dif),sorted(dif)[math.ceil(len(dif)*.95)-1],max(dif),sum(x>12.5 for x in dif))
    rows=[l.split(',') for l in gfx.splitlines() if re.match(r'^0,\d+,',l)]
    if rows:
        h=next(l.split(',') for l in gfx.splitlines() if l.startswith('Flags,'))
        def col(k):return sorted(set(int(l[h.index(k)]) for l in rows if 0<int(l[h.index(k)])<9223372036854775807)) if k in h else []
        r=report('app',col('Vsync'))+' '+report('present',col('DisplayPresentTime'))
    else:r='-'
    print(name,report('SF',ts),r,re.findall(r'^Janky frames:.*',gfx,re.M)[:1],flush=True)
