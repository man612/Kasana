import re,subprocess,csv,collections
rows=re.findall('^diff --git a/([^ ]+) b/[^\\n]+\\n(?:.*?\\n)?index ([a-f0-9]+)\\.\\.',open('Lajur-UI.patch').read(),re.M)
for ref in ['proto','repro','motion','HEAD']:
 folder='../audit.git' if ref!='HEAD' else '../../../Kasana'
 objs={l.split('\t')[1]:l.split()[2] for l in subprocess.check_output(['git','-C',folder,'ls-tree','-r',ref],text=True).splitlines()}
 diff=[k for k,h in rows if not objs.get(k,'000000000').startswith(h)]
 print(ref,len(rows),len(diff),[x.split('/')[-1] for x in diff[:4]])
def read(n):return list(csv.reader(open(n+'.csv',encoding='utf-8-sig')))[1:]
a=read('keluarga')
b=read('../../Lajur-Pen/Komponen')
c=read('aktual/lokasi')
print('ds',len(set(x[0] for x in a)&set(x[0] for x in b)),sum(x[3].startswith('UiPart.') for x in a),sum(x[4]=='OK' for x in a))
print('slot',len([x for x in c if x[3]=='LajurSlot']),len(set(x[0] for x in c if x[3]=='LajurSlot')))
print('unique',len(set(x[0] for x in read('gambar'))))
print('delta',[(x[0],x[1]) for x in a if x[:3] not in [[z[0],z[2],z[1]] for z in b]][:8])
print('functions',len(read('aktual/fungsi')))
