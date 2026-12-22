# Materials — LL-03

Lima kelas, dipilih berdasarkan peran dan backdrop, bukan dekorasi. Palet [LL-00](palette.md) tidak berubah. Warna/tint adaptif yang berasal dari sampling bukan izin mengganti warna role. Foreground tajam. Kontras biasa >=4.5:1, large/significant controls >=3:1 sebagai sasaran pengukuran; tidak cukup menebak dari alpha.

| Kelas | Peran | Batas |
| --- | --- | --- |
| Graphite (G) | Card, tabel, row, label, angka, form, aksi teks pilihan/simpan | Solid, readable; struktur/artwork memberi karakter. Tidak glass karena ramai. |
| Tactile Objects (T) | Wallet deck, kantong budget, target, receipt, bill identity, onboarding | Massa, ketebalan, offset, artwork original atau berizin; logo proporsional. Tidak semua row ilustrasi. |
| Polished Controls (P) | Inline icon, toggle, kontrol lokal latar statis | Rim lokal respons arah jari; tidak capture ulang backdrop induk. Active solid. |
| Living Glass (L) | Dock, Add floating, ikon/toolbar/menu mengambang benar-benar di atas konten, close standalone | Satu source/satu lens per region, blur + edge refraction + adaptive tint/rim; foreground sharp. Bukan transparansi saja. |
| Layered Sheets (S) | Sheet/modal dengan header optik terlokalisasi dan isi solid | Close yang berada dalam header tidak menumpuk kaca; text CTA dan form solid. Critical/privat/lightweight opaque. |

## Actual baseline dan target

`GlassMaterial.kt`, `designsystem/material/ControlFaces.kt`, `MainActivity.kt`, `Session.kt`, `Dock.kt`, `Overlay.kt` mengendalikan sumber dan pembaca. Source sibling, bukan parent mengambil ulang dirinya. Rekam sekali, capture dilepas di subtree direkam (`LocalGlassSource provides null`). API 33+, hardware accelerated, source tersedia; RuntimeShader AGSL, RenderEffect, GraphicsLayer dan sampling separuh pada kedua sumbu. Baseline: dock/Add blur 11 dp, standalone close 9 dp, header maksimal 84 dp dengan transisi alas solid di 72 dp. Tint dark dock sekitar .46 dari kode awal; perhitungan sederhana di atas putih memberi ~2.96:1, bukan pengukuran shader. Nilai akhir blur, refraction, tint, contrast adaptation dan pita header adalah kandidat device review.

| Kondisi | Rendering |
| --- | --- |
| Local ordinary + opt-in optik + source tersedia + GPU/API aman | Hanya role L/S boleh baca backdrop yang sesuai |
| Opaque, lightweight, privacy, connected, unsupported, shader gagal/source kosong | Fallback solid dengan role/palet resmi; indikator dan feedback tetap |
| Inline icon, CTA teks, data/row, logo | P atau G/T; tidak blur/refraction, tidak menyalin layer privat |

Privacy menyembunyikan nominal dan memutus sampling sebelum animasi apa pun; jangan simpan bitmap finansial lama atau screenshot private. Tidak stacking glass-on-glass, tidak blur per digit/row/logo, tidak alokasi bitmap per frame, cache shader/layer berdasarkan dependencies dan ukuran yang benar. Audit jank/overdraw; A/B optics vs solid dengan data sama. `LocalGlassSource` available bukan bukti efek aktual.

Rujukan [Apple materials](https://developer.apple.com/design/human-interface-guidelines/materials), [Haze](https://github.com/chrisbanes/haze), [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass); pelajari pendekatan, jangan meng-copy aset/UI atau otomatis menambah dependency.
