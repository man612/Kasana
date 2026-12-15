# Lajur. — Worthful UI reconstruction & native interaction lab
**Checkpoint: 14 December 2026 | EXPERIMENTAL / NOT ACCEPTED**

> **SOURCE CHECKPOINT RECOVERED.** The exact application-source checkpoint is 8065e99cd591821962f80f820ce758894176b559 on branch lab/worthful-ui, pushed and independently matched by ls-remote on 15 December 2026. This branch includes the experimental R04 code. Acceptance remains open. The separate handoff branch is historical documentation only.

## 1. Scope and custody

- Canonical repository: `man612/Kasana`. Public. Product: Lajur.
- Maintenance baseline accepted via #162; exact main observed at the baseline SHA above.
- This UI reconstruction is a separate experimental lane. Do not modify main, G7 modularization/PR #163, or other agents' work. No merge, deployment, real financial data, or live backend mutation. Owner authorized publishing experimental source and handoff in separate GitHub branch(es), not releasing it.
- Local source worktree basename: `Lajur-Worthful-Lab`; QA sibling: `Lajur-Worthful-QA`. Read actual repository AGENTS.md and canonical source before proceeding.
- First inspect local branch and working tree. Recover latest changes and exact file contents, compare against baseline and verify no concurrent owner changes. Keep all relevant source; do not force-push or overwrite unrelated branches.
- Copy only reviewed synthetic fixtures, reproducible QA scripts, sanitized reports and documentation. Exclude credentials, private keys/certificates, LAN pairing secrets, host-specific config, browser profiles, logs with secrets, node_modules, generated build/cache outputs and real financial information.
- No WSL/Docker required for local mock UI testing. Prefer native Node/Vite; build within available RAM, no unrelated process termination. No expense/credit purchase.

## 2. Canonical design and owner decisions

Read `docs/LAJUR-DESIGN-REGISTER.md`, owner D039/D040, R01.1 Dashboard, KASANA-MOTION-SYSTEM and Worthful visual reference. Design branch last independently observed: `docs/owner-design-d039` at `b98904ce616659172d7a3193a0cb4bd032baaa55`. Verify current sources. Later explicit owner decisions in this handoff supersede earlier lab styling only, not domain contracts.

### Reconstruction philosophy
Clean-sheet presentation, not merely recoloring legacy pages. Retain Vue, backend/domain rules, routes, permissions, validation, storage, amounts and all features. Prefer cohesive modules and shared logic rather than wrapper/prop explosion or speculative abstractions. No wholesale stack rewrite. Clean presentation does not imply faster rendering; performance is an independent acceptance gate.

