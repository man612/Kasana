# R04 cross-application performance audit and drawer dependency research — 15 December 2026

Parent 3acae41c9a03e4ad213ec9589bf455d5ffd8dad6, lab/worthful-ui. Read-only runtime investigation, synthetic loopback development lab, installed headless Chromium 390x844. No production runtime/dependency change or acceptance. Main, PR163, stable PWA and real data excluded.

## Current installed versions and route audit
Vue 3.5.46, Reka UI 2.9.8, Vaul Vue 0.4.1, TanStack Virtual core 3.15.0, Vue Query 5.100.14, Tailwind 4.3.0, Konsta 5.6.0, Vite 7.3.7. Ran existing perf-all-menus-repeat.mjs twice across 21 paths (42 visits in one browser, synthetic data, 350ms post-navigation window). All observed zero page errors, horizontal overflow and route error surfaces. Budget redirected to a concrete budget ID both times. Navigation and two-rAF time proxies, not guaranteed content readiness; small DOM counts on empty/loading routes do not certify visual completeness. Dashboard first sample is initial-route revisit, not cold startup. Warm p95 callback gap 17ms on 19/21 routes (Dashboard 100 and Payees 84), but max 151ms on Journal and Budget. No physical 120Hz claim.

| Route | First two-rAF proxy ms | Repeat proxy ms | First max task ms | Repeat max task ms | Last DOM |
| --- | ---: | ---: | ---: | ---: | ---: |
| Dashboard | 26 | 37 | — | 84 | 558 |
| Journal | 111 | 168 | 90 | 76 | 301 |
| Accounts | 91 | 74 | 73 | — | 141 |
| Budget | 172 | 171 | 109 | — | 240 |
| Goals | 173 | 52 | — | — | 156 |
| Trackers | 121 | 41 | — | — | 163 |
| Recurring payments | 69 | 26 | — | 51 | 218 |
| Cash flow | 175 | 95 | 78 | — | 360 |
| Appearance | 181 | 41 | 101 | — | 178 |
| Analytics | 35 | 28 | — | — | 84 |
| Loans | 82 | 30 | — | — | 22 |
| Inventory | 26 | 31 | — | — | 22 |
| Investments | 70 | 33 | — | — | 19 |
| Transaction groups | 43 | 34 | — | — | 90 |
| Optimizations | 66 | 29 | — | — | 57 |
| Automations | 67 | 33 | — | — | 26 |
| Categories | 117 | 59 | 62 | 52 | 177 |
| Tags | 38 | 22 | — | — | 44 |
| Payees | 69 | 32 | 203 | 86 | 573 |
| Currencies | 71 | 31 | — | — | 49 |
| Import | 49 | 32 | — | — | 124 |

Dash indicates no detected >50ms task, not zero work. Raw ignored .runs/perf-all-menus-r04-full-audit.json. No causal comparison with older run; different runtime conditions.

## Stack-attributed rendering traces
One sequential instrumented visit per path; tracing overhead and automation geometry checks can perturb results. Totals per observation window, not a single frame; not additive to elapsed time without accounting for nested events.
| Path | Style total ms | Layout total ms | Paint total ms | Long tasks ms |
| --- | ---: | ---: | ---: | --- |
| Journal | 79.4 | 39.2 | 19.9 | 106,130 |
| Entry | 41.5 | 11.0 | 9.8 | 168 |
| Payees | 16.3 | 60.5 | 7.3 | 97,128 |
| Dashboard | 74.7 | 18.8 | 10.9 | 110 |

Specific forced reads in installed transformed source:
- Vaul mt() initial window.innerWidth/innerHeight (vaul-vue.js lines 182–183), called during DrawerRoot setup even without snap points: Journal style event 20.1ms; Dashboard 10.1/8.5/4.4ms.
- Vaul onMounted scroll tracking r() reads window.scrollY (line 363, called line 365): entry style event 22.3ms and layout 5.6ms; Dashboard 15.7/8.0ms style and 5.1ms layout. Reads can flush pending styles/layout; duration is not the intrinsic cost of reading a numeric property.
- Vue Transition forceReflow on leave: Journal layout 18.3ms, Dashboard style 11.7ms, Payees style 10.5ms. Need transition-lifecycle proof before changing animation engine; no removing motion to inflate benchmark.
- Payees virtualizer measureElement from row ref: one layout event 40.3ms, another callback 18.4ms. Investigate stable geometry and one measurement authority; previous compact DOM pruning failed to improve latency, previous Journal batching/cache rejected. Avoid blindly applying newest virtualizer options to installed 3.15.0.
- Chrome main-thread paint events were smaller than style/layout in these samples; GPU raster/presentation not captured, so not proof glass is cheap on phones. Existing scoped dock coverage already implemented. Current formatter helper already has bounded Intl cache, query-client has explicit persisted reference keys and excludes volatile financial snapshots; do not globally extend stale time, disable reactivity, cache balances or reintroduce old fixes.
Raw full traces and summary in ignored .runs/r04-full-trace-*.json.

