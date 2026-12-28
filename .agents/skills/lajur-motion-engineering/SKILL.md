---
name: lajur-motion-engineering
description: Implementasi dan audit gerak Compose Lajur, termasuk gestur, transisi, digit dan Motion Studio.
---

Gunakan branch dan checkpoint yang dikonfirmasi pemilik. Ikuti `apps/android/AGENTS.md` dan kontrak LL-04, LL-07A, LL-08.
Cari pemanggil di `apps/android/app/src/lab/kotlin/id/lajur/lab`. Ubah pemilik perilaku bersama terlebih dahulu.

- Pilih keluarga dan story di `docs/design-system/components.md`. Lihat [peta implementasi](references/contract.md) saat mengubah perilaku atau menguji.
- Jalankan `python3 -B scripts/design-system/motion.py`. Opsi `--out <folder>` menghasilkan inventaris panggilan dan jalur.
- Baca [seleksi dependensi](references/selection.md) hanya bila mengusulkan library atau mengubah tooling.

Jangan tunda input atau mutasi buku. Jangan simpan gambar atau nominal keluar. Laporkan pengujian host dan pengukuran perangkat secara terpisah.
