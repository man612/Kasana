import subprocess,json,os,sys
from pathlib import Path
server=Path(os.environ['LOCALAPPDATA'])/'Programs/Pen/resources/app.asar.unpacked/out/mcp-server-windows-x64.exe'
p=subprocess.Popen([str(server),'--app','desktop','--agent','Codex','--enable_open_canvas'],stdin=-1,stdout=-1,stderr=subprocess.DEVNULL)
def call(id,method,args):
 d=dict(jsonrpc='2.0',method=method,params=args)
 if id:d['id']=id
 p.stdin.write(json.dumps(d).encode()+b'\n');p.stdin.flush()
 if not id:return
 while True:
  line=p.stdout.readline()
  if not line:raise Exception("closed")
  r=json.loads(line)
  if r.get('id')==id:return r.get('result',r.get('error'))
call(1,'initialize',dict(protocolVersion='2024-11-05',capabilities={},clientInfo=dict(name='Codex',version='1.0')))
call(None,'notifications/initialized',{})
def tool(name,**args):
 return call(3,'tools/call',dict(name=name,arguments=args))
def show(name,**args):
 r=tool(name,**args)
 print(ascii('\n'.join(c.get('text','') for c in r.get('content',[])) if 'content' in r else r)[:2200],flush=True)
