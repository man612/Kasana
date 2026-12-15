# R04 frame attribution and 120Hz research — 15 December 2026

Parent ce9ece83750aa0869520825fc4e3aff63388b6d1, lab/worthful-ui. Research and diagnostic only; no runtime source/design change, deployment or acceptance. The local Windows worktree has pre-existing unrelated local files preserved. Vue 3.5.46, Vite 7.3.7, installed TanStack Virtual core 3.15.0.

## Production baseline admission

Attempted isolated Vite production-mode fixture build with NODE_ENV=production, existing portable vite.worthful-lab.config.mjs, new ignored output .dist/r04-ce9ece8, NODE_OPTIONS heap cap 1536MiB, 150s time limit and free physical memory guard 1,800,000 KiB. No VM, WSL, Docker, or additional browser during build. Guard stopped the spawned process tree after approximately 61s, minimum sampled free memory 1,786,956 KiB; exit 1, no index.html. RAM recovered to ~3.5 GiB free. Do not raise heap or retry heavy local builds. Existing PWA and local dev server unchanged.
- Vue development warnings, prop validation and devtools overhead are not representative of compiled production: https://vuejs.org/guide/best-practices/production-deployment.html
- Vite distinguishes mode and NODE_ENV: https://vite.dev/guide/env-and-mode
- Existing .github/workflows/check-source-code.yml frontend job explicitly uses a 4096MiB heap; it has manual dispatch but fans out into a full matrix. Consider a narrow, isolated fixture-only production build on a verified no-cost runner, artifact plus exact SHA, no deploy, no secrets, no PR163 interference. Not dispatched or configured in this research round.

## Frame attribution experiment

New diagnose-frame-attribution-r04.mjs ran four fresh contexts in ABBA order (normal/reduced/reduced/normal), one browser, 390x844 mobile emulation, synthetic loopback only, sound off in isolated contexts to remove audio startup confound. Each sampled cold Journal, Accounts, warm Journal, first and repeat transaction editor; total 20 phases, zero page errors, LoAF supported. Reduced motion is a diagnostic factor, not a design change.

Timing from start of automated phase, including automation/CDP overhead, to scoped row visibility or enabled amount; not pure event latency or actual physical paint. Each window includes another 420ms after readiness. Samples are small, not statistically representative.

| Phase | Normal: readiness ms | Reduced: readiness ms | Normal: longest task ms | Reduced: longest task ms |
| --- | --- | --- | --- | --- |
| Journal first | 389 / 341 | 334 / 345 | 111 / 91 | 116 / 120 |
| Accounts | 171 / 151 | 154 / 150 | 62 / 64 | 71 / 70 |
| Journal warm | 183 / 205 | 204 / 203 | none / 73 | 59 / 71 |
| Entry first | 259 / 241 | 211 / 226 | 124 / 126 | 102 / 117 |
| Entry repeat | 141 / 160 | 126 / 135 | 58 / 79 | 51 / 54 |

Important source attribution:
- Cold Journal: route import.then (92–120ms attributed script duration, 40–75ms forced style/layout); _api.ts Response.json.then (84–102ms main attributed callbacks, 25–34ms forced style/layout). This is the initiating async callback and downstream work, NOT proof that module import or JSON parsing alone takes that time. Profile component creation and subsequent Vue update flushes independently.
- Warm Journal: ResizeObserverCallback attributed 39–68ms including forced style/layout 12–26ms, plus dock feedback timer callback 32–41ms including forced style/layout 11–18ms. Indicates reactivation/measurement path, not isolated callback overhead alone.
- Entry first: dock feedback timer callback attributed 103–126ms with 29–36ms forced style/layout. Timer resolves the feedback barrier and downstream form construction; the timer itself is not the root cause. Repeat 52–80ms.
- Reduced motion does not eliminate blocking; first Journal sometimes worsens. First/repeat editor sample lower with reduced motion but still above budget. Do not globally disable animation or conflate CPU-bound setup with compositor performance.
- LoAF threshold is 50ms, cannot establish 8.33ms budget; raw JSON under ignored .runs, attribution is not hardware presentation. Reference https://developer.chrome.com/docs/web-platform/long-animation-frames and https://developer.chrome.com/docs/devtools/performance/reference.

