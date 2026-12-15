# R04 Journal anchor restoration — 15 December 2026

Experimental successor of 548f6dd4fb5975703da7760e1ef2f752af852cda. Not production acceptance. Windows isolated Vite development lab, installed Chromium, mobile emulation 390x844, synthetic data only.

## Diagnosis and correction
- Repeated A/B in the same browser: native overflow anchoring enabled 450 -> 456 (twice); disabled 450 -> 450 (twice). Scope probes: excluding rows alone, sticky heading alone, or both did not resolve the extra 6px. Viewport-level opt-out restored 450 and 1100 exactly.
- Journal temporarily opts out of browser scroll anchoring during explicit retained scroll restoration; releases after two animation frame callbacks, with revision guard and deactivation/deep-link cleanup. Normal native anchoring remains active outside the restoration window. No global CSS change. No fixed pixel compensation.
- Reference: https://developer.mozilla.org/en-US/docs/Web/CSS/Guides/Scroll_anchoring/Overview and https://tanstack.com/virtual/latest/docs/api/virtualizer (browser anchoring can compensate for scroll-margin changes; do not disable permanently).

## Verification
- Retained Journal expanded test PASS, seven cases, zero page errors. Connected scroll before/after: 450/450, 1100/1100, 0/0, 456/456 (requested 450 had already settled at 456 during ordinary scroll). Temporary restoration attribute removed, computed overflow-anchor auto. Deep links and overlay eviction still pass.
- Touch script PASS, frame callbacks 11.6–16.4ms; route samples Journal first 221.2ms, Accounts 91.2ms, Dashboard 44.4ms, Journal revisit 93.9ms, Add 182.9ms. Long tasks up to 412ms. Not a claim of INP, actual presentation time or native frame rate.
- List/table mount/selection PASS. Scroll script exited 0: eight sampled positions, 9–11 visible rows, 14–17 mounted rows, detail opens, zero page errors/overflow. Diagnostic p95 67ms; long tasks 57–78ms. Smoothness acceptance remains open.
- Diagnostic trace at top: 14 synchronous height reads, 119–130ms aggregate; style recalculation 158–182ms. At nonzero scroll, 23 reads approximately 0ms; style 54–74ms. Scope-specific reuse of previously measured row sizes during reactivation tested, not retained: top 18 reads, 148–170ms, style 189–212ms, longest task 228ms versus 161–185ms control. Reverted exactly the experimental list component. Do not repeat this optimization without new evidence.
- Raw run JSON remains ignored under scripts/lab/worthful/.runs. Measurements are diagnostic samples, not statistically controlled device benchmarks.

## Remaining
Investigate why style invalidation is expensive on top-position reactivation; isolate DOM mutations and CSS selector invalidations via Chromium trace before further changes. Typecheck/lint/build limits from previous checkpoint remain unresolved; all-menu and physical iOS/Android testing pending. Main, PR163, existing PWA and real data untouched.
