# Lajur Motion 0.3.0 · 57 komponen Compose

Impor `lajur.kit.*`. Komponen menerima data, callback dan Modifier. Aplikasi mengelola state dan efek samping. Untuk pemakaian lengkap lihat `src/commonMain/kotlin/lajur/samples/Examples.kt` dalam modul `examples` di ZIP mandiri atau `motion` pada proyek internal. Nomor di tabel sama dengan cabang `when(state.id)`. Kode UI ada di modul `lajur`. Tidak perlu menyertakan aplikasi Playground.

```kotlin
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import lajur.kit.*

@Composable
fun Preferensi(notifikasi: Boolean, ubah: (Boolean) -> Unit,
               porsi: Float, simpan: (Float) -> Unit,
               warna: LajurPalette, minimGerak: Boolean) {
    CompositionLocalProvider(LocalLajurPalette provides warna) {
        LajurMotion(LajurSpec.Default.copy(reduced = minimGerak)) {
            Column {
                LajurSwitch(notifikasi, ubah, "Notifikasi")
                LajurSlider(porsi, 4, simpan, "Porsi", Modifier.fillMaxWidth())
            }
        }
    }
}
```

Gunakan nilai porsi dalam rentang 0–1. Empat interval menghasilkan lima posisi. Untuk memantau nilai selama menyeret, tambahkan `onPreview` dan simpan pratinjau secara terpisah. Lihat [panduan integrasi](LAJUR.md) untuk Gradle dan profil gerak.

