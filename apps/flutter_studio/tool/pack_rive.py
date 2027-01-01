"""Pack locally rendered WebP poses as a self-contained Rive 7.0 artboard.

Schema: rive_native 0.1.7 runtime/include/rive/generated. Only the field
types used by Pipit are written. No network or editor files required.
"""
from pathlib import Path
import struct

def varint(n):
    return bytes([n]) if n<128 else bytes([128+n%128])+varint(n//128)

def record(kind, props):
    out=varint(kind)
    for key,v in props.items():
        out+=varint(key)
        if isinstance(v,(str,bytes)):
            data=v.encode() if isinstance(v,str) else v
            out+=varint(len(data))+data
        elif key in (7,8,13,14,15,18,70,207,208):
            out+=struct.pack('<f',v)
        else:
            out+=varint(v)
    return out+b'\x00'

poses='rest left right look blink sleep smile wave high'.split()
out=bytearray(b'RIVE'+bytes([7,0,0,0])+record(23,{}))
for i,name in enumerate(poses):
    data=Path('build/sprites',name+'.webp').read_bytes()
    out+=record(105,{203:name,204:i+1,207:224,208:252})
    out+=record(106,{212:data})
out+=record(1,{4:'Pipit',7:252,8:224})
out+=record(2,{4:'Pivot',5:0,13:126,14:112})
for i,name in enumerate(poses):
    out+=record(100,{4:name,5:1,206:i,18:float(i==0)})

def channel(prop, keys, linear=True):
    out.extend(record(26,{53:prop}))
    for frame,value in keys:
        out.extend(record(30,{67:frame,68:int(linear),70:value}))

clips={}
def animate(name, sequence, motion):
    clips[name]=[sequence,motion]
    out.extend(record(31,{55:name,56:60,57:60,59:0}))
    out.extend(record(25,{51:1}))
    for i,prop in enumerate([13,14,15]):
        channel(prop,[(pose[0],pose[i+1]+[126,112,0][i]) for pose in motion])
    for i,key in enumerate(poses):
        out.extend(record(25,{51:i+2}))
        channel(18,[(t,float(state==key)) for t,state in sequence],False)

zero=(0,0,0,0)
end=(60,0,0,0)
animate('Peek',[(0,'rest'),(16,'blink'),(22,'rest')],
        [zero,(15,0,2,0),(30,0,-5,-.045),(48,0,1,.008),end])
for dx,name in [(-1,'Left'),(1,'Right')]:
    animate(name,[(0,'rest'),(5,name.lower()),(43,'blink'),(50,'rest')],
        [zero,(12,dx*6,3,dx*.05),(20,dx*9,-2,dx*.09),(38,dx*8,-3,dx*.08),(50,-dx,1,-dx*.01),end])
animate('Sleep',[(0,'blink'),(12,'sleep')],[zero,(45,0,10,-.084),(60,0,10,-.084)])
animate('Listen',[(0,'look')],[zero,(14,0,5,.055),(37,0,-2,-.04),end])
animate('Smile',[(0,'smile')],[zero,(22,0,-8,-.08),(43,0,2,.03),end])
animate('Wave',[(0,'smile'),(7,'wave'),(12,'high'),(21,'wave'),(29,'high'),(38,'wave'),(45,'smile'),(54,'rest')],
     [zero,(7,0,3,.01),(14,0,-10,-.09),(22,1,-2,.05),(30,0,-8,-.082),(41,0,1,.018),(49,0,-3,0),end])
Path('assets/pipit.riv').write_bytes(out)
# Offline handoff for the optional Flutter-only build.
import json
Path('build/sprites/clips.json').write_text(json.dumps(clips,separators=(',',':')))
