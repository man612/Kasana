# Artwork, symbols and asset provenance — LL-05

**Tidak memasukkan aset baru pada tahap governance.** Preserve canonical S-curve dan display name `Lajur.`; [BRANDING](../BRANDING.md) memiliki unresolved provenance, jangan klaim hak yang belum terbukti. [ACCOUNT-LOGOS](../lab/native/ACCOUNT-LOGOS.md) sudah mencatat source setiap issuer drawable/card sample dan batas hak; sumber bukan lisensi. Pertahankan semua yang valid, jangan tint/warp/salah identitas atau ganti dengan monogram karena malas. Periksa BPD DIY emblem/wordmark, aspect ratio, clearspace dan white background dalam review. Fallback initials/cash saat unknown atau tidak valid; tidak menyimpulkan tier rekening dari gambar.

Financial objects:
- Wallet: plastic/paper material, ketebalan, perbedaan produk actual atau artwork original; tidak sekadar kartu beda warna dan logo di pojok.
- Pocket/budget: wadah berkarakter yang mewakili dana/alokasi aktual, bukan hanya empty state.
- Receipt: dokumen/struk dengan data real, layering ringan, data privat tetap dilindungi.
- Goal: wadah target dan progres yang benar, bukan progress dekoratif.
- Bills: kalender/identitas fungsi, overdue secara jelas.

Asset registry per aset: stable key, role/issuer, actual path, provenance URL/creator, license/permission status, dimensions/bytes, source SHA, fallback, placement, caching; mark UNKNOWN bukan invent approval. Existing issuer table tetap canonical source metadata; audit clearance/dimensions bila implementasi/ distribusi diizinkan. Gunakan SVG bila tepat/berizin atau optimized raster, decode ukuran yang dibutuhkan, cache asset statis bukan frame privat. Jangan remote fetch logo saat runtime atau mengimpor proprietary fonts/artwork. Jangan memproduksi aset pengguna dari screenshot pribadi. Tidak menggunakan ribuan ikon random; reuse LajurGlyph.

## Pelajaran dari Worthful 2.18 — riset statis, bukan penyalinan

APK sampel yang diperiksa pada diskusi pemilik (debug-signed, asal Play Store tidak diverifikasi, tidak dijalankan). Lajur APK 266 sekitar 4.81 MB vs sampel Worthful 19.46 MB; sampel berisi 530 image vs 44 Lajur, 439 WebP bill logos median ~1.6KB, empat Inter weights dan demo IDR/USD. Compose UI/Animation sampel 1.11.4, Lajur 1.8.2; Material3 1.4.0 vs 1.3.2. Kedua APK memuat profile; tidak membuktikan app-specific. Static references RenderEffect/graphicsLayer/haptic/reduced motion/frame-rate; RuntimeShader khusus tidak teridentifikasi pada sampel tetapi ada pada Lajur. Tidak menyimpulkan metode render aktual atau FPS dari bytecode; tidak menyalin desain UI, sumber APK, logo atau proprietary asset. Yang dipelajari: optimisasi katalog, tipografi uang, kekayaan data demo, functional material, objek dengan karakter, pengukuran nyata. Tidak mengubah dependency berdasarkan versi saja.

## Inventaris asset raster Android pada baseline 4521fd9e

44 existing file dari Git tree, path relatif `apps/android/app/src/lab/res/drawable-nodpi/`. Stable key = basename; source/attribution untuk masing-masing key di ACCOUNT-LOGOS. Seluruh rights/clearance belum diverifikasi untuk distribusi; status source record bukan license. SHA berikut prefix Git blob, bukan digest runtime; bytes ukuran berkas Git. Fallback: unknown mark -> initials/cash; missing card photo -> original generic card (jangan mengaku issuer product). Tidak menambah, menghapus, mengganti, atau mendownload berkas.

