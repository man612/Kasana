# Memakai Lajur Studio 0.5 dari Kasana

Baseline penghubung dari Lajur-UI.zip, lab/aturan-komponen berbasis 031368d9c. File yang diharapkan adalah apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/LajurUi.kt, Git blob a1e4f4f325813aa181d005a5198389919f144321. Folder verification/contract memuat salinan identik untuk membangun Studio dan menguji adapter secara terpisah. Jangan salin folder itu ke Kasana.

## Pemasangan di branch yang sudah memiliki penghubung

1. Jalankan pemeriksaan dari akar proyek Studio. Perintah membaca folder Kotlin Kasana, berhenti jika ada konflik lalu membuat ZIP berisi sumber KMP. Jika lajur.kit sudah dipasok sebagai dependency, tambahkan --external-motion dan pertahankan satu implementasi saja.

    ```sh
    python3 scripts/kasana-kit.py Lajur-Kasana.zip --host ../Kasana/apps/android/shared/src/commonMain/kotlin
    ```

2. Ekstrak isi ZIP pada akar checkout Kasana yang sesuai. Jalurnya dimulai dari apps/android/shared/src/commonMain/kotlin. Paket standar berisi 18 file, termasuk sembilan sumber Lajur Motion f9fc698. Tidak ada APK, data contoh Studio, salinan LajurUi.kt, artwork bank atau perubahan Gradle. Compose Multiplatform 1.8.2 menyediakan foundation, runtime, UI dan animasi di host yang diuji. Untuk checkout dengan dependency berbeda pastikan compose.animation juga tersedia.
3. Pasang provider satu kali untuk lingkup yang diuji. Contoh berikut digunakan **di dalam** provider tema Kasana. Nama style dan LocalReducedMotion berasal dari Android Lab. Pertahankan kode navigasi, pemilik state, validasi, dan hak akses laman.

    ```kotlin
    import androidx.compose.runtime.*
    import id.lajur.mobile.*
    import lajur.studio.*

    @Composable
    internal fun StudioSection(content: @Composable () -> Unit) {
        val host = style
        val ui = remember { StudioAdapter(allowBackdrop = false) }
        val tokens = StudioTheme(
            canvas = host.canvas,
            surface = host.card,
            raised = host.field,
            ink = host.text,
            dim = host.muted,
            accent = host.text,
            positive = host.green,
            danger = host.red,
            lavender = host.symbolPurple,
            peach = host.symbolGold
        )
        WithLajurStudio(ui, tokens, LocalReducedMotion.current) {
            content()
        }
    }
    ```

    Gunakan `StudioSection { ... }` di sekeliling konten sasaran. Aksen netral mengikuti warna teks. Untuk mempertahankan aksen pilihan aplikasi gunakan host.blue dan uji kontras di kedua tema. Untuk mengubah kecepatan global, sediakan instance adapter yang sama melalui `CompositionLocalProvider(LocalLajurUi provides ui)` di atas LabApp, sebelum MotionEnvironment. Teruskan ui tersebut ke StudioSection sebagai parameter. Skala hanya dikalikan oleh MotionClock Android. Pertahankan reduced dan lightweight dari host.

4. Dari apps/android jalankan `./gradlew :shared:assemble`, kompilasi target aplikasi lalu uji dua tampilan berbeda. Periksa tombol utama dan Garasi, pilihan nonaktif, panel dengan keyboard, pembatalan tekan, privasi, pembaca layar dan nominal panjang. Bandingkan tangkapan layar sebelum mengaktifkan lingkup yang lebih luas. Lepas provider untuk kembali ke penggambar bawaan.

## Apa yang berlaku otomatis

- Action menerima modifier, penerima klik, intent, variant dan ikon. Tombol tanpa judul kembali ke original. Pertahankan warna ikon yang kontras saat host memasok ikon sendiri.
- Card menerapkan tampilan kartu standar. FormCard khusus tetap memakai original. Segments mempertahankan tag, pilihan dan status aktif. Form menerima header, isi dan footer dalam satu ColumnScope. Pemilik isi mempertahankan scroll, IME serta fokus.
- Content meneruskan satu konten aktif. Gunakan decorate jika perlu tema lokal. typography meneruskan TextStyle asli sampai ada transformasi yang disepakati. Tidak ada penggantian otomatis semua warna dan huruf milik fitur.
- UiSpacing, UiMetrics dan parameter tekanan UiMotion memasok nilai yang digunakan komponen Studio. Pengaturan angka dan izin efek host tetap dihormati di sisi penghubung.
- Komponen BalanceFolio, ActivityLine, CategoryLine, StudioDock, WalletDeck, GoalCard dan CapsuleChart dapat dipanggil langsung dari Compose. Pemilik fitur memasok data, terjemahan, gambar, modifier dan callback. Gunakan WalletDeck dan Editor asli Kasana sampai paritas perilakunya diuji. Hindari wildcard import jika terjadi nama kembar. Jangan menyisipkan DashboardState atau transaksi demo ke aplikasi.
- UiPart.Transaction adalah slot umum, sehingga tidak memasok ID, nominal atau aksi bisnis. Perubahan hierarki, sumber nilai, kategori, tipe transfer dan penelusuran ke Jurnal tetap memerlukan pemetaan di pemilik fitur. Kode contoh di Records.kt, Dashboard.kt dan Panels.kt terpisah dari paket integrasi.

## Bukti dan batas

Uji kompilasi memakai salinan terisolasi modul shared Kasana 51eab03f4 dengan satu file kontrak asli dari patch. Checkout lengkap branch lokal lab/aturan-komponen tidak tersedia di Cloud ini. Uji tersebut memeriksa kompatibilitas API dan toolchain. Pengujian seluruh 137 file perubahan, 61 keluarga, 491 gambar acuan, linking framework iOS serta perilaku pada iPhone tetap terpisah.

Referensi visual berasal dari dokumen Lajur.pen revisi 02, register Living Ledger, [Compose custom design systems](https://developer.android.com/develop/ui/compose/designsystems/custom), [Compose accessibility](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) dan [skala jarak Carbon](https://carbondesignsystem.com/elements/spacing/overview/).
