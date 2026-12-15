# R04 scoped style invalidation - 15 December 2026

Experimental successor of 42206b091f7d4e3a89b4d15cfee112a5f5a4297c. Windows loopback synthetic Vite development lab, installed Chromium, 390x844 mobile emulation. No production acceptance.

## Diagnosis and controlled experiments

CDP timeline/invalidation trace on an Accounts -> retained Journal visit: 44 UpdateLayoutTree events (220ms aggregate), 24 HTML subtree invalidations, 30 :has()-related invalidations on the route wrapper. The expensive work is style recalculation, not predominantly layout or paint. Trace did not emit SelectorStats; attribution rests on the intervention rather than individual selector timing.

Changing only the overlay selector in a live CSSOM did not improve timings consistently (A 204-240ms, B 200-238ms). This was rejected as an inconclusive intervention. Fresh isolated contexts with the overlay selector and the two dashboard ancestor selectors replaced in the Vite CSS response, sequence A/B/B/A, three repeat visits per context, no overlays during measurement:
- A style ms: 207,189,195,190,208,208; median 201. Longest task per sample 219,201,208,204,219,215ms.
- B style ms: 33,30,31,31,29,30; median 30.5 (84.8% lower). Long task samples 60,52,none,53,none,none ms. Both conditions had 11 mounted clean rows. No individual-selector attribution or statistical device claim.

## Source implementation

- Move the existing overlay order state into overlay-layer-stack.ts, with one read-only order and derived coverage state. Dock gets a local attribute from that same stack; closing/nested lifetime remains governed by existing primitive exit logic. Replace root :has() with local coverage selector. No new observer or global attribute.
- Mark outgoing editorial Dashboard frame in the existing before-leave hook using a single DOM check. Clear on after-leave, cancellation and enter. Replace both ancestor :has() rules with marker selectors. Snapshot the editorial state at departure rather than repeatedly querying descendants during exit.
- Keep original glass values, exit transition geometry, motion timings, scope and feature behavior. No fixed row heights, overscan reduction, query mutation or new dependency.

## Exact-source verification (precommit)

- New verify-render-invalidation-r04.mjs PASS: five repeat visits style 31,29,30,30,27ms; layout 8,10,10,9,8ms; long task only 58ms in one sample; 8 clean rows per sample (separate run from A/B). Original 12px blur/saturate(1.35) on both dock surfaces; none when covered; remains covered when nested picker closes; returns after final exit. Editorial Dashboard exit marker, absolute geometry, inert, cleanup verified.
- Retained Journal seven cases PASS; 450->450, 1100->1100, 0->0, 456->456; normal anchoring restored; deep-link priority and overlay eviction.
- Touch PASS: initial frame callbacks 2.8-13.5ms; route samples 135.3,76.5,39.5,72.4,119.5ms (Journal, Accounts, Dashboard, Journal, Add). Worst sampled long task 101ms (prior checkpoint 412ms). No proof of actual paint/INP.
- Scroll diagnostic PASS: eight positions, 8-11 visible and 13-17 mounted rows, p95/max 17ms vs prior 67ms (separate sampled runs); no detected long tasks, zero overflow, detail opens. Not a physical frame-rate benchmark.
- List/table mount and selection PASS.
- All-menu repeat diagnostic: 42 visits over 21 requested paths, no page errors, route error surfaces or overflow; one warm /budget redirect to synthetic budget detail (not independently adjudicated in this run). No blank-page/feature completeness claim from DOM counts alone. 18 of 21 warm paths p95 17ms, remaining Dashboard 67ms, Budget 34ms, Payees 84ms; worst cold long task 294ms on Appearance. Warm two-frame proxy 20-149ms; not actual presentation timing. All-menu physical acceptance remains open.

Raw diagnostic JSON files in ignored scripts/lab/worthful/.runs. This is meaningful measured local improvement, not native acceptance. Next investigate cold menu setup, Dashboard and Payees, editor long tasks, device testing, light/narrow layouts and full build/type/lint gates; existing heap/tool constraints remain. Main, PR163, live PWA, real data untouched.