### R01 design system
- Content: solid surfaces, never glass outline on ordinary cards. Dark canvas #080809, surface #1C1C1E, control #29292C, text #F5F5F7, muted #A1A1AA. Light canvas #F2F2F7, surface #FFFFFF, control #EDEDF0, text #1C1C1E, muted #68686F. Hairline separators ~5%. Semantic colors only (dark green #61c59a/red #f3787e/blue #79a8ee; light #218557/#c93e47/#377ed4). No decorative glow or gradients on page surfaces.
- Approved Soft Glass for floating modal/menu/dock material: face dark #1c1c1e/light #fafafc; modal face opacity 95%, directional asymmetric rim 35%, blur 12px saturate 1.08. Modal radius 28, popover 22, tooltip 16; full sheets solid. Rim should be subtle optical highlight, not an outline. Existing implementation is CSS approximation, not native Apple Liquid Glass. Covered layers become solid; dock blur suspended while modal active; no stacked active blur. Reduced-transparency and forced-colors fallbacks.
- Modal anatomy: title left, circular close, grabber, filled search, section labels, grouped solid fields, hairline separators, scrollable body, fixed action footer only when needed; immediate single selection. Preserve keyboard/focus/escape and dirty confirmation. Confirmation centered symbol/title/message with horizontal cancel/destructive buttons.
- Spacing 4/8/12/16/24/32; page inset 12–16, field radius 17, bento 20, modal 28; minimum touch generally 44, row 52–64. Pills only for nav, segments, search and buttons. Typography roles caption 12, body 14, modal 17, page title 22, hero 26, amount 32; restrained weights.
- R03 owner requested Apple-style native typography replacing Poppins. System stack: -apple-system, BlinkMacSystemFont, system-ui, Segoe UI, Roboto, sans-serif; Apple native San Francisco, Android normally Roboto, Windows Segoe UI. No proprietary SF font redistribution. R03 source removes Poppins imports; actual LAN preview was R02 production JS plus separate typography CSS because full build hit RAM guard. Distinguish source R03 from the preview artifact.
- Dashboard: balance hero with curved chart, two equal spending/recurring tiles, grouped activity; dock floating capsule with 4 destinations and detached Add. Journal: net/in/out summary, functional quick filter, date sections, note-first category glyph rows. Editor: centered unboxed nominal/date, 3-type segment, account/category tiles side-by-side >=360px, payment full width, additional controls in disclosure, horizontal footer. Preserve planned/multi-account/split/template paths, desktop/edit and table view.
- Motion: meaningful press and transition feedback, reversible, coordinated opacity/transform; avoid animation of virtualized lists or blanket AutoAnimate. Keep visual quality, not arbitrary reduction of animation. Earlier canonical durations fast 140, normal 210, slow 320 ms, ease cubic-bezier(.22,1,.36,1); R04 coordinates editor 180ms stage animation with capped delay 60ms, dock icon about 270ms. Respect reduced motion and keyboard.

## 3. Actual implementation map (source checkpoint recovered)

- `packages/frontend/src/ui-next`: foundation NxAction/NxPanel (Konsta 5.6.0), NxProgress, NxMetricTile, NxSearch, NxPlanningWorkspace, NxGlassDock/NxDockIcon. DashboardPage/DashboardWorkspace/NxBalanceHero/NxInsightCard. JournalPage/JournalOverview/JournalRow/JournalRowContent. EntryCanvas/EntryAmount/EntryTypePicker. GoalsPage/GoalTile and TrackersPage/TrackerTile.
- Four direct route replacements (Dashboard, Journal, Goals, Trackers) out of 89 direct lazy routes including details/layout. Account, budget, recurring, analytics, settings got partial shared styling. Not all 18 dashboard widgets or all menus clean-sheet reconstructed. Legacy desktop/table/edit still substantial.
- `components/transactions-list/use-transaction-row-presentation.ts` shared row controller; conditional indicators and keyed transaction nature observer initialization. `transactions-list.vue` accepts optional row renderer; existing grouping/pagination/virtualizer retained. Overscan reduced only for clean rows. Keep sticky headings, variable heights, selection, transfer/refund/split/attachment semantics. Check original code/contract before modifying.
- `components/fields/use-amount-input.ts` shared parser/caret. Legacy formatted amount field and new EntryAmount use it. Existing transaction dialog controller supplies reusable account/category/extra/confirmation slots; EntryCanvas is mobile creation presentation. Preserve all validation and domain write logic.
- `styles/{worthful-lab,mobile-system-lab,mobile-composition-lab,quick-entry-lab,motion-core}.css` shared tokens, motion, floating surface anatomy. Common Reka/Vaul primitives carry shared class. Some legacy specificity and hardcoded roles remain; consolidate ownership rather than layer overrides.
- Fluent local icon data/licence, category tint6%, glyph depth, neutral functional line icons. No external asset dependency for those local glyphs.
- `layouts/dashboard.vue` dock placement, header and scroll positions, idle route prewarm; `components/ui-header.vue` Teleport toolbar target kept mounted and deferred to avoid cold-load errors.
- `components/common/overlay-layer.vue` stack/covered state and exit presence; do not break nested input blocking or focus.
- `js/helpers/formatters.ts`: bounded cache of 128 Intl.NumberFormat instances keyed by locale and options; never caches values; preserve fallback for unusual options.
- Hidden transaction table mounts first use, optional editor details/split/template mount first reveal. Retain after first visit for state/focus. Initial Journal filters resolved before creating query observers, avoid fetch-default-then-replace and redundant debounced apply; preserve reset defaults and stored sort/filter/deep-link semantics.
- R04: feedback-first dock and Add pending state before expensive route/form mount; touch-action manipulation, no dock icon remount, shorter stagger, reduced motion. Earlier animation of flex/grid removed to avoid layout on each frame; final geometry retained.
- Latest retained Journal candidate in `components/common/route-page-outlet.vue` and JournalPage: bounded KeepAlive wrapper for mobile Journal only, other routes original lifetime. Hide teleported header off-route, gate main query by active route, reset transient filter UI and selection, incoming deep link supersedes retained filters, evict on unsafe selection/overlay. **Not lifecycle accepted.** Inspect actual source; in particular user identity invalidation, navigation cancellation, overlays/portals, query enable/refetch, table/fullscreen, scroll restoration, memory bounds. No blanket caching of Dashboard/Accounts/Analytics yet.

