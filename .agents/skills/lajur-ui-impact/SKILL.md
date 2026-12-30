---
name: lajur-ui-impact
description: Menelusuri dampak perubahan komponen, token dan motion Lajur pada aplikasi Expo TypeScript.
---

Dari root, periksa commit dan status. Buka sumber bersama di apps/mobile/src/ui.tsx dan identifikasi simbol sebenarnya. Contoh untuk tombol dan bidang masukan berikut menggunakan binary dari lockfile.

```sh
git rev-parse HEAD
git status -sb
rg -n '\b(Button|Field|colors|motion)\b' apps/mobile/src
npx --no-install ast-grep run -l tsx -p '<Button $$$PROPS />' apps/mobile/src
npx --no-install ast-grep run -l tsx -p '<TextInput $$$PROPS />' apps/mobile/src
rg -n '#[0-9a-fA-F]{6}|\.duration\(|fontSize:|borderRadius:' apps/mobile/src
```

Periksa alias, re-export, wrapper dan konsumen transitif dengan Find All References TypeScript. Pisahkan keputusan global dari data dan aksi per fitur. Hasil pencarian sintaks perlu diperiksa, terutama JSX dengan children. Untuk penggantian massal gunakan pola ast-grep dengan --rewrite, baca diff sebelum menerapkan -U. Batasi ke apps/mobile/src. Jangan mengubah hasil generator.

Verifikasi typecheck, lint, serta dua alur yang terpengaruh pada development build. Gunakan Agent Device hanya pada perangkat yang disetujui. Cek fokus, keyboard, Back, reduced motion dan pembaca layar sesuai perubahan. Catat perbedaan antara bukti perangkat dan bukti web.
