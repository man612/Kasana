# Lajur Motion · panduan integrasi 0.3.0

Pakai modul **lajur** untuk menggerakkan UI Compose milik aplikasi. Modul ini berdiri sendiri tanpa katalog, gambar referensi, data transaksi, izin jaringan atau Activity. Aplikasi tetap memegang state, validasi, fokus, label, kebijakan privasi, dan keputusan bisnis.

[Lihat 57 komponen dan kontrak pemakaiannya](KOMPONEN.md). Untuk menyelaraskan tampilan, berikan `LocalLajurPalette` lewat `CompositionLocalProvider`. Warna bawaan gelap. Profil gerak dan palet dapat diganti secara terpisah.

## Memasang dari sumber

Salin direktori `lajur/` ke root proyek KMP yang sudah memakai plugin Kotlin Multiplatform, Compose Multiplatform, Kotlin Compose dan Android Library. Tambahkan `include(":lajur")` di settings. Gunakan `implementation(project(":lajur"))` di commonMain atau dependencies aplikasi Android. Contoh menggunakan Kotlin 2.1.21, Compose Multiplatform 1.8.2, AGP 8.9.2, Gradle 8.11.1 dan Android SDK 35, minSdk 26. Desktop memakai target JVM bernama desktop. Target iOS aktif di Mac dan belum diverifikasi. API masih bisa berubah sebelum 1.0.

```kotlin
import lajur.kit.*

@Composable
fun Total(total: Long, privateMode: Boolean, style: TextStyle, onOpen: () -> Unit) {
    LajurMotion(LajurSpec.Default) {
        Box(Modifier.lajurClick(label = "Buka rincian", onClick = onOpen)
            .padding(16.dp)) {
            LajurNumber(total, style, prefix = "Rp", hidden = privateMode)
        }
    }
}
```

## Karakter dan kontrak

Gerak mengikuti jari selama kontak. Saat lepas, gunakan kecepatan dan tujuan terdekat. Pertahankan konteks spasial saat ukuran berubah. Gunakan kelenturan seperlunya. Teks dan nominal harus terbaca, termasuk di tengah interaksi. Profil awal ini perlu dinilai lewat pemakaian.

| Preset | Kekakuan | Redaman | Skala tekan |
| --- | ---: | ---: | ---: |
| Precise | 920 | 1,00 | 98% |
| Default | 640 | 0,84 | 96,5% |
| Elastic | 460 | 0,66 | 94% |

Tempo pada 1× memakai Contact 76 ms, Fast 140 ms, Select 210 ms, Layout 280 ms, Morph 380 ms, Emphasis 480 ms. `spec.timed<T>(Tempo.Select)` memakai kurva Bézier. `spec.settle<T>()` memakai pegas sehingga durasinya bergantung pada kondisi awal. Untuk aksesibilitas sediakan `LajurSpec(reduced = true)` jika diinginkan pengguna. Compose juga mengikuti skala animasi sistem. Haptik bersifat opsional dan mengikuti dukungan perangkat.

| API | Cara memakai |
| --- | --- |
| Modifier.lajurClick | Pasang sebelum background dan padding agar seluruh permukaan merespons. Tetapkan label dan target minimal 48 dp. |
| Modifier.lajurPress | Untuk tombol yang sudah clickable, bagikan InteractionSource yang sama agar klik tidak diproses dua kali. |
| Modifier.lajurFlow | Animasikan perubahan ukuran konten terukur. Pasang sebelum pengubah ukuran. Untuk posisi item LazyColumn gunakan key stabil dan animateItem. |
| LajurMorph | Satu pemilik klik di luar konten transisi. Gunakan parameter lambda untuk kedua keadaan. Hindari input fokus di cabang keluar. |
| LajurNumber | Long bertanda, pengelompokan ribuan, prefiks dan pergantian per digit. Satu label aksesibilitas. Jika ruang terbatas teks dipendekkan. Sediakan rincian untuk angka panjang. |
| LajurMagnet | Nilai terkendali 0–1, intervals = jumlah jarak antarjangkar. Lima posisi memakai 4. Simpan nilai saat onValueChange. onPreview hanya untuk pratinjau. Mendukung setProgress, Home, End, panah dan RTL. |
| LajurFeedback | Berikan status dan teks yang sudah dilokalkan. Pesan berubah dengan crossfade dan live region. Status Error memberi koreksi posisi. |
| magnetTarget | Normalisasi kecepatan ke panjang lintasan per detik. Perkiraan awal 85 ms, batas 5 lintasan per detik. |

`hidden=true` melepaskan digit lama dan memberi label aman. Aplikasi pemilik tetap perlu melindungi input mentah, log, riwayat, notifikasi, tangkapan layar dan clipboard. Lab hanya menyimpan parameter A/B di preferensi lokal. Tombol Salin Kotlin menulis parameter saat diminta. Nominal contoh hilang ketika keluar dari halaman Coba.

## Memilih karakter di aplikasi internal Playground

1. Di **Coba**, tekan +1.000 dari Rp999.000 dan segera tekan −1.000. Uji sembunyikan saat angka bergerak, ketik nilai nol, geser porsi dan buka rincian.
2. Di **Setel**, pilih A atau B, pilih profil dasar, atur pegas, kurva waktu, skala, momentum dan tempo. Grafik memakai waktu relatif untuk masing-masing kurva. Ketuk Simpan untuk mempertahankan satu slot. Salin Kotlin untuk memakai profil di aplikasi lain.
3. Di **Uji A/B**, bandingkan dua pegas pada garis waktu bersama. Satu langkah adalah selang teoritis pada target Hz. Jejak sentuhan memakai profil A. Uji 5 detik memakai FrameMetrics pada jendela aplikasi, termasuk waktu P95 dan laporan yang hilang.
4. Bandingkan dengan aplikasi desktop Fokus lewat `gradle :fokus:run`. Fokus memakai tema terang dan profil Precise. Coba mulai, jeda, ubah durasi dan ulang. Waktu dihitung dari jam monotonik selama jendela terbuka.

## Migrasi dari 0.1.2

API katalog tetap ada di `lajur.motion`. Impor `lajur.kit` untuk komponen mandiri. Ganti satu interaksi dalam satu waktu, pertahankan tema, data dan navigasi aplikasi. Bandingkan ketuk cepat, lepas di luar target, ambil alih di tengah animasi, balik arah, font besar, animator nol dan privasi. Jangan mendistribusikan katalog referensi. Periksa ketentuan sumber sebelum publikasi apa pun.