## 4. Synthetic fixture and local PWA

Sibling QA directory contains `native-fixtures.mjs`, `native-planning-fixtures.mjs`, generated `native-fixture.json`. Generator builds 12 months of realistic synthetic Indonesian ledger: six accounts, seeded income/expense/transfers, recurring, planned, budgets, goals, trackers, tags/payees/groups. Historical sample: 514 matching transactions, balance Rp101,356,000, projected Rp102,881,000, income Rp130.75m, expense Rp57.119m; date-dependent generator, not real data. Some investment/loan/vehicle states empty only. Unknown API 404, financial writes 405, settings PATCH in-memory. Do not allow real backend. Portability needed: original lab config references sibling QA paths; move reviewed generator/config into repo or parameterize paths, ensure no hardcoded host machine details.

Development Vite port 18766 loopback. Separate production lab ports 18768 (R01), 18769 (R02), 18770 (R03 typography-only preview). LAN HTTPS reverse proxy on port 18767 and separately provisioned CA, pairing cookie, local subnet restriction. Never publish credentials, private CA keys, token or machine-specific host details. Stable preview verification includes HTTPS trust, authorized GET, unauthorized 401, mutation POST 405, service worker disabled/404. No production public deploy. Rebuild and verify separate artifact before switching; preserve rollback. Full R03 production build stopped automatically at memory guard; local preview is R02 source bundle + font-only CSS. R04 source not active on PWA.

## 5. Evidence history (historical samples, not exact-head or physical-device acceptance)

| Evidence | Result / limitation |
| --- | --- |
| R01 mobile modal tests | 320/390 dark and 390 light, 15 anatomy checks, zero JS errors/overflow; 19 mobile material scenarios plus desktop period interaction. |
| R01/02 menu sweeps | Each 42 navigations across 21 routes, no JS/overflow; empty-state coverage not nonempty investments/loans/vehicles. |
| Editor 4x throttled | Original 1187ms, dev lazy mount 927ms, production R01 649ms; includes automation overhead. |
| Formatter | 4455 output parity cases; 10k nominal microbenchmark 499 -> 36ms; not whole app. |
| Journal scroll | Eight positions no blank rows, detail opens; p95 sample 67 -> 50 -> 33ms R01, later variance/regressions. |
| Journal R02 | Revisit route-to-two-frame sample 703 -> 390ms, DOM 450 -> 329. Scroll not uniformly improved. |
| R03 preview | Five font surfaces × 3 width/theme combinations; 15 checks, zero font requests/overflow/JS errors. |
| R04 feedback | R03 prod Journal revisit frame callback 415ms vs R04 dev 18ms; Add 108 vs 13ms. Different builds/runs; callback is not physical presentation/INP. |
| Retained Journal | Dev route reached 104ms vs previous 572ms; still ~441ms long task after route. Tap sequence and list/table selection passed. Dedicated lifecycle test timed out before result. |
| Rejected experiments | Batching row measurement improved one nav 304 -> 189ms, scroll p95 34 -> 50ms; reverted. Another duplicate-measurement avoidance attempt yielded scroll p95 100ms; reverted. Do not reintroduce blindly. |
| Open verification | Full typecheck, exact-head CI, retained lifecycle, physical 120Hz, device keyboard/screen reader, endurance/memory, real-world error/loading states, all feature and write-path contracts. |