| ID | Contoh | API | Cara mencoba | Catatan integrasi |
| --- | --- | --- | --- | --- |
| 01 | Kartu lebar | `LajurExpand` | Ketuk kartu untuk mengubah lebar dan rincian. | Berikan konten ringkas dan rincian berdasarkan expanded. |
| 02 | Digit memantul | `LajurPopNumber` | Ketuk nominal untuk melewati batas satu juta. | Ganti seluruh tampilan bila panjang angka atau tanda berubah. Digit lain memakai posisi dari kanan. |
| 03 | Notifikasi | `LajurBadge` | Ketuk kotak masuk untuk membaca atau menerima pesan. | Berikan jumlah terbaru saat pesan dibaca. |
| 04 | Pergantian status | `LajurStatus` | Ketuk untuk mengganti status pengiriman. | Umumkan teks baru melalui live region. |
| 05 | Menu dari tombol | `LajurMenu` | Buka menu lalu pilih satu tindakan. | Menu memakai Popup. Tutup setelah pengguna memilih. |
| 06 | Konfirmasi | `LajurDialog` | Buka konfirmasi. Terima atau ketuk area luar. | Hubungkan Simpan dan onDismiss ke state yang sama. |
| 07 | Panel rincian | `LajurPanel` | Ketuk untuk menampilkan atau menutup panel. | Letakkan pemicu di luar panel agar tetap dapat ditutup. |
| 08 | Pindah halaman | `LajurPage` | Ketuk halaman untuk maju dan kembali. | Berikan identitas halaman dan konten untuk tiap tujuan. |
| 09 | Pergantian ikon | `LajurIconToggle` | Ketuk untuk menukar ikon. | Gunakan satu label untuk tombol yang ikonnya berganti. |
| 10 | Transaksi berhasil | `LajurSuccess` | Ketuk tanda untuk menampilkan konfirmasi. | Berikan status sukses dari hasil operasi. |
| 11 | Anggota bersama | `LajurPeople` | Geser antaranggota lalu lepas untuk memilih. | Pasang avatar lewat slot dan gunakan bobot untuk memilih sorotan. |
| 12 | Koreksi nominal | `LajurValidation` | Ketuk untuk menguji pesan kesalahan dan pemulihan. | Pasang teks kesalahan dari validasi aplikasi. |
| 13 | Hapus per kata | `LajurClearField` | Hapus pencarian dengan × lalu ketik ulang. | Kosongkan state saat × ditekan. Input baru menghentikan animasi teks lama. |
| 14 | Dari kerangka ke isi | `LajurSkeleton` | Ketuk untuk beralih dari pemuatan ke data. | Hubungkan status memuat dengan konten asli. |
| 15 | Teks bertahap | `LajurReveal` | Ketuk untuk menampilkan kedua baris bertahap. | Kontrol kemunculan tiap baris dari satu nilai visible. |
| 16 | Tab bergeser | `LajurTabs` | Pilih salah satu periode. | Tentukan indeks terpilih dan label periode. |
| 17 | Sorot teks | `LajurShimmer` | Ketuk teks untuk memulai atau menghentikan sorotan. | Matikan kilau ketika proses selesai. |
| 18 | Petunjuk grafik | `LajurChartPicker` | Usap batang, balik arah, lalu lepas pada hari pilihan. | Nominal mengikuti titik terdekat saat diseret. Pilihan disimpan ketika lepas. |
| 19 | Perspektif kartu | `LajurTilt` | Geser pada kartu lalu lepas agar kembali rata. | Lepas dan batal mengembalikan kartu ke posisi datar. |
| 20 | Tombol menjadi menu | `LajurTransformMenu` | Buka pilihan dari tombol dan pilih tindakan. | Ubah isi tombol berdasarkan pilihan terakhir. |
| 21 | Rincian lipat | `LajurFold` | Ketuk judul untuk membuka atau melipat rincian. | Header tetap menerima ketukan saat rincian tertutup. |
| 22 | Pesan singkat | `LajurToast` | Ketuk Urungkan atau tampilkan kembali. | Sediakan aksi urungkan dan kendalikan lama tampil dari aplikasi. |
| 23 | Favorit | `LajurHeart` | Ketuk untuk menambah atau membatalkan favorit. | Terima pembalikan pilihan saat animasi masih berjalan. |
| 24 | Panah tautan | `LajurLink` | Ketuk tautan untuk membuka atau menutup rincian. | Arahkan callback ke navigasi atau panel. |
| 25 | Centang bergaris | `LajurCheck` | Ketuk kotak atau labelnya. | Kotak dan teks memakai satu target centang. |
| 26 | Rol angka | `LajurReel` | Ketuk untuk menggulir masing-masing digit. | Arah putaran mengikuti perubahan nilai. |
| 27 | Koreksi digit | `LajurQuietNumber` | Ketuk untuk mengoreksi digit terakhir. | Digit yang tetap sama mempertahankan posisinya. |
| 28 | Sakelar lentur | `LajurSwitch` | Ketuk sakelar atau labelnya. | Sakelar dan label memakai satu target. |
| 29 | Tahap pemrosesan | `LajurThinking` | Ketuk untuk berpindah tahap proses. | Berikan nama tahap dan status proses. |
| 30 | Analisis berjalan | `LajurSteps` | Ketuk untuk maju ke langkah berikutnya. | Majukan indeks tahap sesuai pekerjaan. |
| 31 | Kata mengalir | `LajurStream` | Ketuk untuk menambah atau mengurangi teks. | Kirim keseluruhan teks sementara saat ada kata baru. |
| 32 | Gelombang titik | `LajurMatrix` | Ketuk untuk mengaktifkan atau menghentikan gelombang. | Hentikan gelombang saat proses selesai. |
| 33 | Pesan bertumpuk | `LajurStack` | Ketuk tumpukan untuk membuka semua pesan. | Pasang kunci stabil pada tiap pesan. |
| 34 | Pindah prioritas | `LajurReorder` | Seret baris ke prioritas baru, lalu lepas. | Gunakan baris sama tinggi. Terapkan onMove saat lepas. |
| 35 | Penggeser magnet | `LajurSlider` | Geser cepat atau ketuk salah satu titik. | onPreview mengikuti posisi. onChange menyimpan hasil. |
| 36 | Tekanan tombol | `LajurButton` | Tekan dan tahan. Keluar dari tombol untuk batal. | Satu onClick untuk tiap ketukan sah. |
| 37 | Simpan dan selesai | `LajurLoadingButton` | Ketuk simpan dan tunggu hingga selesai. | Working menonaktifkan tombol selama proses. |
| 38 | Fokus kontrol | `LajurFocusGroup` | Pilih kontrol atau gunakan tombol Tab. | Hubungkan fokus kontrol dengan indeks pilihan. |
| 39 | Label mengambang | `LajurFloatingField` | Fokuskan kolom dan ketik catatan. | Simpan teks dan gunakan onFocus bila perlu. |
| 40 | Pilihan tunggal | `LajurRadio` | Pilih periode pembayaran. | Pilih satu opsi dengan mengetuk baris. |
| 41 | Lembar bawah | `LajurSheet` | Seret pegangan ke bawah atau ke atas. | Berikan tinggi terbatas. Seret pada pegangan. |
| 42 | Progres bertahap | `LajurProgress` | Ketuk untuk memperbarui progres tiap tahap. | Gunakan null selama besar progres belum diketahui. |
| 43 | Cincin proses | `LajurSpinner` | Ketuk cincin untuk memulai atau menghentikan. | Hubungkan putaran cincin dengan status proses. |
| 44 | Filter dinamis | `LajurFilter` | Ketuk Kas atau seret vertikal untuk memindahkannya. | Target tekan bergerak bersama Kas. Isi before dan after tetap terpisah. |
| 45 | Sisip transaksi | `LajurRows` | Ketuk Sisip untuk memasukkan atau melepas transaksi. | Sisipkan item dengan kunci unik dan tinggi daftar terbatas. |
| 46 | Geser rekening | `LajurCarousel` | Geser kartu ke kiri atau kanan. | Ubah indeks saat kartu tujuan dipilih. |
| 47 | Nomor halaman | `LajurPager` | Pilih nomor halaman. | Berikan jumlah halaman dan indeks mulai nol. |
| 48 | Unggah struk | `LajurUpload` | Ketuk dokumen untuk mensimulasikan tahap unggah. | Operasi berkas dan laporan progres berasal dari aplikasi. |
| 49 | Beri nilai | `LajurStars` | Ketuk bintang untuk menentukan nilai. | Simpan jumlah bintang yang dipilih. |
| 50 | Salin kode | `LajurCopy` | Ketuk untuk simulasi salin tanpa menulis clipboard. | Hubungkan onCopy ke clipboard aplikasi jika diperlukan. |
| 51 | Urut nominal | `LajurSort` | Ketuk judul untuk membalik urutan nominal. | Berikan pembanding dan arah urut. |
| 52 | Lindungi saldo | `LajurPrivacy` | Sembunyikan nominal dan tampilkan lagi. | Aplikasi mengontrol hidden dan perlindungan lain di luar tampilan. |
| 53 | Kurva arus kas | `LajurLineChart` | Usap garis untuk memilih pengamatan. | Penanda mengikuti jari. Nominal menampilkan data terdekat. |
| 54 | Batas anggaran | `LajurBudget` | Ketuk untuk melewati ambang peringatan. | Kirim rasio pemakaian dan ambang peringatan. |
| 55 | Ketik rupiah | `LajurRupiahField` | Ketik digit rupiah. Pemisah muncul di atas input. | Simpan digit mentah. Input menolak huruf dan menjaga offset kursor. |
| 56 | Usap transaksi | `LajurSwipe` | Usap ke kiri, lalu ketuk Hapus atau usap kembali. | Usap membuka aksi. Ketukan terpisah menjalankan onAction. Contoh mendukung Urungkan. |
| 57 | Pindah dana | `LajurTransfer` | Ketuk untuk memindahkan token antarposisi. | Animasikan perpindahan berdasarkan state milik aplikasi. |

## Membaca audit

`Checks.kt` memuat jalur sentuh dan hasil yang diharapkan. Contoh desktop memeriksa perubahan state dan render. Di Android, **Audit 57** di Playground menguji input pada area 300 × 260 dp dengan profil Default. Bukti a diambil sebelum aksi, b saat kontak atau sesaat setelah aksi, c setelah menunggu. Beberapa animasi berulang. Kolom return memuat hasil tindakan lanjutan yang bisa berupa pilihan baru. Tanda minus berarti langkah tidak berlaku. Nilai extra memeriksa tindakan tambahan pada beberapa komponen.

Uji juga dengan data, font, kontras, TalkBack, tata letak dan navigasi aplikasi tujuan. Batasi tinggi daftar dan sheet, gunakan kunci item yang stabil, serta uji gestur saat berada dalam halaman yang bisa digulir. Komponen sinyal dan animasi tidak mengirim uang, mengakses jaringan atau menulis berkas.
