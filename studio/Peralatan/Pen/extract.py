from html import unescape
import re,sys
for f in sys.argv[1:]:
 s=open(f).read()
 s=unescape(re.sub(r'<.*?>','',re.sub(r'<(style|script).*?</\1>',"",s,flags=re.S)))
 open(f+'.txt','w').write(re.sub(r'\n+','\n',s))
