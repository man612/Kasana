# Seleksi untuk Android API 26–36

Pertahankan Kotlin 2.2.21, Compose BOM 2025.12.00, Material 3 1.4.0, CMP 1.8.2 dan Backdrop 1.0.2.
Compose Animation sudah memberi skala, pembatalan, spring dan transisi. MotionScheme bawaan Material tetap untuk kontrol Material.
Menerapkan skema global lain berisiko mengubah kurva Living Ledger. Bentuk saat ini cukup dengan geometri Compose dan SoftCorner.
Graphics Shapes menunggu kebutuhan morph poligon kompleks. Tidak ada dependensi runtime tambahan.

Sampel source, lisensi dan tag rilis GitHub berikut dipakai untuk seleksi. Tanda “—” berarti tag rilis tidak didapat.
Penilaian biaya dan risiko bersifat struktural. Tidak ada audit CVE, benchmark atau pengukuran APK kandidat yang ditolak.

| Repo dan revisi                                | Rilis            | Lisensi             | Keputusan                                                                      |
| ---------------------------------------------- | ---------------- | ------------------- | ------------------------------------------------------------------------------ |
| nomanr/animate-compose df35569                 | —                | Apache 2            | Animated menambah pengatur efek dan opsi pengulangan.                          |
| pauloaapereira/AnimatedSequence 5451042        | v2.0.0-kotlin2.1 | Apache 2            | Host urutan menduplikasi jam reveal per grup.                                  |
| skydoves/Orbital a3e6934                       | 0.4.0            | Apache 2            | AnimateBounds memakai lookahead. Cukup geometri benda hidup untuk Garasi.      |
| Debanshu777/ShaderX 47cda7b                    | v0.2.0           | Apache 2            | RuntimeShader memerlukan jalur GPU dan fallback tambahan.                      |
| mejdi14/Android-AGSL-Shader-Playground 6bed995 | —                | MIT                 | Referensi blur arah. Jejak indikator cukup digambar tanpa membaca piksel buku. |
| chrisbanes/haze bb37572                        | 2.2.0            | Apache 2            | BlurRenderEffect menduplikasi sumber dan biaya offscreen Backdrop.             |
| PiotrPrus/ParticleEmitter de4f992              | v1.1.0           | Belum terkonfirmasi | CanvasParticle menambah kerja per partikel tanpa kebutuhan finansial.          |
| NadeemIqbal/number-flow f7550f5                | —                | Apache 2            | NumberFlow tidak diperlukan oleh digit terukur dan tersamarkan.                |
| delacrixmorgan/rollingnumbers 5b0408e          | 0.4.1            | GPL 3               | Hindari jalur mata uang dan durasi kedua.                                      |
| alexzhirkevich/compottie 872aa86               | 2.4.0            | MIT                 | Tidak ada aset Lottie yang perlu diparse.                                      |
| rive-app/rive-android 3d03476                  | 11.17.2          | MIT                 | JNI dan biner per ABI tanpa aset Rive.                                         |
| tszones/kui 14f30c9                            | v0.9.0           | MIT                 | Pelajari layout kalender saja.                                                 |
| nomanr/lumo-ui 2dcc703                         | v1.2.5           | Apache 2            | Referensi field, pertahankan input native.                                     |
| ImaginativeShohag/Why-Not-Compose efb630b      | v7.3.1           | Apache 2            | Kumpulan contoh animasi.                                                       |
| canopas/compose-animations-examples 67da54a    | —                | Apache 2 di README  | Pelajari rotasi busur saja.                                                    |
| motiondivision/motion 84cf060                  | —                | MIT                 | Referensi kontinuitas gerak web.                                               |
| flohoeller/affectui d822aaa                    | —                | MIT                 | Referensi input angka web.                                                     |

Skill lokal yang relevan diambil dari android/skills c3391a1 (android-cli dan jetpack-compose-performance).
Gunakan pin yang sama di `docs/lab/garasi/skills.lock.json` untuk performa Compose. Kotlin/kotlin-agent-skills 698af2d
menyediakan kotlin-tooling-native-build-performance khusus build KMP Native. Tidak diperlukan untuk uji Android.
Kotlin documentation MCP dapat diakses di https://mcp.kotlinlang.org/mcp. Gunakan Android CLI untuk dokumentasi platform.
