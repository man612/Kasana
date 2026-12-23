# Lajur. • Dompet saldo

**Pertanyaan desain** — Bagaimana agar pengguna langsung mengenali rekeningnya, bisa mengangkat satu kartu, dan tetap memahami bahwa angka besar adalah saldo gabungan bulan yang dipilih?

Di dasbor, kartu yang terlihat memberi akses ke satu rekening. Angka besar dan grafik selalu membaca periode dasbor. Saat pengguna mengangkat kartu, nama rekening muncul di baris tersendiri dengan panah untuk membuka detail. Saldo rekening individual terlihat di panel detail. Ketuk lagi kartu tengah untuk menyelipkannya kembali.

## Apa yang dipelajari dari lima benda fisik

| Sumber | Observasi | Implikasi untuk Lajur. |
| --- | --- | --- |
| [Secrid Miniwallet](https://secrid.com/en-us/miniwallet-original-black/) | Satu gerakan mengeluarkan kartu dari pelindung kaku. | Satu ketukan membuka posisi kedua. Kartu samping tetap masuk di kantong. |
| [Bellroy Card Sleeve](https://bellroy.com/products/card-sleeve) | Slot cepat di luar dan tab tarik untuk tumpukan tengah. | Tepi dua kartu tetangga dapat diketuk langsung. Bagian tengah mendapat ruang terbesar. |
| [Pioneer Molecule](https://www.pioneercarry.com/products/molecule-cardholder) | Tiga slot dengan fungsi berbeda dalam badan tipis. | Memisahkan bagian belakang, kartu, dan bibir depan menciptakan kedalaman lewat bagian yang tertutup. |
| [Ridge Gunmetal](https://www.ridge.com/products/aluminum-gunmetal) | Penahan elastis dapat mengikat banyak kartu sekaligus. | Perjalanan horizontal dibatasi, kemudian kartu menemukan kembali posisinya dengan pegas. Jumlah kartu yang digambar dibatasi tiga meski ada banyak rekening. |
| [Hermès Calvi](https://www.hermes.com/us/en/product/calvi-card-holder-H044164CK89/) | Kulit Epsom berbutir halus, dua slot dan penutup tekan. | Gunakan butir yang kecil dibanding tinggi huruf dan tepi yang dapat dibaca mata. Tekstur ini dibuat khusus untuk Lajur. |

## Mengapa permukaannya terasa berbeda

Cahaya datang dari kiri atas. Kulit punya pola sel yang tidak beraturan, cekungan kecil di bawah benang, bahu yang membulat dan bayangan di mulut kantong. Plastik kartu lebih licin. Saat digeser, sudut dan pantulannya berubah. Lapisan angka tetap tajam. Detail kulit dihitung saat pembuatan aset. Compose menggambar ulang posisi, bayangan kontak dan kilau kartu saat disentuh.

- Dua skala sel memberi variasi ukuran pori. Gangguan kecil pada koordinat mengurangi kesan ubin yang berulang. [The Book of Shaders • Cellular Noise](https://thebookofshaders.com/12/)
- Perubahan ketinggian permukaan mengubah arah normal dan intensitas cahaya. Prinsip ini dipakai untuk menonjolkan tepi kulit dan alur jahitan dalam tekstur statis. [PBRT • Material Interface](https://www.pbr-book.org/4ed/Textures_and_Materials/Material_Interface_and_Implementations) · [LearnOpenGL • Normal Mapping](https://learnopengl.com/Advanced-Lighting/Normal-Mapping)
- Kekasaran permukaan memengaruhi sebaran pantulan. Prototype memakai pendekatan 2,5D dengan pantulan terarah pada kartu dan tekstur berbayang pada kulit. [LearnOpenGL • PBR](https://learnopengl.com/PBR/Theory) · [Filament • Materials](https://google.github.io/filament/main/filament.html)

## Keputusan interaksi

| Risiko | Respons prototipe | Dasar |
| --- | --- | --- |
| Satu geseran ikut memindah tab | Area kartu mengambil gerak horizontal setelah ambang gerak. Workspace mengamati event yang sudah dikonsumsi. Scroll vertikal tetap milik halaman. | [Android • Gesture propagation](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures) · [Drag and fling](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/drag-swipe-fling) |
| Pergantian terasa seperti gambar melompat | Pertahankan identitas berdasarkan ID, ubah sudut, bayangan dan kedalaman sesuai posisi. Lepas di bawah ambang untuk kembali. | [Compose • Pager transforms](https://developer.android.com/develop/ui/compose/layouts/pager) · [Pegas dan interupsi](https://developer.android.com/develop/ui/compose/animation/customize) |
| Pengguna perlu melakukan drag presisi | Kartu samping dapat diketuk. Pembaca layar memperoleh nama dan posisi kartu serta aksi angkat atau simpan. | [WCAG 2.5.7](https://www.w3.org/WAI/WCAG22/Understanding/dragging-movements.html) · [Android • Semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics) |
| Gerak berlebih mengganggu pembacaan | Perpindahan muncul karena tindakan pengguna. Mode ringan langsung berpindah ke posisi tujuan. | [WCAG 2.3.3](https://www.w3.org/WAI/WCAG22/Understanding/animation-from-interactions.html) · [Nielsen Norman Group](https://www.nngroup.com/articles/animation-usability/) |
| Animasi memicu perhitungan ulang ledger | Urutan disimpan berdasarkan ledger dan preferensi urut. Transformasi dibaca saat menggambar. Brush dibuat memakai drawWithCache. | [Graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) · [Compose performance](https://developer.android.com/develop/ui/compose/performance/bestpractices) |

## Implementasi dan bukti

Basis kode dan kepala cabang lab/lajur-design-system-20261222 yang diperiksa sama, 51eab03f4922eae711220a1545d975bf68b80681. Perubahan lokal menggunakan kontrak Living Ledger LL-00 hingga LL-09. Jalur lokal Workspace → BalanceFolio → BalancePocket menggunakan sortedAccounts, artwork, ArtSample dan deckSwipeIndex dari implementasi Akun. Mode privat mengganti dasbor dengan PrivateMoneyCover. Sesi terhubung memakai ServerCashPanel tersendiri.

- ds.balance-folio/populated dan ds.balance-folio/privacy mencakup angka, tren, serta proteksi tampilan finansial. ds.wallet-deck/swipe dan ds.wallet-deck/cancel menjadi acuan gerakan. Pergantian kartu hanya menyimpan pilihan visual. Periode dan sumber pencatatan tetap berada di model.
- Geser minimal 64 dp atau setidaknya 20 dp dengan kecepatan 950 dp/detik untuk berpindah. Gerak kartu dibatasi 112 dp sebelum faktor resistansi. Efek perspektif mengikuti arah jari. Posisi awal mengikuti kartu paling depan dari urutan default halaman Akun.
- Gambar dan video menggunakan data sintetis lokal. Rekaman Android API 35 memakai jam virtual Compose dengan langkah 32 ms. Pengukuran frame fisik dan penilaian rasa pegas memerlukan uji perangkat.
- Review pada perangkat sebaiknya memeriksa apakah bagian kartu yang terbuka cukup untuk dikenali, apakah tap pertama mudah ditemukan, dan apakah pengguna membedakan saldo bulan terpilih dengan saldo aktual di panel detail.

## Asal aset

Kedua tekstur WebP dibuat secara prosedural untuk prototipe ini di apps/android/app/src/lab/res/drawable-nodpi. Aset disimpan lokal. Bibir dan kaki kantong memakai irisan tinggi tetap supaya jahitan tidak melewati label saat ukuran huruf membesar. Kantong kosong tetap bisa menampilkan saldo. Kartu tanpa ilustrasi penerbit menggunakan motif pilihan dan tanda rekening. Foto kartu dan logo yang sudah dibundel mengikuti docs/lab/native/ACCOUNT-LOGOS.md. Nama dan nomor pada gambar BCA merupakan contoh cetak dari penerbit.

| Aset | Peran | Ukuran | SHA-256 |
| --- | --- | --- | --- |
| folio_lining.webp | Lapisan belakang | 1074 × 234, 55.692 byte | 2b24ecd0cb0b546d4b998018fa2cc3085af777f987b7a549818f0f7807543a20 |
| folio_pocket.webp | Kulit depan dan jahitan | 1074 × 666, 189.904 byte | 336d682764b5a130519084ab096ac0ca7f244574e7f2b398c815a89d3dc1740d |

## Hasil pengujian kandidat lokal

Sebanyak 29 tes terarah Gradle lulus, termasuk satu skenario perekaman sementara. Cakupan host meliputi render 320, 360, 390 dan 412 dp, bahasa Indonesia dan Inggris, tema gelap dan terang, skala teks 1,5 pada dasbor, navigasi tren, gerak ringan, privasi, pembatalan geser serta pemilihan rekening. Guard 61 keluarga dan delapan tes mutasi lulus. Pemeriksaan ini belum mencakup performa perangkat fisik, TalkBack di perangkat, dan semua kombinasi saldo negatif, teks panjang, serta ukuran layar.

| Bukti | Konfigurasi | SHA-256 |
| --- | --- | --- |
| folio-rest-id-390.png | API 35, 390 dp, mdpi, ID gelap | ececfe40e109c1df7fc992e3206b72160487cb93d355fa9a0859daf627c31111 |
| folio-lift-id-390.png | API 35, 390 dp, mdpi, ID gelap | 1c8b13ec53c532f9737f9c7b5ea1c261ecf7c2e4dd8361f3aeb1cbfd278da4e1 |
| Lajur-Dompet.mp4 | API 35, 390 dp, xhdpi, ID, 158 frame | e0a20d59455112f640910e9c68bf434d810c4f744b171a2ebeb0c8a78f648b18 |