## Architectural research and next acceptance experiments (in priority order)

1. Obtain production baseline before major rewrite. Existing dev results include Vue dev overhead and Vite module graph. Build isolated artifact off-device only after confirming no cost and authority; compare same source/fixtures/cadence, cold and warm separately. No assumption a production build solves all blocking.
2. Cold Journal: split critical route shell/list creation from optional controls and ancillary query observers. Source JournalPage currently creates toolbar, upcoming section and main list query/summary; TransactionsList mounts after isFetched. Measure mount and API-result Vue flush separately using trace or user timing. Prototype stage boundaries one at a time, preserve first usable screen, loading/empty/error states, list summary consistency, deep links, filters and scroll anchor. No delayed critical fields, blanket data deferral or arbitrary sleeps.
3. Entry: isolate mount cost of required visible amount/account/category/date/type fields from closed confirmation/optional picker infrastructure. Previous lazy-dialog experiment in Dashboard/Payees was not beneficial; no blanket lazy mount. Test isolated dialog root lifecycle, first/next entry, dirty confirm/cancel, nested overlays, keyboard/focus and rapid navigation. Measure first visible feedback, fully usable fields, long tasks and actual presentation separately. Do not leave a form that looks interactive before it is ready.
4. Warm Journal: consider stable row geometry keyed by item and viewport, with real ResizeObserver updates and bounded retained state. Installed core 3.15.0 source does not contain useCachedMeasurements/useAnimationFrameWithResizeObserver. Current upstream docs describe them; do not assume local API exists or upgrade blindly. Upstream explicitly warns deferring observer processing generally adds latency: https://tanstack.com/virtual/latest/docs/api/virtualizer . Earlier batched measurement/cache experiments rejected; avoid repeating.
5. Targeted containment/offscreen work only if trace shows paint/layout pressure: content-visibility auto can skip offscreen rendering but adds containment and accessibility implications; don't apply blindly to measured rows, sticky elements, popovers or full page. https://developer.mozilla.org/en-US/docs/Web/CSS/Reference/Properties/content-visibility ; https://developer.mozilla.org/en-US/docs/Web/CSS/Reference/Properties/contain .
6. Task slicing for independent work: prefer actual separation of critical work from noncritical; scheduler.yield where supported, fallback with cancellation; microtask/nextTick alone does not guarantee a paint. Never defer security checks or financial consistency. https://web.dev/articles/optimize-long-tasks ; https://developer.mozilla.org/en-US/docs/Web/API/Scheduler/yield .
7. Preserve transform/opacity motion and approved glass. Use compositor/raster trace and screenshots to assess expensive filter/paint, not blanket will-change. https://web.dev/articles/animations-guide ; https://web.dev/articles/rendering-performance .
8. Physical 120Hz acceptance: distinguish browser callback cadence and presented frames. WebKit MotionMark measures actual callback rate; device/platform power policies can vary. WebKit issue 272165 fixed historical iPhone issue; issue 272226 currently macOS web-app-specific, includes reports of iOS/iPadOS 26 correction, not evidence every device/PWA supports 120Hz. https://webkit.org/blog/14908/motionmark-1-3/ ; https://bugs.webkit.org/show_bug.cgi?id=272165 ; https://bugs.webkit.org/show_bug.cgi?id=272226 . Test standalone PWA and browser separately on actual capable Android/iOS, with thermal/power state noted. Target 8.33ms, <1% estimated missed slots plus compositor presentation evidence and no >50ms long task; keep functional checks.

No claim of improved FPS in this research round. Previous runtime fixes retained. Need production/typecheck/lint and physical acceptance. Main, stable preview, real data and PR163 untouched.