## Controlled Vaul geometry diagnostic
New diagnose-vaul-geometry-r04.mjs: fresh contexts A/B/B/A, one browser, fixed viewport and scroll geometry asserted unchanged before/after each phase, audio off for isolation. In B only, intercept exactly one Vite Vaul module response, substitute pre-action settled innerWidth/innerHeight and initial scrollY reads. No disk/vendor patch, retain original resize/scroll handlers. Diagnostic assumptions invalid for real orientation/keyboard/body-scroll changes; never ship this snapshot approach. Four contexts/12 phases, no page errors, overflow, modal focus loss. PASS means diagnostic executed, not performance acceptance.
- Journal A ready 279/316, B 268/341ms; style A 62/73, B 63/67; max long A 79/100, B 81/82. Inconclusive.
- Entry A ready 233/211, B 200/221ms; style A 32/32, B 26/27; layout A 10/10, B 8/8; max long A 124/111, B 105/110. Modest isolated reduction, not broad FPS fix.
- Dashboard A ready 169/308, B 196/318ms; style A 54/55, B 54/53; max long A 70/91, B 87/79. Inconclusive.
No runtime source change retained. Raw .runs/r04-vaul-geometry-ab.json.

## Dependency and architectural decision
Upstream explicitly declares Vaul Vue unmaintained, recommends Reka UI Drawer: https://github.com/unovue/vaul-vue . Installed Reka 2.9.8 has no Drawer directory; current upstream docs label new Drawer Alpha: https://reka-ui.com/docs/components/drawer . It supports controlled open with cancelable dismissal reason, swipe, snap points, keyboard provider, focus, nested overlays; API and CSS are not drop-in equivalents. Release notes show ongoing fixes to swipe and focus: https://github.com/unovue/reka-ui/releases . Do not guess latest package version or install automatically. Local wrapper boundary has 8 files importing Vaul (including test), 25 source matches for Vaul imports/attributes/nested handling; existing data-vaul-no-drag, drawer selectors, handle-only, nested root/body scroll lock, keyboard fitting, exit stacking, dirty guard and swipe behavior need preservation. A scoped Reka candidate with pinned compatible version on separate lab branch is justified, not a full migration or automatic dependency upgrade. Compare same production build and test clean/dirty/saving, cancel swipe, nested overlays, scroll ownership, focus return, keyboard, reduced motion, 320/390/wide viewport, and actual iOS/Android. Alternative bounded legacy wrapper/lazy roots only when trigger and lifecycle equivalence proven; no speculative replacement. Reka Alpha may regress behavior; keep Vaul fallback until gate passes.
- Parallel priority: Payees dynamic measurement, Journal cold route/data flush, Dashboard multiple closed drawer roots and chart mount, Budget redirect/content readiness. Build exact-head production before accepting architectural speed claims.
- Vue performance: https://vuejs.org/guide/best-practices/performance (stable props, virtualize, shallow reactivity only for genuinely immutable large data). Chrome forced reflow: https://developer.chrome.com/docs/performance/insights/forced-reflow . TanStack Virtual: https://tanstack.com/virtual/latest/docs/api/virtualizer . Chrome frames/GPU/raster: https://developer.chrome.com/docs/devtools/performance/reference . Apple ProMotion dynamic rates: https://developer.apple.com/documentation/quartzcore/optimizing-iphone-and-ipad-apps-to-support-promotion-displays . Do not equate callback cadence and actual presentation, no always-120 guarantee on adaptive displays.
- Production baseline blocker: previous guarded Windows build stopped at memory threshold, not retrying. GitHub connector verified repository visibility public and default branch main; standard Linux hosted runner 4 CPU/16GB is documented free for public repos: https://docs.github.com/en/actions/how-tos/write-workflows/choose-where-workflows-run/choose-the-runner-for-a-job . Larger runners/storage are separately governed: https://docs.github.com/en/billing/concepts/product-billing/github-actions . Next narrow branch-only standard runner job, exact candidate SHA, fixture build and benchmark in same job, no artifact/cache upload, no secrets, no deployment, no full-matrix dispatch, no workspace billing changes. No runner dispatched or configured this turn. Need verify workflow policy and scope before executing. Existing local RAM recovered ~3.4GiB.
- Acceptance: exact production SHA with no visual/financial regressions, first visual feedback <=33ms, warm usable <=100ms, initial modal response <=50ms, 8.33ms budget during active 120Hz motion, <1% missed slots with physical presentation trace, no >50ms task in critical interaction. Record actual screen refresh, device thermal/power state, browser/PWA and trace method. The 60Hz harness cannot pass physical target.
