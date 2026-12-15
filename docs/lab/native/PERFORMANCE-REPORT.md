# Native performance: baseline and acceptance

**G-N6: OPEN.** Before physical measurement, do not claim that Compose is
faster, that the app meets a 50 ms readiness target, or that it runs at 120 Hz.
PNG rendering, simulator time, debug APK install and host-side tests answer
different questions.

## Retained source measurements

The [web baseline handoff](../native-handoff/START-HERE.md) records exact
`3f19afa12a51723886f3807238986538edc23b91`. Production web build: 55.69 s for
the Vite step, about 2,370 MiB peak RSS, reused dependencies. Browser emulation
collected 52 ABBA interactions at approximately 60 Hz. Production median:
sidebar 127 ms, first Journal 144.5 ms, Accounts 45.5 ms, Dashboard 33 ms,
Journal repeat 97.5 ms, editor 127.5 ms. Missed callback slots 65/1,011 (6.43%).
These are browser proxies; the historical target was not met. Do not combine
them with a different revision or present them as on-device frames.

## Fair physical comparison

1. Use the same Android phone, actual display refresh, system font scale,
   density, theme, locale, power and thermal conditions. Record OS, SoC/GPU and
   actual refresh. Battery Saver can change refresh; check the setting rather
   than inferring 120 Hz from the device model.
2. Use the same frozen data (572 synthetic records, 6 accounts) and scenario.
   Verify the exact fixture of each side. A rerun of a date-dependent generator
   is comparable only if both variants use the same freeze and projection;
   historical browser JSON alone cannot establish that. Isolate request time
   from UI time if comparing a web backend to local Android data.
3. Compare production-mode web with release-like/profileable Compose. Keep
   cold, warm and hot samples separate; record compilation/baseline-profile
   mode and startup workload. Counterbalance order, retain raw outliers,
   include sample counts and avoid asserting tail precision from a small sample.
4. Record first feedback and usable readiness separately for sidebar, each tab
   switch, long Journal scroll, dashboard/detail chart, editor, nested picker,
   IME, Back, rapid reversal and restore. A frame is not usable if controls or
   focus are not ready or if a stale actor's data is displayed.
5. Collect actual presentation and jank using
   [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline)
   and [Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview).
   Report P50/P95/P99, sample count, missed frames, CPU/GPU/memory and long
   blocking work per scenario; use recompositions only to diagnose.
6. Use sanitized synthetic traces only. On-phone lab timestamps are useful
   markers but do not replace presented-frame data. Do not expose ADB,
   require a local emulator or clear a device's user data.

Targets (not results): feedback next frame, warm usable and modal usable
≤50 ms, <1% jank, no input-blocking work >50 ms, no lost draft, crashes,
ANRs or finance discrepancy. At actual 120 Hz the frame budget is about
8.33 ms; record the budget at actual 60/90 Hz when applicable. Test motion
interruption and reduced motion; do not disable all motion to pass.

## Result row for each case

Record source SHA / build / fixture hash / device settings, scenario and ready
definition, cold or warm, number and order of samples, feedback/readiness
P50/P95/P99, jank and resource metrics, comparison, limitations, and exact log
or trace digest. Mark not measured if no physical device is available.
