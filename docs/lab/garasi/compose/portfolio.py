"""Compose contact sheets for the local review. Inputs are synthetic host captures only."""
import argparse
import subprocess
from tempfile import TemporaryDirectory
from pathlib import Path

from PIL import Image
from reportlab.lib.colors import HexColor
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen.canvas import Canvas

root = Path(__file__).resolve().parents[4]
parser = argparse.ArgumentParser()
parser.add_argument("baseline", type=Path, help="PixelCopy zoom-*.png on 4f4ab0de9")
parser.add_argument("output", type=Path)
args = parser.parse_args()
previews = root / "apps/android/app/build/previews"
folder = previews / "integrated"
fonts = root / "apps/android/app/src/lab/res/font"
for alias, stem in (("body", "jakarta500"), ("title", "jakarta730"), ("num", "inter575")):
    pdfmetrics.registerFont(TTFont(alias, str(fonts / f"garage_{stem}.ttf")))

canvas = Canvas(str(args.output), pagesize=(1080, 740), pageCompression=1)
canvas.setTitle("Lajur. Garasi Astra • 50")
canvas.setAuthor("Lajur. / Living Ledger")
blue, white, muted = "#A3D4FF", "#FAFAFA", "#C0C5CF"
page = 0


def text(x, y, value, size=13, face="body", color=white, right=False):
    canvas.setFillColor(HexColor(color))
    canvas.setFont(face, size)
    (canvas.drawRightString if right else canvas.drawString)(x, y, value)


def header(section, title, note):
    global page
    page += 1
    canvas.bookmarkPage(str(page))
    canvas.addOutlineEntry(title, str(page))
    canvas.setFillColor(HexColor("#0B0E12"))
    canvas.rect(0, 0, 1080, 740, stroke=0, fill=1)
    text(48, 699, "Lajur.    /    Garasi Astra", 15, "title")
    text(1032, 699, section.upper() + "     /     50", 12, "num", blue, True)
    text(48, 645, title, 32, "title")
    text(48, 617, note, 15, color=muted)
    text(48, 24, "JETPACK COMPOSE    /    HOST API 35    /    DATA CONTOH", 10, "num", muted)
    text(1032, 24, f"{page:02d}", 12, "num", blue, True)


def draw(path, x, y, w, h, radius=16):
    with Image.open(path) as im:
        iw, ih = im.size
    scale = min(w / iw, h / ih)
    left = x + (w - iw * scale) / 2
    low = y + (h - ih * scale) / 2
    canvas.saveState()
    clip = canvas.beginPath()
    clip.roundRect(left, low, iw * scale, ih * scale, radius)
    canvas.clipPath(clip, stroke=0)
    canvas.drawImage(str(path), left, low, iw * scale, ih * scale)
    canvas.restoreState()
    canvas.setStrokeColor(HexColor("#383D46"))
    canvas.setLineWidth(0.8)
    canvas.roundRect(left, low, iw * scale, ih * scale, radius, stroke=1)


def spread(section, title, note, images):
    header(section, title, note)
    step = 1000 / len(images)
    for i, (path, caption) in enumerate(images):
        draw(path, 45 + i * step, 83, step - 10, 500)
        x = 40 + step * (i + .5)
        text(x - pdfmetrics.stringWidth(caption, "title", 13) / 2, 57, caption, 13, "title")
    canvas.showPage()


def zoom(name):
    header("Perbandingan", "Studio kendaraan" if name == "fleet" else "Tambah kendaraan",
           "Kanvas 390 × 844 dp pada kepadatan 3×. Kedua gambar diambil dengan PixelCopy pada host yang sama.")
    for i, path in enumerate((args.baseline / f"zoom-{name}.png", previews / f"zoom-{name}.png")):
        x = 56 + i * 499
        draw(path, x, 65, 239, 520)
        text(x + 260, 538, ("Sebelum", "Sesudah")[i], 19, "title")
        text(x + 260, 511, ("4f4ab0de9", "Garasi 50")[i], 14, "num", blue)
        notes = {
            "fleet": (["Jumlah kendaraan", "di samping pill."],
                      ["Ketuk jumlah untuk", "memilih kendaraan", "dan melihat subtotal."]),
            "add": (["Pilihan metode ada", "di halaman terpisah."],
                    ["Jenis, metode, tanggal", "dan rincian tersedia", "dalam satu formulir."]),
        }
        for j, line in enumerate(notes[name][i]):
            text(x + 260, 463 - 21 * j, line, 14, color=muted)
    canvas.showPage()


def shots(*pairs):
    return [(folder / (name + ".png"), caption) for name, caption in pairs]


def rendered(*pairs):
    return [(previews / (name + ".png"), caption) for name, caption in pairs]


spread("Android native", "Garasi Astra", "Dari nilai seluruh kendaraan ke satu aset, lalu ke riwayatnya.",
       rendered(("zoom-fleet", "Studio"), ("zoom-detail", "Detail"), ("zoom-history", "Riwayat")))
