# R04 deferred Upcoming rows - 15 December 2026

Parent c8625c0f71b4f982de8a15433d4d4ea92578001f. Synthetic loopback development lab; mobile Chromium 390x844. No production acceptance.

## Implementation
Upcoming previously rendered all rows plus closed dialog infrastructure even while the mobile Journal panel was collapsed. Retain the same query data, header, count, visibility policy and dimensions, but mount rows and their dialogs only once the existing showRows becomes true. After first expansion retain the established v-show and dialog lifecycle. Desktop/non-Journal, error-driven expansion, existing query authority, action handlers and design are unchanged. No new dependency or delay timer.

## Before/after diagnostic
Three fresh contexts per condition, sequential baseline then variant, sound off for isolation. Exact Journal row presence after click, with 500ms stabilization for style/layout samples. Small samples, not a statistically controlled physical benchmark.
- Initial collapsed panel: 107 -> 19 descendant DOM nodes (88 fewer, 82.2% reduction), 4 hidden rows -> 0. Count 4 and panel height 60px in all six samples.
- Expanded panel: identical 107 descendants, four rows, 358.5px height. Text equality checked on reopen; all baseline and variant expanded texts match.
- First Journal readiness proxy before: 244/243/241ms; after: 240/218/215ms. Median 243 -> 218ms (10.3% lower in this sequence).
- Long tasks before [77,73]/[82,76]/[77,74]ms; after [78,76]/[74,71]/[78,70]ms. Style before 60/62/61ms, after 60/59/60ms; layout before 18/17/18ms, after 18/16/15ms. Major stalls remain. No broad FPS improvement claim.
- Lifecycle QA first expansion readiness proxy 44.8ms, no long tasks detected in observation window. This is not a 120Hz presentation measurement.
- Dock/header CSS variable writes inspected during Dashboard/Journal/Accounts/Journal and editor open/close: only initial header 48px and dock 71px writes; no repeated same-value write observed. No change to that composable.

## Verification
- verify-upcoming-lifecycle-r04.mjs PASS: initial collapsed rows absent, same count/geometry and reopen text, planned edit opens and Escape closes, delete confirmation cancels, retained Journal collapse/count preserved; zero financial write requests, page errors, overflow.
- Separate synthetic browser probe: mark-paid dialog opens and Escape closes without confirmation; viewport widened to 1280 and expanded four rows remained.
- Retained Journal seven cases PASS; scroll 450->450, 1100->1100, 0->0, 456->456.
- Native touch diagnostic PASS: route samples 115.2/73.4/40.8/66.3/132.9ms; long tasks up to 114ms. Not a general latency improvement claim.
- Journal scroll diagnostic PASS: p95/max 17ms, no detected long tasks; detail opens, zero overflow. List/table selection PASS.
- Raw diagnostic output stays under ignored .runs. No build, typecheck, lint or physical 120Hz acceptance in this round. Previous build memory blocker remains. Main, PR163, stable PWA and real data unchanged. Next isolate editor mount and critical route/response flush; obtain a production artifact using authorized no-cost build surface without stressing Windows.
