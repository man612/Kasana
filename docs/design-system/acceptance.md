# Native Design Lab & acceptance — LL-08

**Tahap governance bukan implementasi atau APK.** Enam area katalog: foundations, materials, components, motion/interaction, screens/journeys, evidence/performance. Satu Compose implementation/call path dipakai produk dan lab, bukan demo paralel. Synthetic fixtures deterministic/IDR-EN, temporary state dan explicit replay. Katalog aktual memiliki sebagian representative controls dan FrameProbe; perlu perluasan sesuai registry nanti. Jangan akses buku connected/private atau data real.

## Evidence registry

[Components](components.md) merupakan satu inventory kanonik 61 family, masing-masing story suffix wajib relevan (ID = family ID + "/" + suffix). Semua story baru **NOT_RUN**. Per family uji normal/populated, states/boundary specific, risk-based configuration (theme, font, width, locale, reduced motion, privacy, API/GPU). Tidak Cartesian product. Tambah journey cross-family untuk nine surfaces: dashboard+transactions populated, wallet swipe, journal filter/scroll, sheet open/close/interrupt, money rapid input, transfer unknown/recovery, chart scrub, budget month, connected privacy/fallback. Pertahankan route/backend gates terpisah.

Receipt schema (satu skenario/revisi/konfigurasi, bukan fake data):
- story ID, family, route/caller, source SHA, APK build SHA/digest jika ada, theme/accent/locale/font scale/dp/API/renderer/device refresh mode, state/phase/fixture ID.
- expectation/actual, evidence path/digest, status dan limitations; owner approval ref/scope/date berbeda dari test. Dedup identitas konfigurasi dan hash/path; tidak mengganti golden untuk menyamarkan regresi.
- Direction-approved, implemented, host-verified, device-verified, owner-accepted adalah dimensi berbeda. Hanya klaim hasil yang benar-benar diukur; source/fingerprint changed invalidates affected evidence. No screenshots or financial payload from real user.

| Evidence | Membuktikan | Tidak membuktikan |
| --- | --- | --- |
| Python guard/negative checks | invariant tertentu, struktur dan baseline | runtime/keindahan/finansial menyeluruh |
| Host Compose snapshot | layout di config tertentu | optical GPU, real FPS, owner taste |
| Virtual Compose clock & semantics | fase, interruption, input semantics | realtime performance |
| Exact Profile APK/on-device | runtime dan jank pada config itu | setiap device/route |
| Owner approval | kualitas desain pada scope/revisi disetujui | seluruh parity/release gates |

Historis, **bukan hasil tahap 2:** run [51096135767](https://github.com/man612/Kasana/actions/runs/51096135767) 949 host checks passed, archive 640 PNG unik (163 motion names; 654 screenshot entries, duplicate paths), physical NOT_RUN. Host 11m40s; profile 12m48s failed pada installed exercise Android 15 sesudah assemble/lint berhasil. Sebab tidak dipastikan. [51112522937](https://github.com/man612/Kasana/actions/runs/51112522937) design-only 3m50s sukses, Python ~4s/JVM 3m24. Jumlah bukan skor acceptance.

## 120 Hz proof

120Hz = 8.33ms frame interval, sasaran >=99% frame memenuhi deadline pada jalur utama/device aktual ([bukti G45 parsial](../lab/native/preview/performance/g45/pacing/Profile-120.md), target belum terpenuhi), tidak jaminan untuk semua perangkat. Setelah authorization: exact Profile non-debug APK, refresh mode aktual 120Hz, kondisi thermal/brightness/dataset sebanding. Benchmark dashboard, wallet swipe, journal scroll besar, optic sheet, rapid nominal, tab transition/reversal; A/B glass vs solid. Existing FrameProbe 1200 ring, total/deadline, P95/P99 duration, lost reports, refresh saat summary; rate vote tidak menjamin mode screen. Catat frame count dan missed/deadline serta P95/P99 frameOverrunMs/CPU durations jika Macrobenchmark tersedia. Perfetto FrameTimeline untuk diagnosis failure, jangan repeated full suite tanpa sebab. Synthetic only. Baseline Profile membantu startup/compiled CPU path, bukan jaminan GPU/FPS.

## CI proportional, existing gates unchanged

- DISCUSSION: no CI/build. CONTRACT: one local Python check and mutation unit tests; inspect branch/workflow. Existing design-only push workflow max 8min, two local guards + five focused JVM classes, installer tasks forbidden; do not trigger integration branch.
- IMPLEMENTATION (separate permission): inspect affected callers, static + relevant targeted tests; fix deterministic errors first. No repeating unchanged deterministic failures; one retry for evidenced transient runner fault if needed/authorized.
- CANDIDATE (separate permission): complete required host/financial/route/release-like gates on same candidate revision, parallel if independent; physical and owner evidence later. Do not replace full gates with FAST. No skip-check tricks, no workflow changes for this phase. Path-filter skips can leave required checks pending, do not alter gates.
- PR/review receipt: executed / failed / not run, exact source; no merge/deploy/release unless permission.

Refs [Android Compose previews](https://developer.android.com/develop/ui/compose/tooling/previews), [Compose animation testing](https://developer.android.com/develop/ui/compose/animation/testing), [Macrobenchmark metrics](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics), [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline), [Showkase](https://github.com/airbnb/Showkase), [Roborazzi](https://github.com/takahirom/roborazzi), [GitHub skipped workflows](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/skip-workflow-runs).