QA sibling scripts to recover/sanitize: `verify-native-touch-r04.mjs`, `verify-retained-journal.mjs`, `verify-journal-mount.mjs`, `verify-journal-scroll-performance.mjs`, `perf-all-menus-repeat.mjs`, `profile-journal-r02.mjs`, `verify-clean-entry.mjs`, `verify-r01-anatomy.mjs`, `verify-r03-font.mjs`, fixture generators and synthetic JSON reports. TLS-related QA scripts need parameterized secret inputs; never check in keys or tokens. Historical screenshots may be included only after review for synthetic-only content. Keep raw result provenance and dates; do not label old reports exact-head pass.

## 6. Performance acceptance and next work

Owner demands responsive native-like iOS/Android experience, all menus, no sacrifice of visual quality or functionality. Target touch feedback <=33ms, warm tab usable <=100ms, modal initial response <=50ms, 8.33ms/frame at 120Hz on capable hardware, <1% dropped frames, no >50ms long task during interaction. These are engineering targets not achieved or official platform requirements. Separate feedback, route, first usable content, frame pacing and input-to-present; measure repeated controlled cold/warm runs and physical device. 60Hz stable is better than freezes; don't fake 120FPS. User explicitly dislikes latency and rough animations.

1. **Verify recovered source first.** Branch `lab/worthful-ui`, exact source working tree, use the source checkpoint, not the historical handoff branch. Review status/diff, AGENTS, canonical design, secret scan and fixture sanitization. Commit scoped checkpoint, push explicit new branch, verify remote SHA/tree. Integrate this document into source branch by deliberate copy/cherry-pick only after checking changes; preserve independent main and #163.
2. Run retained lifecycle QA, verify one toolbar, no hidden overlay/query leak, deep link override, scroll position, auth invalidation, rapid taps, back/forward and mode change. If failed, isolate/revert retention only. Current candidate is not accepted.
3. Profile remaining post-activation ~441ms long task and first mount. Identify virtualizer resize/re-observation vs query processing and forced layout. Preserve grouping/variable heights/scroll; test repeated scroll and first usable content. Do not optimize one metric by worsening another.
4. Audit retained Dashboard/Accounts/Analytics separately. Bounded cache with explicit activation/deactivation, pause heavy offscreen work, safe eviction, fresh data and scroll. Consider native-navigation architecture rather than blanket KeepAlive. First paint feedback before work; use progressive rendering only with usable controls and proper skeleton/empty/error states.
5. Reduce editor mounting and controller cost, preserve split/template first-open initialization, dirty close, validation, permissions, edit and multi-entry flow. Verify gestures and motion cancellation; tune coordinated compositor motion, don't strip visual material.
6. Run full typecheck, targeted tests and exact-head isolated production build within measured RAM. Compare baseline and candidate, no unrelated processes/unsafe operations. Verify 21 routes twice + interactions, scroll, deep links, accessibility; switch LAN preview only after pass. Physical phone testing needed; target 120Hz not verified.
7. Maintain small evidence-backed commits and update this handoff. No merging/deploying without explicit separate authorization.

## 7. Resume contract

A new agent should read this file, AGENTS.md, canonical design documents, actual source and exact-head QA. Report verified state vs historical context vs unknown. Continue from latest evidence rather than restarting or repeating passed work. Explain changes plainly in Indonesian to the owner. If remote blocked, say exactly what is saved and what is not. No invented access, test results, or background work.

**Source checkpoint recovered; portable lab package and selected historical evidence included. Full production R04 build and acceptance remain pending.**

