from pathlib import Path
import subprocess,zipfile,shutil
base=Path('build/pack03')
out=Path('../Lajur-030')
files={}
for f in subprocess.check_output(['git','ls-files','-co','--exclude-standard']).decode().splitlines():
    if f.startswith(('lajur/','fokus/')) or f in ['build.gradle.kts','gradle.properties','LAJUR.md','KOMPONEN.md']:
        files[f]=Path(f).read_bytes()
    if '/lajur/samples/' in f or f.endswith('/ExamplesTest.kt'):
        files[f.replace('motion/','examples/',1)]=Path(f).read_bytes()
files['examples/build.gradle.kts']=Path('motion/build.gradle.kts').read_text().replace('id.lajur.motion','id.lajur.samples').replace('implementation(project(":lajur"))','api(project(":lajur"))').encode()
files['settings.gradle.kts']=Path('settings.gradle.kts').read_text().replace('":motion", ":playground"', '":examples"').encode()
files['README.md']='''# Lajur Motion 0.3.0 · KMP

Untuk aplikasi lain, salin modul `lajur/` saja. Lihat [panduan integrasi](LAJUR.md) dan [indeks 57 komponen](KOMPONEN.md). Modul `examples` berisi contoh pemakaian dan tes. Aplikasi desktop `fokus` menunjukkan cara memakai fondasi Lajur pada tema lain. Katalog Canvas, Playground Android, kunci dan SDK terpisah dari arsip ini.

Gunakan JDK 21, Gradle 8.11.1, SDK Android 35 dan ANDROID_HOME. Jalankan dari folder ini.

```sh
gradle :lajur:assembleRelease :examples:assembleRelease :lajur:desktopTest :examples:desktopTest :fokus:desktopTest
gradle :fokus:run
```

Hasil pengujian contoh ada di `examples/build/compose.tsv` dan `examples/build/compose.png`. Untuk mencoba satu contoh di layar Compose yang sudah ada, tambahkan dependensi modul `examples` lalu panggil `lajur.samples.ExamplePane(remember { lajur.samples.ExampleState(44) })` dengan ruang 300 × 260 dp. Gunakan data buatan untuk contoh. Kode aplikasi sebenarnya cukup mengimpor `lajur.kit.*`.
'''.encode()
with zipfile.ZipFile(out/'Lajur-KMP-0.3.0.zip','w',zipfile.ZIP_DEFLATED) as z:
    for name,data in sorted(files.items()):
        z.writestr(name,data)
with zipfile.ZipFile(out/'Lajur-KMP-0.3.0.zip') as z:
    assert z.testzip() is None
    z.extractall(base)
print(len(files),'files')