zoom("fleet")
zoom("add")
# The original Compose boards rendered each phone at 472 × 1021 in the PDF image.
# Crop the original PDF, never a freshly recompiled study, to avoid a moving target.
with TemporaryDirectory() as workdir:
    def reference(number, column):
        path = Path(workdir) / f"ref-{number}-{column}"
        subprocess.run(["pdftoppm", "-singlefile", "-png", "-r", "144", "-f", str(number),
                        "-l", str(number), "-x", str(105 + column * 559), "-y", "343",
                        "-W", "472", "-H", "1021", str(Path(__file__).with_name("Garasi-Pill.pdf")), str(path)],
                       check=True)
        return (path.with_suffix(".png"), f"Acuan · halaman {number}")

    spread("Acuan", "Edit kendaraan", "Bidang identitas dan tombol simpan. Foto serta latar mengikuti kendaraan dan layar asal.",
           [reference(6, 0), *shots(("identity", "Profil kendaraan"), ("identity-focus", "Nama aktif"))])
    spread("Acuan", "Input kendaraan", "Kartu aset memuat harga beli, tanggal buku, rincian tambahan dan kontrol privasi.",
           [reference(7, 0), *rendered(("zoom-add", "Tambah kendaraan")), *shots(("cost-390", "Nominal panjang"))])
    spread("Acuan", "Metode dan tanggal", "Menu mengikuti jenis kendaraan. Kalender menerima tanggal pembelian sampai tanggal buku.",
           [reference(8, 1), *shots(("sequence/0200", "Pilihan metode")), reference(8, 2), *shots(("sequence/0152", "Kalender"))])

spread("Pilihan", "Dua motor dalam satu tampilan", "Pilihan mengubah cakupan studio dan total. Catatan kendaraan tetap utuh.",
       shots(("selection", "Pilih dua kendaraan"), ("filtered", "Total pilihan"), ("no-results", "Pencarian kosong")))
spread("Identitas", "Edit dari profil", "Bidang berlabel, fokus nama dan validasi tahun pada komponen identitas yang sama.",
       shots(("identity", "Belum diubah"), ("identity-focus", "Fokus nama"), ("identity-invalid", "Tahun melewati batas")))
spread("Identitas", "Perubahan data kendaraan", "Harga perolehan tetap. Perubahan metode memakai nilai hari ini sebagai acuan baru.",
       shots(("edit", "Identitas"), ("method", "Metode penilaian"), ("ready", "Persentase tahunan")))
spread("Waktu", "Tanggal pembelian", "Pilih hari atau ketik tanggal ISO. Batas akhir mengikuti tanggal buku.",
       shots(*[(f"calendar-{w}", f"{w} dp") for w in (320, 360, 390, 430)]))
spread("Adaptasi", "Formulir pada empat lebar", "Kolom pada 360 dp menggunakan skala huruf 1,5× dan mode ringan.",
       shots(*[(f"add-{w}", f"{w} dp") for w in (320, 360, 390, 430)]))
spread("Validasi", "Saat data belum siap", "Odometer di atas sepuluh juta kilometer mencegah penyimpanan. Nominal disamarkan di sumber tampilan.",
       shots(("cost-390", "Nominal 12 digit"), ("invalid-360", "Odometer tidak valid"), ("private-390", "Privasi")))
spread("Tindakan", "Meninjau perubahan", "Konfirmasi opsional menampilkan ringkasan. Tombol simpan tetap terlihat di atas inset keyboard sintetis.",
       shots(("review", "Tinjauan"), ("ime", "Inset IME 322 dp"), ("gallery", "Galeri lokal")))
spread("Tindakan", "Sebelum menghapus", "Buang membatalkan draf. Hapus memeriksa keterkaitan transaksi. Urungkan memulihkan buku yang sama.",
       shots(("discard-390", "Buang perubahan"), ("delete", "Hapus kendaraan"), ("undo", "Urungkan")))
spread("Detail", "Nilai, waktu dan proyeksi", "Penggaris dan keypad mengubah nilai aset. Penyesuaian tidak dihitung sebagai arus kas.",
       rendered(("garage-chart", "Proyeksi"), ("zoom-editor", "Penyesuaian"), ("zoom-method", "Metode")))
spread("Foto", "Studio dan pencahayaan", "Foto katalog dicocokkan dengan registri. Putaran Fazzio menggunakan 36 sudut asli.",
       rendered(("garage-fazzio", "Yamaha Fazzio"), ("zoom-paint", "Palet"), ("zoom-photo", "Sumber foto")))
for name, start in (("Panel pilihan", 15), ("Form tambah", 89), ("Kalender", 130), ("Metode nilai", 181)):
    spread("Gerak", name, "Cuplikan jam uji dengan langkah 32 ms. Pengukuran laju bingkai memerlukan perangkat fisik.",
           shots(*[(f"sequence/{start+i:04d}", f"+{i*32} ms") for i in (0, 3, 6, 13)]))
canvas.save()
