# AI governance — LL-09

## Authority dan scope

Satu writer; sebelum perubahan recover exact HEAD, branch/triggers, latest decision, owner scope, invariants, affected story IDs dan actual callers. [Decision register](decisions.md) memegang arah dan supersession; [index](README.md) adalah entry point. Jangan mengganti warna, token, baseline, evidence, accepted golden, guard atau exception untuk menyamarkan kegagalan. Tidak ada private chat dump/credentials/customer ledger dalam repo publik.

| Authority | AI boleh |
| --- | --- |
| A | Dalam implementasi yang diizinkan: bug/alignment/overflow/semantics, compose existing shared roles; tidak meminta izin tiap detail rutin. |
| B | Usulkan tuning dalam rentang kandidat, variant dengan slot/reuse; beri status candidate dan bukti. |
| C | Owner approval untuk perubahan palette/brand/font migration/material classes/canonical motion geometry/new family/feature removal/dependency besar/guard lock golden-policy; tidak self-approve. |
| D | Operasi push/CI/APK/merge/deploy/release/spend sesuai izin eksplisit; tahap 2 hanya publish governance pada design-only branch yang aman, satu auto check existing, no installer/merge/deploy. |

Arah desain tidak sama dengan persetujuan pixel/angka, maupun izin cakupan lain. Konflik dengan atomicity, access, privacy, accessibility atau batas izin: hentikan bagian konflik, lanjut aman, minta keputusan.

## Reuse first

Cari [registry](components.md), caller dan lab. Jika beda context, gunakan variant/slot yang jelas; jangan membuat local copy, raw Color/Material default, shader/clock baru per screen, mock WebView. New family request: need yang belum dipenuhi, existing alternatives, role/anatomy/states, allowed variants, story IDs, proof; stable ID baru dan owner decision. Preserve source symbol compatibility atau review migrasi; tidak menghapus row karena sudah tidak dipakai satu layar. Source of monetary truth tetap domain. Product state tidak masuk primitive.

## Enforcement

1. Hard check: existing Python guard + lock fingerprint palette per peran, ID/symbol baseline, duplicate/missing rows, stories, role/source path, named color leakage/alias yang dapat diperiksa. Periksa negatif dengan mutasi memory, no network. Aturan yang belum dapat dibuktikan statis menjadi scope review, bukan PASS palsu.
2. Exceptions: legacy role-based allowances untuk artwork/issuer, geometry calculated, transparent/unspecified, interop. Persempit izin dengan file/peran dan alasan; exception baru perlu decision ID, owner, scope, expiry atau retiring issue. Jangan memperlebar allowlist untuk lulus. Kotlin AST/UAST lint opsional jika regex false negative berulang; tanpa dependency tambahan sekarang.
3. Review manual: kualitas visual/typography/layout/artwork, motion feel/optics, runtime caller/state, accuracy/gesture/access, 120Hz perangkat. Hash/lock bukan security boundary terhadap orang yang boleh mengubah checker; review independen atas lock/guard/golden diperlukan. CODEOWNERS hanya jadi enforcement bila required code-owner reviews disetel; jangan ubah settings sekarang.

Perubahan yang menyentuh palette.md, lock, registry deletion/renaming, canonical motion/foundation/material, test guards, approval receipt, workflow/security policy harus ditandai **contract change** pada diff/handoff, dengan keputusan pemilik. Jangan regenerate lock otomatis dalam checker; mekanisme perubahan baseline future review terpisah. Data-driven geometry/artwork tidak dianggap token baru.

## Handoff minimal

- Exact base/head SHA, branch, scope and owner decision IDs.
- Families/stories yang berubah, caller aktual, source diff, no unrelated refactor.
- Legal/asset status, domain safety and privacy impact, route mapping.
- Check actual result, artifact digest/source/config if any; FAILED/NOT_RUN jelas, tidak menempel output lama.
- Approval scope dan open risks; next concrete action; no auto APK/merge/deploy.

Root dan Android AGENTS menunjuk canonical docs, tidak membuat salinan CLAUDE/GEMINI/Copilot yang berbeda. Adapter pointer saja bila diperlukan. Perubahan policy harus terbaca manusia dan AI tanpa ulang 40 KB chat setiap sesi.
