# Phone performance check (synthetic Android lab)

**Owner feedback**: on 15 December 2026 at 23:59 WIB, Yasman installed
`433e29463908414b8547089268d96abd51d10aaf` and rejected its design and
responsiveness. This is the first physical look at a **debug** build, not a
controlled numerical benchmark. It remains a real usability rejection; an
optimized build does not reverse it. Do not carry that result over to
`e82d4b73` or a later profileable build.

## Quick check without a PC

Install only the new **LAB PROFILE** sample with its own identity once the
exact build is verified. Keep the old lab and web available; no uninstall or
app-data reset is needed for this comparison. This sample works only with
fictional data. A disposable CI signer is not a stable update channel. Two
different signers cannot be used as an in-place update for the same package.

1. Keep the same phone, screen refresh setting, animation scale, power mode,
   theme and text size for each run. Let the phone cool if warm. Record model,
   Android version, and battery/refresh setting (not a serial number).
2. Open the lab. Quickly tap **Jurnal → Akun → Dasbor** three times. Scroll
   Jurnal down and back once, then switch away, return and check position.
3. Tap **+**, type **12500**, open an account picker, then go back. Confirm
   the amount and keyboard still behave correctly. Repeat once. Do not
   disable animations for the test; reduced-motion is a separate use case.
4. Report where it felt slow, whether **tap feedback** or **usable content**
   was late, and whether the balance chart, paired tiles, and editor are clear.
   Note which version was open. Screen recording is optional and clues only:
   recording itself can affect timings and is not a performance trace.

## Optional measured check directly on the phone

[Android System Tracing](https://developer.android.com/topic/performance/tracing/on-device)
can record from the phone's Quick Settings or developer settings, without
USB or a PC. Exact menu wording and category availability depend on the
device. Use only the synthetic lab in the recording, close unrelated
screens, and keep the capture to roughly 10–15 seconds and one journey. Stop
via the trace tile or notification and save it locally. This is a system
trace: it can expose other app/process names. Do not attach it to the public
repo or expose personal screens; share seeded summaries only, or explicitly
approve private transfer if diagnosis requires the raw trace.

On Android 12+, select graphics/frame timeline when the device offers the
data source. If FrameTimeline is not collected, record **NOT MEASURED**;
absence does not mean no jank. [Perfetto UI](https://ui.perfetto.dev/) can
parse a trace locally in a supported browser; don't use an upload/share
feature. If that UI is awkward on the phone, the numerical check can be
deferred. The repo's
[local SQL](../../../scripts/lab/perf/phone-frame-summary.sql) aggregates
only Lajur lab frame IDs and reports deadline overrun with match counts.
It uses app-surface completion, not an independently verified presentation
latency. The query includes no personal fields, but the input trace still
does. If match coverage is low or zero, diagnose the trace and don't quote a
percentage as a verdict. The SQL has synthetic fixture tests; it has not
yet been validated on Yasman's hardware.

## Evidence hierarchy

- **Physical, release-like A/B (required for acceptance)**: same app/fixture,
  task, conditions and input. A debug APK versus optimized APK is useful
  for qualitative comparison, not isolating source changes. Match two
  signed, non-debuggable, R8 builds for a numerical regression comparison.
  Alternate A/B/B/A over at least three repeats per flow and report per-run
  counts, median/tail deadline overrun, long frames and capture coverage.
  Keep the motion and effects enabled. Use the existing solid fallback
  only as a single-variable diagnostic, not a replacement design.
- **Perfetto FrameTimeline** separates expected/actual app and compositor
  work; examine UI, RenderThread, GPU, SurfaceFlinger and memory pressure.
  Do not blame recomposition or blur from a timing number alone.
- **Macrobenchmark** measures startup and frame deadline distributions with
  explicit compilation modes on a physical or separately labeled emulator
  device. Use `CompilationMode.None` and controlled partial/profile runs to
  separate runtime changes from profile effects. R8 and non-debuggable
  profileable packaging are prerequisites, not results. A Baseline Profile
  should come from the real dashboard/journal/picker journey, not guessed
  rules; it is not a treatment for persistent layer cost.
- **JankStats** can later provide bounded, opt-in app-owned summaries grouped
  by screen state. It's window-scoped, so a dialog is a separate observation
  boundary. Avoid per-frame disk/log writes, network, or capturing contents.
  There is no claim of JankStats telemetry in this checkpoint.
- **Host tests and PNGs** can prove branches, click/scroll/gesture behavior
  and settled layout. They cannot measure physical rendering or earn visual
  owner approval. iOS readiness evidence remains separate.

Primary sources: [Android Compose performance](https://developer.android.com/develop/ui/compose/performance),
[Baseline Profiles](https://developer.android.com/develop/ui/compose/performance/baseline-profiles),
[Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview),
[Macrobenchmark frame metrics](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics),
[JankStats](https://developer.android.com/topic/performance/jankstats),
[Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline).

## Toolchain and design research readback

- Current tested catalog is Kotlin/KMP and Compose compiler **2.2.21**, CMP
  **1.8.2**, Android Compose BOM **2025.05.01**, AGP **8.10.1** and Gradle
  **8.11.1**. The current iOS CI pins Xcode **26.0.1**. These are independent
  coordinates; don't mix artifact versions based on names alone.
- The [official CMP matrix](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html)
  maps CMP **1.13.0** to Jetpack Compose **1.13.0**. Android's
  [Foundation release history](https://developer.android.com/jetpack/androidx/releases/compose-foundation)
  lists a **1.13.1** Android patch separately. JetBrains'
  [KMP matrix](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html)
  lists Kotlin **2.5.0**, Gradle **8.14–9.8.1**, AGP **8.8.2–9.4.1** and Xcode
  **27.0** as its compatibility row. The Compose compiler plugin follows
  Kotlin. Upgrade inference: the documented newest pair is a separate
  toolchain/Xcode experiment, not a safe one-line BOM bump on this track.
  Keep the current lane for the next measured candidate; isolate any upgrade
  with locked resolutions and actual Android/iOS builds before adoption.
- Google's [Android CLI Compose performance skill](https://github.com/android/skills/blob/be1f7881aa19e20341208930ef7527eaca102d83/jetpack-compose/jetpack-compose-performance/SKILL.md)
  distinguishes composition, layout, draw and stability; it also distinguishes
  recent APIs from remedies supported by the current Compose version. Read
  applicable references before edits. Apply those principles to the real
  rail, lazy journal, charts, overlay layer and state ownership; never add
  annotations just to manipulate a recomposition count.
- [Now in Android's benchmark sources](https://github.com/android/nowinandroid/tree/main/benchmarks)
  and [Google's Compose performance codelab source](https://github.com/android/codelab-android-compose)
  are useful models for realistic interactions and explicit startup/profile
  variants, not evidence that Lajur improved.
- [Worthful](https://worthful.app/) demonstrates hierarchy through grouped
  financial concepts and useful account/category identity. Take the readable
  relationships, not its assets, screens or branding. Apple's guidance on
  [motion](https://developer.apple.com/design/human-interface-guidelines/motion)
  and [materials](https://developer.apple.com/design/human-interface-guidelines/materials)
  is reference for feedback and layer hierarchy. Preserve Lajur's D039/D040
  decisions, opaque primary surfaces and selective floating glass; seek owner
  judgment from interaction, not a prettier static rendering.