| Stable key / file | Role | Bytes | Blob prefix | Dimensions |
| --- | --- | ---: | --- | --- |
| `bpd_diy_mobile.png` | Compact issuer badge | 34912 | `2cac3524d411` | 512×512 (source record) |
| `issuer_allo_bank.png` | Issuer mark | 8834 | `2b2217bfb031` | NOT_MEASURED |
| `issuer_bank_bpd_diy.png` | Issuer mark | 12303 | `00b70bdccb10` | NOT_MEASURED |
| `issuer_bank_jago.png` | Issuer mark | 10858 | `acc8ef2f091a` | NOT_MEASURED |
| `issuer_bank_jateng.png` | Issuer mark | 13842 | `f02d4d38759c` | NOT_MEASURED |
| `issuer_bank_jatim.png` | Issuer mark | 17202 | `6a666a8120e1` | NOT_MEASURED |
| `issuer_bank_mega.png` | Issuer mark | 15852 | `543fb93de329` | NOT_MEASURED |
| `issuer_bank_neo_commerce.png` | Issuer mark | 10470 | `e5f5848df1ba` | NOT_MEASURED |
| `issuer_bank_raya.png` | Issuer mark | 16318 | `600192e5f4d0` | NOT_MEASURED |
| `issuer_bca.png` | Issuer mark | 14218 | `5ee229c4086c` | NOT_MEASURED |
| `issuer_bca_syariah.png` | Issuer mark | 10804 | `9d0f20026bfb` | NOT_MEASURED |
| `issuer_bjb.png` | Issuer mark | 14935 | `7922845498a0` | NOT_MEASURED |
| `issuer_blu_bca.png` | Issuer mark | 10893 | `e74699630e29` | NOT_MEASURED |
| `issuer_bni.png` | Issuer mark | 10053 | `66ea07bef459` | NOT_MEASURED |
| `issuer_bri.png` | Issuer mark | 18205 | `c3b26bd9e054` | NOT_MEASURED |
| `issuer_bsi.png` | Issuer mark | 11482 | `9f6432af44d0` | NOT_MEASURED |
| `issuer_btn.png` | Issuer mark | 7845 | `34944c55f087` | NOT_MEASURED |
| `issuer_cimb_niaga.png` | Issuer mark | 6992 | `e08b808c64f2` | NOT_MEASURED |
| `issuer_dana.png` | Issuer mark | 7087 | `8ff63031534c` | NOT_MEASURED |
| `issuer_danamon.png` | Issuer mark | 9486 | `bf9f02d873cc` | NOT_MEASURED |
| `issuer_dbs.png` | Issuer mark | 10061 | `3274d8b43e8f` | NOT_MEASURED |
| `issuer_gopay.png` | Issuer mark | 7324 | `7050e2134187` | NOT_MEASURED |
| `issuer_hsbc.png` | Issuer mark | 5599 | `33c444406a53` | NOT_MEASURED |
| `issuer_jenius.png` | Issuer mark | 10300 | `8a49105c8f80` | NOT_MEASURED |
| `issuer_linkaja.png` | Issuer mark | 16481 | `0480b39439a0` | NOT_MEASURED |
| `issuer_mandiri.png` | Issuer mark | 7684 | `1ef5a94b0c9e` | NOT_MEASURED |
| `issuer_maybank.png` | Issuer mark | 17101 | `a0a842fe1c57` | NOT_MEASURED |
| `issuer_ocbc.png` | Issuer mark | 11474 | `58fad4bf198a` | NOT_MEASURED |
| `issuer_ovo.png` | Issuer mark | 10328 | `34e7f485cb4a` | NOT_MEASURED |
| `issuer_panin.png` | Issuer mark | 7111 | `db4cab07b0a4` | NOT_MEASURED |
| `issuer_permata.png` | Issuer mark | 8378 | `805b02ad32b0` | NOT_MEASURED |
| `issuer_seabank.png` | Issuer mark | 12959 | `217642ffdc55` | NOT_MEASURED |
| `issuer_shopeepay.png` | Issuer mark | 13594 | `428099e032f5` | NOT_MEASURED |
| `issuer_superbank.png` | Issuer mark | 7899 | `155191df0ce4` | NOT_MEASURED |
| `issuer_uob.png` | Issuer mark | 6727 | `13333ecd35b7` | NOT_MEASURED |
| `mandiri_1.webp` | Issuer card artwork | 246502 | `2bdde4818985` | NOT_MEASURED |
| `mandiri_2.webp` | Issuer card artwork | 156462 | `abc1f3be7cb4` | NOT_MEASURED |
| `mandiri_3.webp` | Issuer card artwork | 221570 | `7b1bab317a99` | NOT_MEASURED |
| `mandiri_4.webp` | Issuer card artwork | 328756 | `a53c8a25a57e` | NOT_MEASURED |
| `mandiri_5.webp` | Issuer card artwork | 321226 | `40369d3bbd65` | NOT_MEASURED |
| `mandiri_6.webp` | Issuer card artwork | 225178 | `739af49d26d0` | NOT_MEASURED |
| `paspor_blue.webp` | Issuer card artwork | 57388 | `41542680fee2` | NOT_MEASURED |
| `paspor_gold.webp` | Issuer card artwork | 56974 | `b3ee1352dee9` | NOT_MEASURED |
| `paspor_platinum.webp` | Issuer card artwork | 60718 | `9fd223d98271` | NOT_MEASURED |
