# R04 shared viewport source, Payees formatting, and frame-budget diagnostic - 15 December 2026

Parent a2e3ce796e34d396b242ffb094c4111e20c375ca. Experimental, synthetic loopback Vite development lab, installed headless Chromium, 390x844 mobile emulation. No native acceptance or production deployment.

## Profiling and rejected experiments

- Accounts -> Payees warm profiles: long tasks 105/97/90ms, style 25ms, 403 DOM nodes, nine mounted rows at 342px container width. Repeated Intl.NumberFormat construction cost 5/12/7ms sampled self time; row measurement 12-13ms. Accounts -> Dashboard long tasks 81/74/75ms; Vaul setup and Vue/widget/chart work remain candidates.
- Conditional compact/wide Payees row mounting reduced route DOM 403 -> 277 with nine rows, but observed long tasks 106/117/116/138/96ms and style 25-35ms. No latency benefit; reverted that portion.
- First-open lazy dialog mounting for paired Dashboard insights and Payee creation passed two open/close cycles for both widgets and Payee unsaved-form reset. However Dashboard sampled tasks 88/96/105ms and Payees 109/95/142ms; no consistent improvement. Reverted all three lazy changes, preserving established dialog lifecycle. No global lazy-dialog rollout.
- Retained only a computed Payees formatter keyed reactively by locale and reference currency; existing formatting options and responsive markup remain. The isolated test compares negative, zero, positive and rounding outputs against a fresh formatter and checks 100 extra calls, 0 extra constructor invocations. This is a verified reduction in repeated work, not a proven menu-latency improvement.

## Shared viewport observation

useWindowBreakpoints previously instantiated useWindowSize for every caller (46 source files referenced the function). Installed VueUse 14.3 implementation registers resize and orientation media-query observation per call. Share only the browser size source using VueUse createSharedComposable; preserve each caller's comparison, wait and direction. The library reference-counts consumers and disposes the source at the last scope exit.

Same nine-visit browser diagnostic: Dashboard initial resize registrations 44 -> 17; final cumulative registrations 153 -> 52, removes 98 -> 30, net active 55 -> 22. Includes other window listeners as well; not a count exclusive to this composable. No consistent latency improvement from these two changes combined; samples not controlled statistical benchmarks. Isolated QA confirms exactly one resize subscription for three consumers across two scopes, scalar/array and up/down at widths 390,767,768,1024,390; last-scope removal. Payees mobile/desktop/mobile resize and same formatted results pass. No page errors.

## Regression and target evidence

- Shared breakpoint/formatter test PASS.
- Retained Journal seven cases PASS, exact scroll restoration and normal anchoring; deep links, overlay eviction remain.
- Touch PASS: callback 3.1-11.7ms, route samples 109,122.8,52.5,76.9,140.4ms; worst long task 135ms. Not an improvement claim over parent.
- Scroll diagnostic PASS: p95 17ms, max 33ms, no detected long tasks; detail opens.
- Scoped rendering PASS: five style samples 30/29/29/31/30ms, preserved Dashboard exit and dock glass, longest task 57ms. List/table selection PASS.
- New frame-budget diagnostic records callback gaps, long tasks, estimated missed cadence slots, idle cadence, and explicitly refuses 120Hz proxy acceptance if the harness is below 115Hz. The strict --require120 run returned exit 1 (UNSUPPORTED_CADENCE). Observed idle 59.88Hz (median 16.7ms), target 8.33ms. No physical presentation claim.
  - Continuous programmatic Journal scroll: 140 gaps, p95 16.8ms, max 16.9ms, estimated 0 missed slots, no long tasks.
  - Journal first open: max 117.1ms, 14 estimated missed slots / 41.2%, tasks 80/96/80ms.
  - Accounts: max 50.1ms, 3 estimated missed slots / 13.6%, task 57ms.
  - Journal warm: max 66.9ms, 3 estimated missed slots / 9.7%, task 54ms.
  - Entry open: max 100.4ms, 7 estimated missed slots / 25.9%, task 115ms.
  - Entry close: max 17ms, zero estimated missed slots or long tasks.
  Callback gaps are not compositor presentation; slot rates are estimates normalized to measured idle cadence, with small navigation samples.

Next focus: cold Journal and entry open, then Dashboard and Payees (route setup/component lifecycle), and true high-refresh physical iOS/Android verification. Need production build/typecheck/lint, broader interaction and all-menu acceptance; prior local constraints remain. Desktop Commander usage reported 82%; no new purchases or infrastructure changes. Raw diagnostic JSON stays ignored in .runs. Main, PR163, existing PWA and real data untouched.
