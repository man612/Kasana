import os
from reportlab.pdfgen import canvas
from pathlib import Path
from reportlab.lib.utils import ImageReader
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfbase import pdfmetrics
pdfmetrics.registerFont(TTFont('J',str(Path(os.environ['LAJUR_ROOT']) / 'apps/android/app/src/lab/res/font/garage_jakarta650.ttf')))
c=canvas.Canvas('Garasi-Pill.pdf',pageCompression=1)
c.setTitle('Lajur. | Garasi • Komponen gelap di Jetpack Compose')
c.setAuthor('Lajur. / Living Ledger')
titles=['Portofolio','Sudut kontinu','Modal riwayat','Tombol, sakelar, pilihan','Nominal dan keypad','Material kartu','Daftar kendaraan','Formulir','Dropdown dan kalender','Konfirmasi dan urungkan','Tema modal','Pencarian dan pilihan','Ukuran dan jarak','Anatomi daftar','Anatomi formulir','Palet dan huruf','Pill Garasi','Pilihan aktif','Input kendaraan','Konfirmasi','Warna dan tindakan','Edit kendaraan','Sakelar dan filter','Sudut kontinu pada kontrol']
files=sorted(Path('galeri').glob('*.png'))
assert len(files)==len(titles)
order=[0,16,22,23,20,21,18,8,19,17,6,7,9,11,2,10,3,4,1,5,13,14,12,15]
for i,idx in enumerate(order):
 f=files[idx]
 img=ImageReader(str(f))
 w,h=img.getSize()
 c.setPageSize((w/2,h/2+36))
 key='hal'+str(i)
 c.bookmarkPage(key)
 c.addOutlineEntry(titles[idx],key)
 c.drawImage(img,0,36,w/2,h/2)
 c.setFillColorRGB(14/255,16/255,20/255)
 c.rect(0,0,w/2,36,stroke=0,fill=1)
 c.setFillColorRGB(.74,.77,.81)
 c.setFont('J',12)
 c.drawString(37,20,'Lajur.      /      Garasi     /     Studi mode gelap     /     Jetpack Compose' if not i else 'Studi Kotlin     /     Jetpack Compose     /     API 35     /     Data contoh')
 c.drawRightString(862,20,str(i+1)+'   /   '+str(len(files)))
 c.showPage()
c.save()