## 8. Recovery update (15 December 2026)
- Exact UI source checkpoint 8065e99cd591821962f80f820ce758894176b559: 126 changed files, 4357 insertions, 1292 deletions. No merge/deploy. Main confirmed unchanged.
- Selected synthetic QA and portable fixture generator now included under scripts/lab/worthful. See its README. Legacy machine-specific preview configs, compose experiment, generated fixture JSON, TLS pairing artifacts and cache/build outputs are intentionally not published. The actual local PWA remains the earlier R03 typography preview.

- Subsequent recovery: [R04 portable recovery evidence](evidence/r04-portable-recovery-2026-12-15.md). Startup recovered; auxiliary query gating and same-route filters corrected; strict scroll restoration still fails by 6px. Continue from this experimental checkpoint, not the old login failure. No acceptance or PWA switch.

- [Journal anchor restoration](evidence/r04-journal-anchor-2026-12-15.md): expanded retained scroll/lifecycle test passes; row-size reuse experiment rejected; top-position style recalculation remains next bottleneck. No release acceptance.

- [Scoped style invalidation](evidence/r04-style-invalidation-2026-12-15.md): controlled A/B median style 201 -> 30.5ms, source verification and scroll PASS, 42 route diagnostic visits; remaining cold/Payees/Dashboard/editor/device gates, no release acceptance.

- [Shared viewport and frame-budget diagnostic](evidence/r04-shared-viewport-frame-budget-2026-12-15.md): shared resize source and reused Payees formatter verified, rejected DOM and lazy-dialog experiments reverted; 59.88Hz harness cannot accept 120FPS, cold Journal and entry open are next bottlenecks.

- [Editor disabled autofocus and measurement correction](evidence/r04-editor-focus-2026-12-15.md): four A/B disabled focus calls 11-22ms eliminated; editor focus and dirty confirmation PASS; scoped Journal readiness; strict 120 gate unsupported at 59.88Hz. Audio unchanged; next cold lifecycle work.

- [Frame attribution and 120Hz research](evidence/r04-frame-attribution-research-2026-12-15.md): guarded production build stopped safely, 20-phase normal/reduced-motion LoAF diagnostic complete; cold route/data flush and editor mount remain primary, next isolate production artifact and staged critical UI. No runtime source change or acceptance.

- [Deferred Upcoming rows](evidence/r04-upcoming-deferred-rows-2026-12-15.md): initial collapsed panel 107 -> 19 descendants, six expanded contents equal, lifecycle and Journal regressions PASS. Diagnostic first-ready median 243 -> 218ms; 120Hz and production still open.

- [Editor confirmation mount](evidence/r04-editor-confirmation-mount-2026-12-15.md): 220 -> 188 form instances; lazy first-open confirmation lifecycle and draft semantics PASS; strict 120 gate unsupported, editor stall up to 160ms remains.

- [Cross-app drawer research](evidence/r04-cross-app-drawer-research-2026-12-15.md): 42 visits, forced reflow stacks implicate Vaul setup/scroll reads, Vue leave and Payees measurements; 12-phase Vaul diagnostic modest entry benefit only; upstream Vaul unmaintained, Reka Drawer Alpha candidate needs isolated migration gate. No runtime patch, public standard runner path verified.

- [Isolated production baseline](evidence/r04-production-baseline-2026-12-15.md): exact 37108f8, public runner 49461915366 SUCCESS, five of six frame phases zero estimated misses at 59.88Hz, first touch 175ms outlier, Payees measurement experiment rejected.

- [Coordinated motion pacing](evidence/r04-motion-pacing-2026-12-15.md): owner requests slower, more fluid motion; shared timing, dock size interpolation, editor/dashboard stagger, popovers/confirmation synchronized. Local geometry and interaction regression pass; production and physical acceptance open. Candidate active in Windows synthetic LAN dev preview.

- [Responsive geometry and height retarget](evidence/r04-dialog-height-retarget-2026-12-15.md): 12 synthetic resize lifecycle cases and actual picker pass; generic responsive drawer height ownership, deduplicated viewport/CSS writes, intrinsic panel motion. Portable exact production preview transfer gated in CI; physical acceptance open.
