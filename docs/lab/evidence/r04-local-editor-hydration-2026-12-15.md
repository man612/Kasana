# R04 local editor initial hydration — 15 December 2026

Parent 0234336e8a652f31074fe89d973b4f3583e086d1. Owner asks to continue native responsiveness work locally. No push, WSL, production build, deployment or real financial data.

## Root and candidate
The current ordinary mobile editor initially renders defaults before onMounted(prepopulateIfReady), then updates account, payment and disabled state. Add guarded onBeforeMount hydration for ordinary mobile create without prefill and outside the account detail route; original account/refund readiness checks and onMounted/watch fallback remain. Edit, prefilled sessions and account-route defaults keep the existing path. Preserve actual prior modal-frame focus (no unsolicited amount keyboard) when hydration succeeds before mount by suppressing only that mobile initial amount autofocus; explicit focus unchanged. No mutation, permission or validation rule changes. This alters render timing, not data authority.

## Controlled local evidence
Repeated sequential A/B/A/B groups, each three fresh 390px browser contexts on the same native Windows dev server, sound off, synthetic API only:
A1 ready265/255/192ms, long145/181/130, style44/43/35, layout9/8/10.
B1 ready233/170/157ms, long143/117/111, style54/34/32, layout10/8/7.
A2 ready205/175/172ms, long127/123/126, style40/36/35, layout9/9/8.
B2 ready165/151/186ms, long117/103/133, style34/31/39, layout8/7/9.
Pooled median readiness198.5->167.5ms (-15.6%); long-task median128.5->117ms. Each group improved its median but variable CPU/cache load; not a universal speedup or physical frame measurement. Same181 components,559px height, account/category IDs, expense, blank amount, pristine draft, focus DIV rather than amount. No errors. Earlier CDP trace max RunTask142.3ms and Reka Presence getAnimationName style24.3ms; remaining bottleneck, not fixed by hydration. Raw ignored editor-cost-hydrate-{before,after,control-repeat,candidate-repeat}.json and editor-current-cdp-trace.json; trace instrumentation not equivalent to benchmark.

## Regression
verify-entry-focus-r04 PASS: actual three opens150.3/78.3/83.6ms, long95/51/52ms, focus inside modal, no disabled-input focus, scroll0, typing12345 formats12.345, dirty discard. verify-editor-confirm-lifecycle-r04 PASS eight first/repeat confirmation cases plus dirty cancellation/fresh session and multi-account/optional-reference cancel/confirm, zero errors/writes. verify-category-first-open-r04 PASS first/repeat label23/19ms, focus, dirty discard, zero errors/writes. The exact cold-path test was ordinary fixture only; delayed data fallback, unusual shared accounts, physical keyboard/gesture and 120Hz not exhaustively verified. No full CI/type/lint or exact-head production bundle. Target not accepted.
